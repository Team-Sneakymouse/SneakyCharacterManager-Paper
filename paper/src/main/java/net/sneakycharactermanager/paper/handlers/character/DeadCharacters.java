package net.sneakycharactermanager.paper.handlers.character;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import com.sneakyutils.signals.ChronicleEvent;

import net.sneakycharactermanager.paper.SneakyCharacterManager;

/**
 * Dead and Killable characters. A Killable character that dies becomes Dead: it can't be loaded (the owner is put on
 * their Jimmy), /char shows it as DEAD, and only Monica Rupert's Lifenote (SneakySDG {@code /lifenoterevive}) or
 * {@code /charadmin revive} brings it back. Its revive cost (Monica's money-vision worth, in doom clock seconds) is
 * locked in when it dies.
 *
 * <p>Runtime data on this server, keyed by character ID: {@code dead-characters.yml} (SneakySDG and SneakyMobile read
 * it, so its format is a contract: see {@link #serialize}) and {@code killable-characters.txt}, one ID per line.
 */
public final class DeadCharacters {

    /** One dead character, as SneakySDG and SneakyMobile read it. */
    public record Entry(String characterId, UUID owner, String name, String skin, boolean slim, String texture,
                        String signature, long cost, long died) {}

    /** The most a revive ever costs, in doom clock seconds (Rob, 2026-12-13). */
    public static final long MAX_COST = 115_000_000L;

    private static final Map<String, Entry> dead = Collections.synchronizedMap(new LinkedHashMap<>());
    private static final Set<String> killable = Collections.synchronizedSet(new LinkedHashSet<>());

    /** Chronicle type ids (contracts for their readers: never rename); README "The admins' record". */
    static final String DIED = "sneakycharactermanager.character_died";
    static final String REVIVED = "sneakycharactermanager.character_revived";
    static final String KILLABLE_CHANGED = "sneakycharactermanager.character_killable_changed";

    private DeadCharacters() {}

    /** Reads both files (plugin enable, main thread; they are small). */
    public static void load() {
        SneakyCharacterManager plugin = SneakyCharacterManager.getInstance();
        dead.clear();
        killable.clear();
        try {
            Path d = deadFile();
            if (Files.exists(d)) dead.putAll(parse(Files.readString(d)));
            Path k = killableFile();
            if (Files.exists(k)) killable.addAll(parseIds(Files.readString(k)));
        } catch (IOException | InvalidConfigurationException | RuntimeException failure) {
            plugin.getLogger().log(Level.SEVERE, "Couldn't read the dead/killable character files", failure);
        }
    }

    public static boolean isDead(String characterId) {
        return characterId != null && dead.containsKey(characterId);
    }

    public static Entry get(String characterId) {
        return characterId == null ? null : dead.get(characterId);
    }

    public static List<Entry> list() {
        synchronized (dead) {
            return List.copyOf(dead.values());
        }
    }

    public static boolean isKillable(String characterId) {
        return characterId != null && killable.contains(characterId);
    }

    /** Marks a character Killable (Perma) or not; its wearer's nameplate shows it at once. */
    public static void setKillable(String characterId, boolean on) {
        boolean changed = on ? killable.add(characterId) : killable.remove(characterId);
        if (!changed) return;
        saveKillable();
        changedKillable(characterId, on, false);
        if (ChronicleEvent.hasListeners()) aboutCharacter(KILLABLE_CHANGED, characterId).detail("killable", on).fire();
    }

    /** The online player wearing the character, or null. */
    public static Player wearer(String characterId) {
        for (Character c : Character.getAll())
            if (c.getCharacterUUID().equals(characterId) && c.getPlayer() != null && c.getPlayer().isOnline()) return c.getPlayer();
        return null;
    }

