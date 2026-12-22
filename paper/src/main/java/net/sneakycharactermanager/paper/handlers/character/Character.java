package net.sneakycharactermanager.paper.handlers.character;

import net.sneakycharactermanager.common.JimmyCharacter;
import net.sneakycharactermanager.proxy.common.SkinContentHash;

import net.sneakycharactermanager.paper.api.character.CharacterKey;
import net.sneakycharactermanager.paper.api.character.PuppetLeaveEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.annotation.Nullable;

import org.jetbrains.annotations.ApiStatus;

import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.permissions.PermissionAttachmentInfo;

import net.sneakycharactermanager.paper.handlers.skins.SkinQueue;
import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.consolecommands.ConsoleCommandCharDisable;
import com.sneakyutils.util.TextUtility;
import net.sneakycharactermanager.paper.util.ChatUtility;
import com.sneakyutils.util.InventoryUtility;
import com.sneakyutils.util.PlayerUtil;
import com.sneakyutils.signals.ChronicleEvent;


import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * A character, and when loaded, the body wearing it.
 *
 * <p>Identity rule: a character is its {@link CharacterKey} (owner + character ID). Its gameplay file and every
 * identity edit go to that key, never to the wearer, who may be another player. The only state keyed by the wearer is
 * "what this body wears" ({@link #get(Player)}) and the body-level exceptions listed in the README under
 * "Character identity" (nametags, placeholders, permissions, skin undo history, ...).
 */
public class Character {

	/** What each body is wearing. Keyed by the body on purpose; see the class comment. Main thread only. */
	private static Map<Player, Character> characterMap = new HashMap<>();
	/**
	 * The holder registry: the same pairs as {@link #characterMap}, by character. Changed only together with it
	 * ({@link #wear}, {@link #takeOff}). Concurrent so storage threads can read it
	 * ({@link HolderRegistry#heldAwayFromOwner}).
	 */
	private static final Map<CharacterKey, Player> holders = new ConcurrentHashMap<>();
	private static final Map<UUID, List<Character>> playerCharactersCache = new ConcurrentHashMap<>();
	/**
	 * Each body's wear revision: a fresh number on every {@link #wear} (same-key reloads and swaps included), removed by
	 * {@link #takeOff}. A {@link CharacterLoadedEvent} is delivered only while its body still has the revision it was
	 * made for. Main thread only.
	 */
	private static final Map<Player, Long> wearRevisions = new HashMap<>();
	private static long lastRevision;
	/** {@link CharacterLoadedEvent}s waiting to be delivered, in order; see {@link #deliverLoaded}. Main thread only. */
	private static final ArrayDeque<LoadedNotice> loadedQueue = new ArrayDeque<>();
	private static boolean deliveringLoaded;
	/** Bodies that wear nothing because their character's file couldn't be read; see {@link #hasUnreadableFile}. */
	private static final Set<UUID> unreadable = new HashSet<>();
	/** Chronicle type id (a contract for its readers: never rename); see {@link #reportSwitch}. */
	static final String SWITCHED = "sneakycharactermanager.character_switched";

	/** Owner + character ID: where this character's identity record and gameplay file live. */
	private final CharacterKey key;
	/**
	 * The body wearing this character, or null for a list entry, which is never loaded. Changes only when a swap moves
	 * the character to another body ({@link #exchange}).
	 */
	@Nullable private Player player;
	private final String characterUUID;
	private String name;
	private String namePrefix = "";
	private String skin;
	private String skinUUID;
	private String texture;
	private String signature;
	private boolean slim;
	private Gender gender = null;
	private String title = "";
	private final Map<String, String[]> uniformVariants = new HashMap<>();

	private boolean firstLoad = false;
	/** Seconds played when this character was put on (from its file), and when (epoch millis, 0 until worn). */
	private long playtimeBase;
	private long wornSince;

	/**
	 * @param key    the character's owner and ID
	 * @param wearer the body that wears it once {@link #load()} runs, or null for a list entry
	 */
	public Character(CharacterKey key, @Nullable Player wearer, String characterName, String skin, String skinUUID,
			String texture, String signature, boolean slim, String gender, String title) {
		this.key = key;
		this.player = wearer;
		this.name = characterName;
		this.characterUUID = key.characterId();
		this.skin = skin;
		this.skinUUID = skinUUID;
		this.texture = texture;
		this.signature = signature;
		this.slim = slim;
		this.gender = Gender.fromString(gender);
		this.title = title == null ? "" : title;
		if (isJimmy()) {
			// Jimmy's name and skin never change: whatever storage says, he loads as Jimmy in the Jimmy skin.
			this.name = JimmyCharacter.NAME;
			this.slim = JimmyCharacter.SLIM;
			if (!JimmyCharacter.isJimmySkin(skin) && !JimmyCharacter.isJimmySkin(SkinContentHash.mojangUrlFromTextureProperty(texture))) {
				this.skin = JimmyCharacter.SKIN_URL;
				this.skinUUID = "";
				this.texture = "";
				this.signature = "";
			}
		}
	}

	/** True for the account's Jimmy (see {@link JimmyCharacter}): first in /char, no slot, fixed name and skin. */
	public boolean isJimmy() {
		return JimmyCharacter.is(key.owner(), key.characterId());
	}

	/**
	 * Puts this character on its wearer, unless another body wears it, in which case the load is refused (see
	 * {@link HolderRegistry}). For other plugins; SCM's own loads say why they load with {@link #load(LoadReason)}.
	 */
	public void load() {
		load(LoadReason.OTHER);
	}

	/**
	 * Puts this character on its wearer: saves whatever the wearer had on, then applies this character's gameplay
	 * file. The file belongs to the owner ({@link GameplayFile#of}); a character that has no file yet gets one here.
	 * The holder rule runs first ({@link HolderRegistry}): if another body wears this character, {@code reason}
	 * decides whether the load is refused, goes to the selection handler, or takes the character back for its owner.
	 *
	 * @return true if the character is now on its wearer
	 */
	@ApiStatus.Internal
	public boolean load(LoadReason reason) {
		return load(reason, null);
	}

	/**
	 * {@link #load(LoadReason)}, running {@code onWorn} as soon as the character is on the body (its wear revision
	 * current), before any later event of the load ({@code PuppetLeaveEvent}, {@link CharacterLoadedEvent}) whose
	 * listeners may change the body again. For work that must read the body as this load left it, or that must be
	 * queued before anything those listeners start. Not run if the load doesn't go through.
	 */
	@ApiStatus.Internal
	public boolean load(LoadReason reason, @Nullable Runnable onWorn) {
		if (this.player == null) {
			SneakyCharacterManager.getInstance().getLogger().severe("Attempted to load character " + this.key + " without a wearer");
			return false;
		}
		if (CharacterSwap.isSwapping(this.player)) {
			SneakyCharacterManager.getInstance().getLogger().info("Refused to load " + this.key + " onto "
					+ this.player.getName() + ": it is in the middle of a swap");
			return false;
		}
		// Held from here until this load ends, through the holder rule's own side effects (a takeover releases the
		// holder) and the load's events, so no load started from those can put this character on another body.
		if (!HolderRegistry.reserve(this.key, this.player)) return false;
		Applied applied = null;
		try {
			if (HolderRegistry.admit(this, reason)) applied = applyToWearer(reason, onWorn);
		} finally {
			HolderRegistry.unreserve(this.key, this.player);
		}
		if (applied == null) return false;
		// After the reservation ends, so its listeners can load or swap like anyone else.
		queueLoaded(this.player, applied.revision(), applied.previous(), applied.firstLoad(), false);
		deliverLoaded();
		return true;
	}

	/**
	 * A finished {@link #applyToWearer}: the body's wear revision it set, what the body wore before, and whether the
	 * character had no file yet.
	 */
	private record Applied(long revision, @Nullable Character previous, boolean firstLoad) {}

	/**
	 * Returns null if a {@link LoadCharacterEvent} listener cancelled the load, or this character's saved inventory
	 * can't be read (nothing has changed then, and its file is left as it is).
	 */
	@Nullable
	private Applied applyToWearer(LoadReason reason, @Nullable Runnable onWorn) {
		Character current = get(this.player);
		if (current != null) current.save();

		File characterFile = GameplayFile.of(this.key);
		boolean hasFile = GameplayFile.exists(characterFile); // sees the save just queued above, too
		this.firstLoad = !hasFile;
		boolean wasFirstLoad = this.firstLoad; // CharacterLoader clears it
		// Only the owner's very first character on this server starts from the body's live state, as before
		// files moved to load time. Anyone else starts fresh: a borrowed character must not copy its wearer.
		boolean seedFromBody = this.firstLoad && current == null
				&& this.player.getUniqueId().equals(this.key.owner())
				&& !GameplayFile.ownerHasFiles(this.key)
				&& !SneakyCharacterManager.getInstance().getConfig().getBoolean("deleteCharacterDataOnServerStart", false);

		boolean manageInventories = SneakyCharacterManager.getInstance().getConfig().getBoolean("manageInventories", true);
		YamlConfiguration stored = null;
		ItemStack[] storedInventory = null;
		long storedAt = GameplayFile.writeCount(characterFile);
		if (hasFile) {
			stored = GameplayFile.read(characterFile);
			// Before anything changes: put on without its own inventory, it would be saved with what the body carries now.
			if (manageInventories) {
				try {
					storedInventory = readInventory(stored);
				} catch (IOException e) {
					refuseUnreadable(characterFile, reason, e);
					return null;
				}
			}
		}

		if (CharacterLoader.loadCharacter(this)) {
			// Listeners put items they were holding for the player back into the inventory: those belong to the
			// character being left, whose inventory is still on the body.
			if (current != null && get(this.player) == current) current.save();
			SneakyCharacterManager.getInstance().skinQueue.updatePriority(this.player, this.key, SkinQueue.PRIO_LOAD);
			YamlConfiguration config;
			if (hasFile) {
				config = stored;
				if (GameplayFile.writeCount(characterFile) != storedAt) { // a reload: the save above wrote this file
					config = GameplayFile.read(characterFile);
					if (manageInventories) storedInventory = readInventoryOrWarn(config);
				}
			} else {
				config = seedFromBody ? snapshot() : GameplayFile.fresh(this.player.getInventory().getSize());
				GameplayFile.write(characterFile, config.saveToString());
				if (manageInventories) storedInventory = readInventoryOrWarn(config);
			}
			this.playtimeBase = config.getLong(Playtime.KEY, 0);
			this.wornSince = System.currentTimeMillis();

			if (SneakyCharacterManager.getInstance().getConfig().getBoolean("manageLocations", true)) {
				Location playerLocation = config.getLocation("location");
				if (playerLocation == null)
					playerLocation = this.player.getLocation(); // No config location? Leave where they are

				Entity vehicle = this.player.getVehicle();

				List<Entity> passengers = this.player.getPassengers();

				if (vehicle != null) {
					vehicle.removePassenger(this.player);
				}

				if (passengers.size() > 0) {
					for (Entity passenger : passengers) {
						if (passenger.getType() != EntityType.TEXT_DISPLAY) {
							this.player.removePassenger(passenger);
						}
					}
				}

				this.player.teleport(playerLocation.add(0, 1, 0));
			}

			if (storedInventory != null) this.player.getInventory().setContents(storedInventory);

			if (SneakyCharacterManager.getInstance().getConfig().getBoolean("manageAttributes", false)) {
				applyAttributes(config);
			}

			Character previous = wear(this.player, this);
			long revision = wearRevision(this.player);
			if (onWorn != null) onWorn.run();
			// Only now does Character.get(body) return this character, so the plate shows its title, not the previous one's.
			SneakyCharacterManager.getInstance().nametagManager.nicknamePlayer(this.player, getDisplayName());
			ConsoleCommandCharDisable.playerCharEnable(this.player.getUniqueId().toString());
			// Reloading the same character is not leaving it.
			if (previous != null && !previous.key.equals(this.key)) left(this.player, previous, PuppetLeaveEvent.Reason.LOADED_OTHER);
			return new Applied(revision, previous, wasFirstLoad);
		}
		return null;
	}

	/** The inventory saved in {@code config}; throws if there is none or it can't be decoded. */
	private static ItemStack[] readInventory(YamlConfiguration config) throws IOException {
		String saved = config.getString("inventory");
		if (saved == null || saved.isBlank()) throw new IOException("no saved inventory");
		try {
			return InventoryUtility.getSavedInventory(saved);
		} catch (RuntimeException e) {
			throw new IOException("Could not decode the saved inventory", e);
		}
	}

	/** {@link #readInventory} for state this load just wrote itself: null, leaving the body's inventory, if it fails. */
	@Nullable
	private ItemStack[] readInventoryOrWarn(YamlConfiguration config) {
		try {
			return readInventory(config);
		} catch (IOException e) {
			SneakyCharacterManager.getInstance().getLogger().warning(
					"Failed to load inventory for character " + this.characterUUID + ": " + e.getMessage());
			return null;
		}
	}

	/**
	 * This character's saved inventory can't be read: says so, and offers the character menu to a body that wears
	 * nothing. Such a body is not sent its last-played character again and again ({@link #hasUnreadableFile}).
	 */
	private void refuseUnreadable(File file, LoadReason reason, IOException e) {
		SneakyCharacterManager plugin = SneakyCharacterManager.getInstance();
		plugin.getLogger().log(Level.SEVERE, "Refused to load " + this.key + " onto " + this.player.getName()
				+ ": the inventory in " + file + " can't be read. The file is left as it is; repair it or restore a backup", e);
		if (reason == LoadReason.BORROW) return; // whoever asked for it gets the result
		this.player.sendMessage(TextUtility.INSTANCE.convertToComponent("&4You cannot access this character right now."));
		if (get(this.player) != null) return;
		unreadable.add(this.player.getUniqueId());
		plugin.selectionMenu.openMenu(this.player);
	}

	/**
	 * True if {@code body} wears nothing because the character it logged in as has a gameplay file that can't be read.
	 * It picks another one, or logs in again once the file is repaired.
	 */
	public static boolean hasUnreadableFile(Player body) {
		return unreadable.contains(body.getUniqueId());
	}

	/**
	 * True while {@code body} carries items that a character's gameplay file has as well: it wears no character yet
	 * (it just logged in, or its load failed), and the next load replaces its inventory with the file's. Items that
	 * leave such a body would exist twice. Not for a body locked out with {@code chardisable}, nor for an account
	 * without any gameplay file: its first character starts from what it carries.
	 */
	public static boolean carriesUnloadedItems(Player body) {
		if (characterMap.containsKey(body)) return false;
		UUID id = body.getUniqueId();
		if (Bukkit.getPlayer(id) != body) return false; // an NPC
		return !ConsoleCommandCharDisable.isPlayerCharDisabled(id.toString())
				&& SneakyCharacterManager.getInstance().getConfig().getBoolean("manageInventories", true)
				&& GameplayFile.ownerHasFiles(id);
	}

	/** {@code previousName}: the name of what the body wore before, for the admins' record; null if it wore nothing. */
	private record LoadedNotice(Player body, long revision, CharacterLoadedEvent event, @Nullable String previousName) {}

	/** {@code body}'s current wear revision (see {@link #wearRevisions}), or -1 if it wears nothing. */
	static long wearRevision(Player body) {
		Long revision = wearRevisions.get(body);
		return revision == null ? -1 : revision;
	}

	/**
	 * Queues a {@link CharacterLoadedEvent} for what {@code body} wears now, made for wear revision {@code revision}.
	 * Dropped, here or when its turn comes, once the body's revision moved on (a later wear, reload, swap or removal),
	 * so no stale name goes out. Deliver with {@link #deliverLoaded}.
	 */
	static void queueLoaded(Player body, long revision, @Nullable Character previous, boolean firstLoad, boolean swap) {
		Character worn = characterMap.get(body);
		if (worn == null || wearRevision(body) != revision) return;
		loadedQueue.add(new LoadedNotice(body, revision, new CharacterLoadedEvent(body, worn.key,
				previous == null ? null : previous.key, firstLoad, swap, worn.getName()),
				previous == null ? null : previous.getName()));
	}

	/**
	 * Delivers the queued {@link CharacterLoadedEvent}s in order, each to all listeners before the next. Called while one
	 * is being delivered (a listener loaded or swapped), it returns at once: the outer call delivers what was queued
	 * after the current event, so for a body that still wears a character the last event a listener sees is what it
	 * wears now. A body taken off everything gets no event (see {@link CharacterLoadedEvent}).
	 */
	static void deliverLoaded() {
		if (deliveringLoaded) return;
		deliveringLoaded = true;
		try {
			LoadedNotice notice;
			while ((notice = loadedQueue.poll()) != null) {
				if (wearRevision(notice.body()) != notice.revision()) continue; // superseded
				reportSwitch(notice);
				Bukkit.getServer().getPluginManager().callEvent(notice.event());
			}
		} finally {
			deliveringLoaded = false;
			loadedQueue.clear(); // only left over if a call threw
		}
	}

	/**
	 * The admins' record ({@code sneakycharactermanager.character_switched}, README "The admins' record"): the body now
	 * wears another character. Reported before the {@link CharacterLoadedEvent} goes out, so it comes before whatever
	 * that event's listeners report, while the body still wears exactly this character. A reload of the worn character
	 * is not a switch.
	 */
	private static void reportSwitch(LoadedNotice notice) {
		CharacterLoadedEvent loaded = notice.event();
		CharacterKey previous = loaded.getPreviousCharacterKey();
		if (loaded.getCharacterKey().equals(previous) || !ChronicleEvent.hasListeners()) return;
		// The recorder names the actor's character through SneakyUtils' few-tick cache, which can still hold the one
		// this body wore before (a swap fires no LoadCharacterEvent; reads during a load can refill it).
		PlayerUtil.clearCachedChecks(notice.body());
		ChronicleEvent.of(SWITCHED).actor(notice.body())
				.detail("character_id", loaded.getCharacterUUID())
				.detail("character_owner", loaded.getOwnerUUID().toString())
				.detail("character_name", loaded.getCharacterName())
				.detail("previous_character_id", previous == null ? null : previous.characterId())
				.detail("previous_character_owner", previous == null ? null : previous.owner().toString())
				.detail("previous_character_name", notice.previousName())
				.detail("swap", loaded.isSwap())
				.detail("first_load", loaded.isFirstLoad())
				.fire();
	}

	public Player getPlayer() {
		return this.player;
	}

	public String getCharacterUUID() {
		return this.characterUUID;
	}

	public String getName() {
		return this.name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getNamePrefix() {
		return this.namePrefix;
	}

	public void setNamePrefix(String namePrefix) {
		this.namePrefix = namePrefix == null ? "" : namePrefix;
	}

	/**
	 * The nameplate name. A Perma (Killable) character's name is a red/black/red gradient with a skull in front, after
	 * any other prefix (a paladin's badge) (Rob, 2026-12-13).
	 */
	public String getDisplayName() {
		String prefix = this.namePrefix == null ? "" : this.namePrefix;
		if (DeadCharacters.isKillable(this.characterUUID)) return prefix + permaName(getNameUnformatted()) + getGenderSuffix();
		return prefix + this.name + getGenderSuffix();
	}

	/** The Perma look: a dark red skull, then the plain name in a red/black/red gradient. */
	static String permaName(String plainName) {
		return "<#B00000>\u2620</#B00000> <gradient:#FF1E1E:#120000:#FF1E1E>" + plainName.replace("<", "") + "</gradient>";
	}

	public String getNameUnformatted() {
		return ChatUtility.stripFormatting(this.name);
	}

	public String getSkin() {
		return this.skin;
	}

	public void setSkin(String skin) {
		this.skin = skin;
	}

	public String getSkinUUID() {
		return this.skinUUID;
	}

	public void setSkinUUID(String skinUUID) {
		this.skinUUID = skinUUID;
	}

	public String getTexture() {
		return texture;
	}

	public void setTexture(String texture) {
		this.texture = texture;
	}

	public String getSignature() {
		return signature;
	}

	public void setSignature(String signature) {
		this.signature = signature;
	}

	public boolean isSlim() {
		return this.slim;
	}

	public Gender getGender() {
		return this.gender;
	}

	public void setGender(Gender gender) {
		this.gender = gender;
	}

	public String getTitle() {
		return this.title == null ? "" : this.title;
	}

	public void setTitle(String title) {
		this.title = title == null ? "" : title;
	}

	public void addUniformVariant(String hash, String uuid, String url, String texture, String signature) {
		this.uniformVariants.put(hash, new String[]{uuid, url, texture, signature});
	}

	public String[] getUniformVariant(String hash) {
		return this.uniformVariants.get(hash);
	}

	public void clearUniformVariants() {
		this.uniformVariants.clear();
	}

	public Map<String, String[]> getUniformVariants() {
		return this.uniformVariants;
	}

	public String getGenderSuffix() {
		if (this.gender == null) return "";
		String path = "gender-suffixes." + this.gender.toConfigKey();
		return SneakyCharacterManager.getInstance().getConfig().getString(path, "");
	}

	private List<Map<String, Object>> serializeAttributes() {
		List<Map<String, Object>> serialized = new ArrayList<>();

		for (Attribute attribute : Registry.ATTRIBUTE) {
			AttributeInstance instance = this.player.getAttribute(attribute);
			if (instance == null)
				continue;

			double defaultValue = defaultFor(attribute, instance);
			double baseValue = instance.getBaseValue();
			Collection<AttributeModifier> modifiers = instance.getModifiers();
			if (modifiers == null) continue;

			boolean hasModifiers = modifiers != null && !modifiers.isEmpty();
			boolean baseDiffers = Double.compare(baseValue, defaultValue) != 0;

			if (!baseDiffers && !hasModifiers)
				continue; // only store non-default attributes

			Map<String, Object> data = new HashMap<>();
			data.put("key", attribute.getKey().toString());
			data.put("base", baseValue);

			if (hasModifiers) {
				List<Map<String, Object>> modifierList = new ArrayList<>();
				Collection<AttributeModifier> typeDefaults = getTypeDefaultModifiers(attribute);
				for (AttributeModifier modifier : modifiers) {
					if (isVanillaModifier(modifier) || typeDefaults.contains(modifier)) continue; // skip vanilla/type defaults
					Map<String, Object> modMap = new HashMap<>();
					NamespacedKey modKey = modifier.getKey();
					if (modKey != null) {
						modMap.put("key", modKey.toString());
					} else {
						continue;
					}
					modMap.put("name", modifier.getName());
					modMap.put("amount", modifier.getAmount());
					modMap.put("operation", modifier.getOperation().name());
					if (modifier.getSlotGroup() != null) {
						modMap.put("slot", modifier.getSlotGroup().toString());
					}
					modifierList.add(modMap);
				}
				data.put("modifiers", modifierList);
			}

			serialized.add(data);
		}

		return serialized;
	}

	private void applyAttributes(YamlConfiguration config) {
		// Always reset to defaults to avoid leaking values across characters
		resetAttributesToDefaults();

		if (!config.contains("attributes"))
			return;

		List<Map<?, ?>> attributes = config.getMapList("attributes");
		for (Map<?, ?> entry : attributes) {
			try {
				String key = entry.get("key").toString();
				Attribute attribute = Registry.ATTRIBUTE.get(NamespacedKey.fromString(key));
				if (attribute == null)
					continue;
				AttributeInstance instance = this.player.getAttribute(attribute);
				if (instance == null)
					continue;

				if (entry.containsKey("base")) {
					double base = Double.parseDouble(entry.get("base").toString());
					instance.setBaseValue(base);
				}

				if (entry.containsKey("modifiers")) {
					List<?> modListRaw = (List<?>) entry.get("modifiers");
					for (Object modObj : modListRaw) {
						if (!(modObj instanceof Map))
							continue;
						Map<?, ?> mod = (Map<?, ?>) modObj;
						double amount = Double.parseDouble(mod.get("amount").toString());
						AttributeModifier.Operation operation = AttributeModifier.Operation
								.valueOf(mod.get("operation").toString());

						NamespacedKey modKey = mod.containsKey("key") ? NamespacedKey.fromString(mod.get("key").toString()) : null;
						if (modKey == null) continue; // ignore legacy/unknown modifiers

						AttributeModifier modifier;
						if (mod.containsKey("slot")) {
							String slotName = mod.get("slot").toString();
							EquipmentSlotGroup slot = EquipmentSlotGroup.getByName(slotName);
							if (slot != null) {
								modifier = new AttributeModifier(modKey, amount, operation, slot);
							} else {
								modifier = new AttributeModifier(modKey, amount, operation);
							}
						} else {
							modifier = new AttributeModifier(modKey, amount, operation);
						}

						instance.addModifier(modifier);
					}
				}
			} catch (Exception e) {
				SneakyCharacterManager.getInstance().getLogger()
						.warning("Failed to apply attributes for a character entry: " + e.getMessage());
			}
		}
	}

	private void resetAttributesToDefaults() {
		for (Attribute attribute : Registry.ATTRIBUTE) {
			AttributeInstance instance = this.player.getAttribute(attribute);
			if (instance == null) continue;

			for (AttributeModifier modifier : new ArrayList<>(instance.getModifiers())) {
				instance.removeModifier(modifier);
			}
			instance.setBaseValue(defaultFor(attribute, instance));
			for (AttributeModifier mod : getTypeDefaultModifiers(attribute)) {
				instance.addModifier(mod);
			}
		}
	}

	private boolean isVanillaModifier(AttributeModifier modifier) {
		NamespacedKey key = modifier.getKey();
		return key != null && "minecraft".equals(key.getNamespace());
	}

	private double defaultFor(Attribute attribute, AttributeInstance instance) {
		NamespacedKey key = attribute.getKey();
		String keyString = key != null ? key.toString().toLowerCase() : "";
		if (keyString.contains("movement_speed")) return 0.1D;
		if (keyString.contains("attack_damage")) return 1.0D;

		// Fallback for runtimes where getKey may be null
		String asString = attribute.toString().toLowerCase();
		if (asString.contains("movement_speed")) return 0.1D;
		if (asString.contains("attack_damage")) return 1.0D;

		return instance.getDefaultValue();
	}

	private Collection<AttributeModifier> getTypeDefaultModifiers(Attribute attribute) {
		return List.of();
	}

	public void setSlim(boolean slim) {
		this.slim = slim;
	}

	public void setFirstLoad(boolean firstLoad) {
		this.firstLoad = firstLoad;
	}

	public boolean isFirstLoad() {
		return this.firstLoad;
	}

	/**
	 * Writes the wearer's live location, inventory and attributes to this character's (the owner's) file. Does
	 * nothing while the wearer is in a swap that already saved it ({@link CharacterSwap#blocksSave}).
	 */
	public void save() {
		if (this.player == null) return;
		if (CharacterSwap.blocksSave(this.player)) {
			SneakyCharacterManager.getInstance().getLogger().fine("Skipped saving " + this.key + ": "
					+ this.player.getName() + " is in the middle of a swap");
			return;
		}
		write();
	}

	/**
	 * Like save(), and tells when it is done: the future completes normally once this character's file,
	 * with the wearer's state as it was when this was called, is on disk. It completes exceptionally when
	 * nothing was saved (no wearer, the player no longer wears this character, or the wearer is in a swap that
	 * already saved it) or when the write failed. It may complete on any thread. Call it on the main thread: it
	 * reads the wearer's inventory.
	 *
	 * <p><b>What is in the file.</b> The inventory is part of it only while this plugin manages inventories
	 * ({@code manageInventories}, on by default). With that off the inventory lives in the server's own player
	 * data, which this does not save: a caller that needs the inventory on disk also calls
	 * {@code Player#saveData()}. An item on the cursor or in an open crafting grid is not in the inventory.
	 *
	 * <p><b>On disk</b> means SCM's file writer wrote the content to a temporary file next to the target, forced it
	 * to the storage device ({@code FileChannel.force(true)}), and atomically renamed it over the file. The directory
	 * is not synced, so the rename survives a server crash but is not guaranteed to survive a power loss or OS crash.
	 *
	 * <p><b>Thread.</b> Normally the future completes on SCM's single file-writer thread
	 * ({@code sneakycharacters-file-writer}). It is already complete when this returns if nothing was saved, or if
	 * the writer no longer accepts writes (SCM disabling). Dependent stages that are not {@code ...Async} run on the
	 * writer thread and hold up every queued write behind them: hop to the main thread (or another executor) before
	 * touching Bukkit state or doing anything slow, and never block on the future, on the main thread or in such a
	 * stage. A stage added after the write has finished runs on the thread that adds it.
	 *
	 * <p><b>Order.</b> The writer runs every write, for every file, one at a time in the order they were queued, and
	 * completes each write's future right after its rename and before it starts the next. So at the moment this
	 * future completes, the file holds this save's content, and a later save of the same character cannot land
	 * before it; by the time a caller is back on the main thread a later save may already have replaced it. A
	 * failed write leaves the previous file in place.
	 */
	public CompletableFuture<Void> saveAndWait() {
		if (this.player == null) {
			return CompletableFuture.failedFuture(new IllegalStateException("Not saved: " + this.key + " has no wearer"));
		}
		if (characterMap.get(this.player) != this) {
			// A reference kept from before a switch or a quit: writing now would put what the player carries as
			// another character into this character's file.
			return CompletableFuture.failedFuture(new IllegalStateException("Not saved: " + this.player.getName()
					+ " no longer wears " + this.key));
		}
		if (CharacterSwap.blocksSave(this.player)) {
			SneakyCharacterManager.getInstance().getLogger().fine("Skipped saving " + this.key + ": "
					+ this.player.getName() + " is in the middle of a swap");
			return CompletableFuture.failedFuture(new IllegalStateException("Not saved: " + this.key + "'s wearer "
					+ this.player.getName() + " is in the middle of a swap that already saved it"));
		}
		return write();
	}

	/** {@link #save()} without the swap guard: only the swap itself saves a character mid-swap. */
	CompletableFuture<Void> write() {
		return GameplayFile.write(GameplayFile.of(this.key), snapshot().saveToString());
	}

	/** The wearer's live gameplay state, in the gameplay file's format. */
	private YamlConfiguration snapshot() {
		YamlConfiguration config = new YamlConfiguration();

		Location playerLocation = this.player.getLocation();
		config.set("location", playerLocation);
		config.set(Playtime.KEY, getPlaytimeSeconds());

		if (SneakyCharacterManager.getInstance().getConfig().getBoolean("manageInventories", true)) {
			String inventoryYaml = InventoryUtility.inventoryToPaperYaml(this.player.getInventory());
			config.set("inventory", inventoryYaml);
		}

		if (SneakyCharacterManager.getInstance().getConfig().getBoolean("manageAttributes", false)) {
			config.set("attributes", serializeAttributes());
		}
		return config;
	}

	/** Seconds this character has been played, counting the time it has been worn since it was put on. */
	public long getPlaytimeSeconds() {
		return Playtime.total(this.playtimeBase, this.wornSince, System.currentTimeMillis());
	}

	public CharacterKey getKey() {
		return this.key;
	}

	public UUID getOwnerUUID() {
		return this.key.owner();
	}

	@Nullable
	public static Character get(Player player) {
		return characterMap.get(player);
	}

	public static Collection<Character> getAll() {
		return characterMap.values();
	}

	/**
	 * {@code player} quit ({@link PuppetLeaveEvent.Reason#QUIT}) or was locked out of its characters
	 * ({@link PuppetLeaveEvent.Reason#LOCKED_OUT}): it stops wearing its character, without saving it.
	 */
	public static void remove(Player player, PuppetLeaveEvent.Reason reason) {
		Character worn = takeOff(player);
		HolderRegistry.forget(player);
		unreadable.remove(player.getUniqueId());
		playerCharactersCache.remove(player.getUniqueId());
		left(player, worn, reason);
	}

	/**
	 * Puts {@code character} on {@code body} and returns what it wore before. With {@link #takeOff}, the only place
	 * that changes what a body wears; each caller reports a borrowed character leaving ({@link #left}), except a
	 * swap ({@link #exchange}), which fires nothing.
	 */
	@Nullable
	private static Character wear(Player body, Character character) {
		Character previous = characterMap.put(body, character);
		if (previous != null) holders.remove(previous.key, body);
		holders.put(character.key, body);
		wearRevisions.put(body, ++lastRevision);
		unreadable.remove(body.getUniqueId());
		return previous;
	}

	/**
	 * A swap: {@code a} and {@code b} trade the characters they wear, and each character's wearer becomes the other
	 * body. Changes the registry through {@link #wear} only, with no call-out in between, so nobody sees the half-way
	 * state. Fires nothing; puppet bookkeeping ({@link #borrowedBy}) follows from what each body wears.
	 */
	static void exchange(Player a, Player b) {
		Character x = characterMap.get(a);
		Character y = characterMap.get(b);
		if (x == null || y == null || a == b) throw new IllegalStateException("A swap needs two bodies that each wear a character");
		wear(a, y);
		wear(b, x);
		x.player = b;
		y.player = a;
	}

	/** {@code body} stops wearing its character, without saving it. Returns what it wore; see {@link #wear}. */
	@Nullable
	static Character takeOff(Player body) {
		Character previous = characterMap.remove(body);
		if (previous != null) holders.remove(previous.key, body);
		wearRevisions.remove(body);
		return previous;
	}

	/**
	 * {@code body} no longer wears {@code worn}: if it was borrowed (not the body's own), fires
	 * {@link PuppetLeaveEvent}. Call once the change is complete, so listeners see the body's new state.
	 */
	static void left(Player body, @Nullable Character worn, PuppetLeaveEvent.Reason reason) {
		if (worn == null || worn.getOwnerUUID().equals(body.getUniqueId())) return;
		Bukkit.getServer().getPluginManager().callEvent(new PuppetLeaveEvent(body, worn.key, reason));
	}

	/** The character {@code body} wears if another player owns it, or null. */
	@Nullable
	public static CharacterKey borrowedBy(Player body) {
		Character worn = characterMap.get(body);
		return worn == null || worn.getOwnerUUID().equals(body.getUniqueId()) ? null : worn.key;
	}

	public static List<Character> getPlayerCharacters(UUID playerUUID) {
		return playerCharactersCache.getOrDefault(playerUUID, new ArrayList<>());
	}

	public static void updatePlayerCharacters(UUID playerUUID, List<Character> characters) {
		playerCharactersCache.put(playerUUID, new ArrayList<>(characters));
	}

	/** Saves every worn character now, in one go (SCM disabling). The regular autosave is {@link Autosave}. */
	public static void saveAll() {
		for (Player player : wearers()) saveWorn(player);
	}

	/** The bodies that wear a character right now. */
	static List<Player> wearers() {
		return new ArrayList<>(characterMap.keySet());
	}

	/** Saves what {@code player} wears, if anything; a body that is offline is taken off its character instead. */
	static void saveWorn(Player player) {
		Character character = get(player);
		if (character == null) return;
		if (player.isOnline()) {
			character.save();
		} else {
			SneakyCharacterManager.getInstance().getLogger().severe(
					"SneakyCharacterManager found an offline player on the characterMap. They have been removed, but this should never happen: "
							+ player.getName());
			left(player, takeOff(player), PuppetLeaveEvent.Reason.QUIT);
		}
	}

	public static boolean isPlayedMapped(Player player) {
		return characterMap.containsKey(player);
	}

	/**
	 * True if {@code body} is wearing exactly this character (same owner and ID) right now.
	 *
	 * <p>This is the guard for deferred work: anything that finishes later (async result, open menu or dialog, chat
	 * button) keeps the key it started for, writes only to that key, and touches the body or its worn character only
	 * while this returns true. An offline body wears nothing.
	 */
	public static boolean isWearing(Player body, CharacterKey key) {
		Character worn = characterMap.get(body);
		return worn != null && worn.key.equals(key);
	}

	/**
	 * Resolves a bare character ID against what {@code body} is wearing: the worn character's key if the IDs match,
	 * otherwise null. Only for old entry points that pass an ID without an owner; never guess the owner from the body.
	 */
	@Nullable
	public static CharacterKey wornKey(Player body, String characterId) {
		Character worn = characterMap.get(body);
		return worn != null && worn.characterUUID.equals(characterId) ? worn.key : null;
	}

	/**
	 * The body wearing this character right now, or null. This is the holder registry ({@link HolderRegistry});
	 * safe to read from any thread, but only the main thread's answer is current.
	 */
	@Nullable
	public static Player wearerOf(CharacterKey key) {
		return holders.get(key);
	}

	public static boolean canPlayerLoadCharacter(Player player, String characterUUID) {
		// dead characters stay dead, bypass or not: only Monica's Lifenote or /charadmin revive brings them back
		if (DeadCharacters.isDead(characterUUID) && !DeadCharacters.isPlayableDead())
			return false;
		if (player.hasPermission(SneakyCharacterManager.IDENTIFIER + ".admin.bypass.characterlocks"))
			return true;

		Boolean characterPerm = null;
		for (PermissionAttachmentInfo permission : player.getEffectivePermissions()) {
			if (permission.getPermission().equals(SneakyCharacterManager.IDENTIFIER + ".character." + characterUUID)) {
				characterPerm = permission.getValue();
			}
		}

		if ((characterPerm == null && !player.hasPermission(SneakyCharacterManager.IDENTIFIER + ".character.*")) ||
				(characterPerm != null && !characterPerm)) {
			return false;
		}

		return true;
	}
}