    /** Redraws the wearer's nameplate and tells other plugins, on the main thread. */
    private static void changedKillable(String characterId, boolean on, boolean died) {
        SneakyCharacterManager plugin = SneakyCharacterManager.getInstance();
        if (plugin == null) return;
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(plugin, () -> changedKillable(characterId, on, died));
            return;
        }
        Player p = wearer(characterId);
        if (p != null) {
            Character c = Character.get(p);
            if (c != null && plugin.nametagManager != null) plugin.nametagManager.nicknamePlayer(p, c.getDisplayName());
        }
        Bukkit.getPluginManager().callEvent(new KillableChangeEvent(characterId, on, died, p));
    }

    /**
     * Whether a dead character can be played by its owner (off by default: a dead character is locked and its owner
     * wakes up as Jimmy). Another plugin turns it on when it looks after the dead itself: SneakyMobile's Clerics keep
     * the owner a spectator by their body until a cleric revives them. Not saved: that plugin sets it on each enable.
     */
    private static volatile boolean playableDead;

    public static void setPlayableDead(boolean on) {
        playableDead = on;
    }

    public static boolean isPlayableDead() {
        return playableDead;
    }

    /** Marks a character Dead (it stops being Killable). */
    public static void markDead(Entry entry) {
        dead.put(entry.characterId(), entry);
        boolean was = killable.remove(entry.characterId());
        if (was) saveKillable();
        saveDead();
        if (was) changedKillable(entry.characterId(), false, true);
    }

    /** Clears Dead; false if it wasn't dead. */
    public static boolean revive(String characterId) {
        Entry entry = characterId == null ? null : dead.remove(characterId);
        if (entry == null) return false;
        saveDead();
        if (ChronicleEvent.hasListeners()) {
            aboutCharacter(REVIVED, characterId)
                    .detail("character_owner", entry.owner().toString())
                    .detail("character_name", entry.name())
                    .detail("revive_cost", entry.cost())
                    .fire();
        }
        return true;
    }

    /**
     * The admins' record: {@code player}'s worn character died for good. {@code killer}: the player who killed them, or
     * null. {@code whileKillable}: they died while Killable; otherwise an admin or another plugin marked them Dead.
     */
    public static void reportDeath(Player player, Entry entry, Player killer, boolean whileKillable) {
        if (!ChronicleEvent.hasListeners()) return;
        // An NPC with a player's body is no account: it is left out, as SneakyChronicle's own player.death does.
        Player by = killer == null || Bukkit.getPlayer(killer.getUniqueId()) == null ? null : killer;
        ChronicleEvent.of(DIED).actor(player).target(by)
                .detail("character_id", entry.characterId())
                .detail("character_owner", entry.owner().toString())
                .detail("character_name", entry.name())
                .detail("revive_cost", entry.cost())
                .detail("while_killable", whileKillable)
                .fire();
    }

    /** A report of something done to a character: to its online wearer, where they stand, or else to the character. */
    private static ChronicleEvent.Builder aboutCharacter(String type, String characterId) {
        ChronicleEvent.Builder report = ChronicleEvent.of(type).detail("character_id", characterId);
        Player wearer = wearer(characterId);
        if (wearer != null) return report.target(wearer).at(wearer.getLocation());
        try {
            return report.targetCharacter(UUID.fromString(characterId));
        } catch (IllegalArgumentException notAUuid) {
            return report;
        }
    }

    /** The cost to revive for a money-vision worth: whole doom clock seconds, 1 to {@link #MAX_COST}. */
    public static long cost(String networth) {
        if (networth == null) return 1;
        String digits = networth.trim().replace(",", "");
        try {
            double v = Double.parseDouble(digits);
            if (Double.isNaN(v) || v < 1) return 1;
            return v >= MAX_COST ? MAX_COST : Math.round(v);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    /** A cost between 1 and {@link #MAX_COST} (older entries were locked in uncapped). */
    public static long capCost(long cost) {
        return Math.max(1, Math.min(MAX_COST, cost));
    }

    static Map<String, Entry> parse(String yaml) throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(yaml);
        Map<String, Entry> out = new LinkedHashMap<>();
        for (String id : y.getKeys(false)) {
            ConfigurationSection s = y.getConfigurationSection(id);
            if (s == null) continue;
            UUID owner;
            try {
                owner = UUID.fromString(s.getString("owner", ""));
            } catch (IllegalArgumentException e) {
                continue;
            }
            out.put(id, new Entry(id, owner, s.getString("name", ""), s.getString("skin", ""), s.getBoolean("slim"),
                    s.getString("texture", ""), s.getString("signature", ""), capCost(s.getLong("cost", 1)),
                    s.getLong("died")));
        }
        return out;
    }

    /** The {@code dead-characters.yml} format (see the class comment). */
    static String serialize(List<Entry> entries) {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("Dead characters (SneakyCharacterManager runtime data; SneakySDG and SneakyMobile read it).",
                "cost: doom clock seconds to revive, locked in at death, at most 115,000,000."));
        for (Entry e : entries) {
            ConfigurationSection s = y.createSection(e.characterId());
            s.set("owner", e.owner().toString());
            s.set("name", e.name());
            s.set("skin", e.skin() == null ? "" : e.skin());
            s.set("slim", e.slim());
            s.set("texture", e.texture() == null ? "" : e.texture());
            s.set("signature", e.signature() == null ? "" : e.signature());
            s.set("cost", e.cost());
            s.set("died", e.died());
        }
        return y.saveToString();
    }

    static List<String> parseIds(String content) {
        List<String> ids = new ArrayList<>();
        for (String line : content.split("\\R")) {
            String id = line.trim();
            if (!id.isEmpty() && !ids.contains(id)) ids.add(id);
        }
        return ids;
    }

    private static void saveDead() {
        SneakyCharacterManager.getInstance().writeFile(deadFile(), serialize(list()));
    }

    private static void saveKillable() {
        List<String> ids;
        synchronized (killable) {
            ids = List.copyOf(killable);
        }
        SneakyCharacterManager.getInstance().writeFile(killableFile(), ids.isEmpty() ? "" : String.join("\n", ids) + "\n");
    }

    private static Path deadFile() {
        return new File(SneakyCharacterManager.getInstance().getDataFolder(), "dead-characters.yml").toPath().toAbsolutePath();
    }

    private static Path killableFile() {
        return new File(SneakyCharacterManager.getInstance().getDataFolder(), "killable-characters.txt").toPath().toAbsolutePath();
    }
}
