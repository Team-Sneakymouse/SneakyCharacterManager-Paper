package net.sneakycharactermanager.paper.handlers.character;


import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;

import com.sneakyutils.util.DisplayOnlyInventoryHolder;
import com.sneakyutils.util.InventoryUtility;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.inventory.InventoryInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;
import com.destroystokyo.paper.profile.ProfileProperty;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextDecoration;
import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.api.character.CharacterKey;
import net.sneakycharactermanager.paper.api.menu.NpcButton;
import net.sneakycharactermanager.paper.api.wallet.WalletScreen;
import net.sneakycharactermanager.paper.handlers.character.menu.MenuItems;
import net.sneakycharactermanager.paper.handlers.character.menu.MenuMask;
import net.sneakycharactermanager.paper.handlers.character.menu.MenuRaces;
import net.sneakycharactermanager.paper.handlers.character.menu.MenuText;
import net.sneakycharactermanager.paper.handlers.character.menu.UrealmsCards;
import net.sneakycharactermanager.paper.handlers.skins.SkinApplyContext;
import net.sneakycharactermanager.paper.handlers.skins.SkinApplyService;
import net.sneakycharactermanager.paper.handlers.skins.SkinCache;
import net.sneakycharactermanager.paper.handlers.skins.SkinQueue;
import net.sneakycharactermanager.paper.util.ProxyMessagingUtil;
import com.sneakyutils.util.TextUtility;
import net.sneakycharactermanager.paper.util.SkinUtil;

public class CharacterSelectionMenu implements Listener {

    public Map<String, CharacterMenuHolder> activeMenus;

    protected NamespacedKey characterKey;

    public static final String CHARACTER_SLOTS_PERMISSION_NODE = SneakyCharacterManager.IDENTIFIER + ".characterslots.";
    private static final int MENU_SIZE = 54;
    /** Slot 0 is the crest in the art, so characters start at 1. */
    private static final int FIRST_CHARACTER_SLOT = 1;
    private static final int LAST_CHARACTER_SLOT = 44;
    private static final int CHARS_PER_PAGE = LAST_CHARACTER_SLOT - FIRST_CHARACTER_SLOT + 1;
    private static final int PREV_BUTTON_SLOT = 46;
    private static final int NEXT_BUTTON_SLOT = 53;
    private static final int COLOR_GOLD = 0xFFD36B;
    private static final int COLOR_PALE = 0xC8C8C8;
    private static final int COLOR_RED = 0xFF3B30;
    /** SneakyItems' mouse glyphs (font lom:default, which the default font includes), as magic items write them. */
    static final String LEFT_CLICK = "&f\uE000 ";
    static final String RIGHT_CLICK = "&f\uE001 ";
    static final String KEY_F = "&eF ";

    /** Masks the opener's own slots as the panel while a /char menu is open. */
    final MenuMask mask = new MenuMask(SneakyCharacterManager.getInstance());

    public class CharacterMenuHolder implements DisplayOnlyInventoryHolder {

        protected final String playerUUID;

        protected OfflinePlayer offlinePlayer = null;
        protected Player player = null;
        protected final Player opener;
        private Inventory inventory;
        protected int currentPage = 1;
        protected List<Character> allCharacters = new ArrayList<>();
        /** The character shown in the panel (its ID), or null. */
        protected String selected;
        /** The panel's data per character ID, loaded the first time each is previewed. */
        private final Map<String, CharacterPanel> panels = new HashMap<>();
        /** Top slot -> character ID, and the create slots, of the page on screen. */
        private final Map<Integer, String> slotCharacters = new HashMap<>();
        private final Set<Integer> createSlots = new HashSet<>();
        /** What the opener's own 36 slots show (the panel): 0..26 their inventory rows, 27..35 the hotbar. */
        private final ItemStack[] fake = new ItemStack[36];
        private Component shownTitle;
        /** True while the menu is reopened for a new title, so its close isn't the menu closing. */
        boolean reopening = false;
        private boolean redrawQueued = false;

        boolean updated = false;
        /** The character picked up with F to move (its ID), or null. */
        protected String pickedUp;
        /** The owner's /char order, loading alongside the character list. */
        private CompletableFuture<List<String>> order;

        public CharacterMenuHolder(OfflinePlayer player, Player opener) {
            if(player.isOnline()){
                this.player = (Player) player;
            }else{
                this.offlinePlayer = player;
            }

            this.opener = opener;
            if (this.player == null){
                this.playerUUID = this.offlinePlayer.getUniqueId() == null ? "" : this.offlinePlayer.getUniqueId().toString();
            }else{
                this.playerUUID = this.player.getUniqueId().toString();
            }
            this.order = this.playerUUID.isEmpty() ? CompletableFuture.completedFuture(List.of())
                    : CharacterOrder.load(UUID.fromString(this.playerUUID));
            this.shownTitle = title();
            this.inventory = Bukkit.createInventory(this, MENU_SIZE, this.shownTitle);
            fill();

            requestCharacterList();
        }

        /** The character heads' tooltip lines. */
        protected List<String> characterHints(Character character) {
            List<String> lines = new ArrayList<>();
            lines.add(LEFT_CLICK + (DeadCharacters.isDead(character.getCharacterUUID()) && !DeadCharacters.isPlayableDead() ? "&7Show." : "&7Show, again to play."));
            if (character.isJimmy()) {
                lines.add("&8Everyone has a Jimmy. He stays first,");
                lines.add("&8keeps his name and skin, and needs no slot.");
            } else if (pickedUp == null) {
                lines.add(KEY_F + "&7Pick up to move it.");
            } else if (pickedUp.equals(character.getCharacterUUID())) {
                lines.add(KEY_F + "&7Put it back.");
            } else {
                lines.add(KEY_F + "&7Move " + strip(characterName(pickedUp)) + " here.");
            }
            return lines;
        }

        protected boolean isAdmin() {
            return false;
        }

        private void requestCharacterList() {
            ProxyMessagingUtil.sendByteArray(this.opener, "syncCharacters", playerUUID, opener.getUniqueId().toString() + "|openGUI");
        }

        private void receivedCharacterList(List<Character> characters) {
            if (updated) return;

            updated = true;
            this.order.whenComplete((order, failure) -> {
                this.allCharacters = CharacterOrder.sorted(characters, Character::getCharacterUUID, playerUUID,
                        order == null ? List.of() : order);
                if (this.selected == null) this.selected = defaultSelection();
                displayCurrentPage();
            });
        }

        /** The character the owner is playing, if it's in the list, else the first one. */
        private String defaultSelection() {
            if (allCharacters.isEmpty()) return null;
            if (this.player != null) {
                for (Character c : allCharacters)
                    if (Character.isWearing(this.player, CharacterKey.of(playerUUID, c.getCharacterUUID()))) return c.getCharacterUUID();
            }
            return allCharacters.get(0).getCharacterUUID();
        }

        /** Opens the menu for the opener, its own slots masked as the panel. */
        void open() {
            mask.opening(this.opener, MENU_SIZE);
            this.opener.openInventory(this.inventory);
            mask.opened(this.opener);
            mask.show(this.opener, this.fake);
            this.opener.updateInventory();
        }

        /** Redraws the whole screen: the page, the panel and the title (reopened when the title changed). */
        public void displayCurrentPage() {
            Component title = title();
            if (!title.equals(this.shownTitle) && this.opener.isOnline()
                    && this.opener.getOpenInventory().getTopInventory().getHolder(false) == this) {
                this.shownTitle = title;
                this.inventory = Bukkit.createInventory(this, MENU_SIZE, title);
                fill();
                this.reopening = true;
                try {
                    open();
                } finally {
                    this.reopening = false;
                }
                return;
            }
            fill();
            mask.show(this.opener, this.fake);
            if (this.opener.getOpenInventory().getTopInventory().getHolder(false) == this) this.opener.updateInventory();
        }

        private int pages() {
            int slots = allCharacters.size() + (canCreate() ? 1 : 0);
            return Math.max(1, (slots + CHARS_PER_PAGE - 1) / CHARS_PER_PAGE);
        }

        /** Characters that take a slot: all but Jimmy. */
        private int usedSlots() {
            int n = 0;
            for (Character c : allCharacters) if (!c.isJimmy()) n++;
            return n;
        }

        private boolean canCreate() {
            return this.getClass().equals(CharacterMenuHolder.class) && this.player != null
                    && CharacterSlots.max(this.player) > usedSlots();
        }

        /** Puts the page's items into the chest and the panel's into {@link #fake}. */
        private void fill() {
            Inventory inv = this.inventory;
            inv.clear();
            slotCharacters.clear();
            createSlots.clear();
            Arrays.fill(this.fake, null);

            // the screen art is in the title (MenuText.screen): items would cover the title's text

            int startIndex = (currentPage - 1) * CHARS_PER_PAGE;
            int endIndex = Math.min(startIndex + CHARS_PER_PAGE, allCharacters.size());
            for (int i = startIndex; i < endIndex; i++) {
                int slot = FIRST_CHARACTER_SLOT + (i - startIndex);
                Character character = allCharacters.get(i);
                if (addItem(inv, character, slot)) slotCharacters.put(slot, character.getCharacterUUID());
            }

            if (canCreate()) {
                int openSlots = CharacterSlots.max(this.player) - usedSlots();
                ItemStack create = MenuItems.icon("create", "&2Create Character",
                        pickedUp != null ? List.of(LEFT_CLICK + "&7Make a new character.", KEY_F + "&7Move "
                                + strip(characterName(pickedUp)) + " to the end.")
                                : List.of(LEFT_CLICK + "&7Make a new character."));
                int first = FIRST_CHARACTER_SLOT + Math.max(0, endIndex - startIndex);
                if (allCharacters.size() <= currentPage * CHARS_PER_PAGE) {
                    for (int i = 0; i < openSlots && first + i <= LAST_CHARACTER_SLOT; i++) {
                        inv.setItem(first + i, create);
                        createSlots.add(first + i);
                    }
                }
            }

            if (currentPage > 1) inv.setItem(PREV_BUTTON_SLOT, MenuItems.icon("prev", "&a< Previous Page", List.of(LEFT_CLICK + "&7Turn the page.")));
            if (currentPage < pages()) inv.setItem(NEXT_BUTTON_SLOT, MenuItems.icon("next", "&aNext Page >", List.of(LEFT_CLICK + "&7Turn the page.")));

            fillPanel();
        }

        private Character selectedCharacter() {
            if (selected == null) return null;
            for (Character c : allCharacters) if (c.getCharacterUUID().equals(selected)) return c;
            return null;
        }

        private CharacterPanel panel(Character character) {
            return panels.computeIfAbsent(character.getCharacterUUID(), id -> {
                CharacterPanel p = new CharacterPanel(character.getKey());
                p.load(this::queueRedraw);
                return p;
            });
        }

        /** One redraw next tick for however many lookups land this tick (each new title reopens the menu). */
        private void queueRedraw() {
            if (redrawQueued) return;
            redrawQueued = true;
            Bukkit.getScheduler().runTask(SneakyCharacterManager.getInstance(), () -> {
                redrawQueued = false;
                if (this.opener.isOnline() && this.opener.getOpenInventory().getTopInventory().getHolder(false) == this)
                    displayCurrentPage();
            });
        }

        /**
         * The panel's items: the portrait and invisible tooltip buttons over the art (wallet row, Play, race / played /
         * level). Everything else that's seen is art or text in {@link #title()}: the player's slots here are fakes the
         * client may drop on a click (they'd vanish), and the hotbar row also shows in the HUD.
         */
        private void fillPanel() {
            Character c = selectedCharacter();
            if (c == null) return;
            CharacterPanel p = panel(c);

            boolean dead = DeadCharacters.isDead(c.getCharacterUUID());
            ItemStack portrait = head(c, dead ? "charmenu_portrait_dead" : "charmenu_portrait");
            portrait.editMeta(m -> m.displayName(TextUtility.INSTANCE.convertToComponent("&e" + c.getName())));
            setFake(6, 0, portrait);   // the model fills the 2 x 2 box (cols 0-1, rows 6-7) from here
            ItemStack named = MenuItems.button("&e" + c.getName(), List.of());
            setFake(6, 1, named);
            setFake(7, 0, named);
            setFake(7, 1, named);

            ItemStack wallet = MenuItems.button(p.wallet == null ? "&eWallet" : "&eWallet: &f" + p.wallet, walletHints(c));
            for (int col = 2; col < 9; col++) setFake(6, col, wallet);

            if (hasNpcButton()) setFake(7, 2, MenuItems.button("&eNPC", List.of(LEFT_CLICK + "&7Open the NPC menu.")));

            // the URealms cards: 3 x 2 slots each under the wallet strip (cols 3-5 and 6-8, rows 7-8). The model fills its
            // box from the top middle slot; the rest only carry the tooltip
            List<ItemStack> cards = p.cards();
            for (int n = 0; n < cards.size(); n++) {
                ItemStack card = cards.get(n), unseen = UrealmsCards.unseen(card);
                for (int row = 7; row <= 8; row++)
                    for (int col = 0; col < 3; col++) setFake(row, 3 + 3 * n + col, row == 7 && col == 1 ? card : unseen);
            }

            ItemStack play = MenuItems.button(playLabel(c), dead && !isAdmin()
                    ? List.of("&7Dead. Only Monica Rupert can bring them back.")
                    : List.of(LEFT_CLICK + (isAdmin() ? "&7Open this character's inventory." : "&7Load " + c.getNameUnformatted() + ".")));
            for (int col = 0; col < 3; col++) setFake(9, col, play);

            // race: only the race (title and pronouns are on the identity button)
            List<String> race = new ArrayList<>();
            if (!isAdmin()) {
                String refusal = CharacterOptionsMenu.refusal(this.player, c, true);
                race.add(refusal == null ? LEFT_CLICK + "&7Change race." : "&8" + refusal);
            }
            setFake(8, 0, MenuItems.button("&eRace: &f" + (p.race == null ? "..." : p.race), race));

            List<String> wanted = new ArrayList<>();
            int stars = p.wantedStars();
            if (stars > 0) wanted.add("&cWanted: " + "*".repeat(stars));
            ItemStack played = MenuItems.button("&ePlayed: &f" + (p.playtime == null ? "..." : Playtime.format(p.playtimeNow())), wanted);
            for (int col = 3; col < 9; col++) setFake(9, col, played);

            List<String> identity = new ArrayList<>();
            String title = CharacterOptionsMenu.titleDisplay(c.getTitle());
            identity.add("&7Title: &f" + (title.isEmpty() ? "none" : title));
            String pronouns = CharacterPanel.pronouns(c.getGender());
            identity.add("&7Pronouns: &f" + (pronouns.isEmpty() ? "none" : pronouns));
            if (!isAdmin()) {
                String refusal = CharacterOptionsMenu.refusal(this.player, c, false);
                identity.add(refusal == null ? LEFT_CLICK + "&7Set title and pronouns." : "&8" + refusal);
            }
            ItemStack id = MenuItems.button("&eTitle & Pronouns", identity);
            setFake(8, 1, id);
        }

        private String playLabel(Character c) {
            if (isAdmin()) return "&e&lInventory";
            if (DeadCharacters.isDead(c.getCharacterUUID()) && !DeadCharacters.isPlayableDead()) return "&4&lDEAD";
            if (DeadCharacters.isDead(c.getCharacterUUID()) && !(this.player != null && Character.isWearing(this.player, c.getKey()))) return "&4&lHaunt";
            if (this.player != null && Character.isWearing(this.player, c.getKey())) return "&7Playing";
            return "&a&lPlay";
        }

        /** row 6..8 the inventory's rows, 9 the hotbar. */
        private void setFake(int row, int col, ItemStack item) {
            this.fake[row == 9 ? 27 + col : (row - 6) * 9 + col] = item;
        }

        /** The title: the screen art (the panel in the race's look), the header, page text and every panel line. */
        private Component title() {
            Character c = selectedCharacter();
            CharacterPanel p = c == null ? null : panel(c);
            boolean dead = c != null && DeadCharacters.isDead(c.getCharacterUUID());
            int look = dead ? MenuRaces.DEAD : p == null ? 0 : MenuRaces.look(p.race);
            MenuText t = new MenuText().screen(look);
            int frame = selectedSlot();
            if (frame >= 0) t.frame(frame / 9, frame % 9);
            int picked = slotOf(pickedUp);
            if (picked >= 0 && picked != frame) t.frame(picked / 9, picked % 9);
            t.text(8, 6, isAdmin() ? "Characters (admin)" : "Characters", COLOR_GOLD);
            int pages = pages();
            if (pickedUp != null) {
                t.center(88, 112, MenuText.fit("Moving " + strip(characterName(pickedUp)), 86), MenuRaces.ink(look));
            } else if (pages > 1) t.center(88, 112, "Page " + currentPage + "/" + pages, MenuRaces.ink(look));
            if (c == null) {
                if (updated || !allCharacters.isEmpty()) return t.build();
                return t.center(88, 112, "Loading...", MenuRaces.ink(look)).build();
            }
            String pronouns = CharacterPanel.pronouns(c.getGender());
            int nameMax = 104 - (pronouns.isEmpty() ? 0 : MenuText.width(pronouns) + 4);
            t.text(64, 128, MenuText.fit(strip(c.getNameUnformatted()), nameMax), dead ? COLOR_RED : COLOR_GOLD);
            if (!pronouns.isEmpty()) t.right(168, 128, pronouns, COLOR_PALE);

            int ink = MenuRaces.ink(look), label = MenuRaces.label(look);
            walletLine(t, p.wallet, ink, label);
            if (hasNpcButton()) t.npc(look);

            String play = isAdmin() ? "INVENTORY" : dead ? "DEAD"
                    : this.player != null && Character.isWearing(this.player, c.getKey()) ? "PLAYING" : "PLAY";
            t.center(34, 201, play, play.equals("PLAYING") ? COLOR_PALE : play.equals("DEAD") ? COLOR_RED : 0xFFFFFF);

            // hotbar: play time after the clock (race and identity are the wells under the portrait)
            String played = p.playtime == null ? "..." : Playtime.format(p.playtimeNow());
            t.text(80, 201, MenuText.fit(played, 86), ink);
            return t.build();
        }

        /** The chest slot of the shown character on this page, or -1. */
        private int selectedSlot() {
            return slotOf(selected);
        }

        /** The chest slot of a character on this page, or -1. */
        private int slotOf(String id) {
            if (id == null) return -1;
            int start = (currentPage - 1) * CHARS_PER_PAGE;
            for (int i = start; i < Math.min(start + CHARS_PER_PAGE, allCharacters.size()); i++)
                if (allCharacters.get(i).getCharacterUUID().equals(id)) return FIRST_CHARACTER_SLOT + i - start;
            return -1;
        }

        private boolean addItem(Inventory inventory, Character character, int index) {
            if (DeadCharacters.isDead(character.getCharacterUUID())) {
                List<String> lore = new ArrayList<>();
                lore.add(DeadCharacters.isPlayableDead() ? "&cDead. Play them to wait by their body for a cleric." : "&cDead. Only Monica Rupert can bring them back.");
                lore.addAll(characterHints(character));
                ItemStack dead = MenuItems.icon("dead", "&4" + character.getNameUnformatted() + " &c(DEAD)", lore);
                dead.editMeta(m -> m.getPersistentDataContainer().set(characterKey, PersistentDataType.STRING, character.getCharacterUUID()));
                inventory.setItem(index, dead);
                return true;
            }
            if (this.getClass().equals(CharacterMenuHolder.class) && this.player != null && !Character.canPlayerLoadCharacter(player, character.getCharacterUUID())) {
                ItemStack skeletonHead = new ItemStack(Material.SKELETON_SKULL);
                ItemMeta meta = skeletonHead.getItemMeta();

                meta.displayName(TextUtility.INSTANCE.convertToComponent("&4" + character.getNameUnformatted()));
                List<Component> lore = new ArrayList<>();
                lore.add(TextUtility.INSTANCE.convertToComponent("&eYou cannot access this character right now."));

                meta.lore(lore);
                skeletonHead.setItemMeta(meta);

                inventory.setItem(index, skeletonHead);
                return false;
            }

            // the selected one's gold frame is drawn in the title (MenuText.frame); the head keeps the vanilla model
            ItemStack characterHead = head(character, null);
            SkullMeta skullMeta = (SkullMeta) characterHead.getItemMeta();
            skullMeta.displayName(TextUtility.INSTANCE.convertToComponent("&e" + character.getName()));
            List<Component> lore = new ArrayList<>();
            for (String line : characterHints(character))
                lore.add(TextUtility.INSTANCE.convertToComponent(line).decoration(TextDecoration.ITALIC, false));
            skullMeta.lore(lore);
            skullMeta.getPersistentDataContainer().set(characterKey, PersistentDataType.STRING, character.getCharacterUUID());
            characterHead.setItemMeta(skullMeta);
            inventory.setItem(index, characterHead);

            if (cachedSkin(character) == null) {
                SkinApplyService.requestSkin(this.opener, character.getKey(), character.getSkin(), character.isSlim(),
                        SkinQueue.PRIO_ONLINE,
                        SkinApplyContext.forMenu(skullMeta, characterHead, inventory, index));
            }
            return true;
        }

        /** The character's skin from the cache or its own texture, or null while it still has to be fetched. */
        private ProfileProperty cachedSkin(Character character) {
            ProfileProperty profileProperty = SkinCache.get(this.opener.getUniqueId().toString(), character.getSkin());
            if (profileProperty == null && character.getTexture() != null && !character.getTexture().isEmpty() && character.getSignature() != null && !character.getSignature().isEmpty()) {
                profileProperty = new ProfileProperty("textures", character.getTexture(), character.getSignature());
                SkinCache.put(this.opener.getUniqueId().toString(), character.getSkin(), profileProperty);
            }
            return profileProperty;
        }

        /** A player head with the character's skin (the opener's until it's loaded), drawn by {@code model} if given. */
        private ItemStack head(Character character, String model) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            ProfileProperty skin = cachedSkin(character);
            if (skin == null) meta.setOwningPlayer(this.opener);
            else meta.setPlayerProfile(SkinUtil.handleCachedSkin(this.player == null ? this.opener : this.player, skin));
            head.setItemMeta(meta);
            if (model != null) MenuItems.model(head, model);
            return head;
        }

        /** A click anywhere on the screen (raw slot: 0..53 the chest, 54.. the panel). */
        protected void clicked(int raw, ClickType click) {
            if (raw >= MENU_SIZE) {
                int i = raw - MENU_SIZE;
                if (click != ClickType.LEFT || selected == null) return;
                if (i >= 27 && i <= 29) playSelected();
                else if (i == 18) openOptions(true);
                else if (i == 19) openOptions(false);
                else if (i >= 2 && i <= 8) openWallet();
                else if (i == 11) openNpcs();
                return;
            }
            if (raw == PREV_BUTTON_SLOT && currentPage > 1 && click == ClickType.LEFT) {
                currentPage--;
                displayCurrentPage();
                return;
            }
            if (raw == NEXT_BUTTON_SLOT && currentPage < pages() && click == ClickType.LEFT) {
                currentPage++;
                displayCurrentPage();
                return;
            }
            if (createSlots.contains(raw) && click == ClickType.LEFT) {
                createCharacter();
                return;
            }
            String id = slotCharacters.get(raw);
            if (click == ClickType.SWAP_OFFHAND && raw >= FIRST_CHARACTER_SLOT && raw <= LAST_CHARACTER_SLOT) {
                reorder(id, raw);
                return;
            }
            if (id == null) return;
            if (click == ClickType.LEFT) {
                if (id.equals(selected)) {
                    playSelected();
                } else {
                    selected = id;
                    displayCurrentPage();
                }
            }
        }

        /**
         * F on a character slot: picks a character up, or puts the picked one down there (on Jimmy: right after him;
         * on the create slots or past the list: last). F on the picked one again puts it back. Jimmy can't be picked.
         */
        private void reorder(String id, int raw) {
            if (pickedUp == null) {
                if (id == null) return;
                Character c = character(id);
                if (c == null || c.isJimmy()) return;
                pickedUp = id;
                displayCurrentPage();
                return;
            }
            String picked = pickedUp;
            pickedUp = null;
            if (!picked.equals(id) && character(picked) != null) {
                int target = (currentPage - 1) * CHARS_PER_PAGE + raw - FIRST_CHARACTER_SLOT;
                List<String> shown = new ArrayList<>();
                for (Character c : allCharacters) shown.add(c.getCharacterUUID());
                List<String> order = CharacterOrder.move(shown, playerUUID, picked, target);
                CharacterOrder.save(UUID.fromString(playerUUID), order);
                allCharacters = CharacterOrder.sorted(allCharacters, Character::getCharacterUUID, playerUUID, order);
            }
            displayCurrentPage();
        }

        /** Whether the wallet row opens a wallet: the player's own menu, on the character they wear, and a screen for it. */
        private boolean canOpenWallet(Character c) {
            return c != null && !isAdmin() && this.player != null && this.player == this.opener
                    && Character.isWearing(this.player, c.getKey())
                    && Bukkit.getServicesManager().isProvidedFor(WalletScreen.class);
        }

        private List<String> walletHints(Character c) {
            if (canOpenWallet(c)) return List.of(LEFT_CLICK + "&7Open the wallet.");
            if (isAdmin() || !Bukkit.getServicesManager().isProvidedFor(WalletScreen.class)) return List.of();
            return List.of("&8Play this character to open the wallet.");
        }

        /** The wallet of the character being played ({@link WalletScreen}); closing it comes back here. */
        private void openWallet() {
            if (!canOpenWallet(selectedCharacter())) return;
            Player p = this.player;
            Bukkit.getScheduler().runTask(SneakyCharacterManager.getInstance(), () -> {
                WalletScreen screen = Bukkit.getServicesManager().load(WalletScreen.class);
                if (screen == null || !p.isOnline() || p.getOpenInventory().getTopInventory().getHolder(false) != this) return;
                screen.open(p, () -> SneakyCharacterManager.getInstance().selectionMenu.openMenu(p));
            });
        }

        /** The NPC button is the player's own: not in someone else's menu or the admins' one. */
        private boolean hasNpcButton() {
            return !isAdmin() && this.player != null && this.player == this.opener && NpcButton.available(this.player);
        }

        private void openNpcs() {
            if (!hasNpcButton()) return;
            Player p = this.player;
            Bukkit.getScheduler().runTask(SneakyCharacterManager.getInstance(), () -> {
                if (!p.isOnline() || p.getOpenInventory().getTopInventory().getHolder(false) != this) return;
                p.closeInventory();
                NpcButton.open(p);
            });
        }

        private Character character(String id) {
            for (Character c : allCharacters) if (c.getCharacterUUID().equals(id)) return c;
            return null;
        }

        /** The race picker (race) or the title and pronouns menu, for the shown character if it may change. */
        private void openOptions(boolean race) {
            if (isAdmin() || this.player == null || this.player != this.opener) return;
            Character c = selectedCharacter();
            if (c == null) return;
            String refusal = CharacterOptionsMenu.refusal(this.player, c, race);
            if (refusal != null) {
                this.player.sendMessage(TextUtility.INSTANCE.convertToComponent("&c" + refusal));
                return;
            }
            String current = race ? panel(c).race : null;
            Player p = this.player;
            CharacterKey key = c.getKey();
            Bukkit.getScheduler().runTask(SneakyCharacterManager.getInstance(), () -> {
                if (!p.isOnline()) return;
                CharacterOptionsMenu menu = SneakyCharacterManager.getInstance().characterOptionsMenu;
                if (race) menu.openRaces(p, key, current);
                else menu.openIdentity(p, key);
            });
        }

        private void createCharacter() {
            ProxyMessagingUtil.sendByteArray(this.opener, "createNewCharacter", playerUUID);
            this.player.sendMessage(TextUtility.INSTANCE.convertToComponent("&aCreating a new character... Please Wait..."));
            this.player.sendMessage(TextUtility.INSTANCE.convertToComponent("&aOnce the character is created, use the /nick and /skin command to customize it!"));
            this.player.closeInventory();
        }

        /** The Play button, or clicking the shown character again: load it. */
        protected void playSelected() {
            String characterUUID = selected;
            if (characterUUID == null || this.player == null) return;
            if (Character.isWearing(this.player, CharacterKey.of(playerUUID, characterUUID))) {
                this.player.sendMessage(TextUtility.INSTANCE.convertToComponent("&aYou are already playing that character."));
                return;
            }
            if (DeadCharacters.isDead(characterUUID) && !DeadCharacters.isPlayableDead()) {
                this.player.sendMessage(TextUtility.INSTANCE.convertToComponent("&4That character is dead. Only Monica Rupert can bring them back."));
                return;
            }
            if (!Character.canPlayerLoadCharacter(player, characterUUID)) return;

            this.player.sendMessage(TextUtility.INSTANCE.convertToComponent("&aLoading your character... Please Wait..."));
            this.player.closeInventory();
            ProxyMessagingUtil.sendByteArray(this.opener, "selectCharacter", playerUUID, characterUUID);
        }

        protected String characterAt(int raw) {
            return slotCharacters.get(raw);
        }

        protected String characterName(String characterUUID) {
            for (Character each : allCharacters) if (each.getCharacterUUID().equals(characterUUID)) return each.getNameUnformatted();
            return characterUUID;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }

        public void cleanup() {
            // Do not cancel skins on menu close. They are valuable as pre-cached data
            // and might be shared with background preloaders.
        }
    }

    /** The wallet row's text line (container y; the pack's money font for it is make_art.py's WALLET_LINE). */
    static final int WALLET_Y = 143;

    /**
     * The wallet row: the label on the left and, once there is one, the amount right-aligned as the economy wrote it
     * ({@link CharacterPanel#wallet}), cut only if it can't fit. Without an amount, no number.
     */
    static void walletLine(MenuText t, String wallet, int ink, int label) {
        String name = "Wallet";
        t.text(64, WALLET_Y, name, label);
        if (wallet == null) return;
        t.right(167, WALLET_Y, MenuText.fit(wallet, 167 - 64 - MenuText.width(name) - 4), ink);
    }

    /** Colour codes and similar markup out of a name or title, for the line fonts (plain ASCII). */
    static String strip(String s) {
        if (s == null) return "";
        return s.replaceAll("(?i)[&§][0-9a-fk-orx]", "").replaceAll("<[^>]*>", "").trim();
    }

    public class AdminInventoryHolder implements InventoryHolder {

        private Player opener;
        private OfflinePlayer target;
        private String characterUUID;
        private ItemStack[] contents;
        /** The stored inventory this editor was opened with; saving is refused if the file has changed since. */
        private final String storedInventory;

        private Inventory inventory;

        public AdminInventoryHolder(Player opener, OfflinePlayer target, String characterUUID, ItemStack[] contents, String storedInventory){
            this.opener = opener;
            this.target = target;
            this.characterUUID = characterUUID;
            this.contents = contents;
            this.storedInventory = storedInventory;

            createInventory();
        }

        private void createInventory(){
            this.inventory = Bukkit.createInventory(this, 45, TextUtility.INSTANCE.convertToComponent("&eEditing Inventory"));
            this.inventory.setContents(contents);
        }

        public void onClose(){
            CharacterKey key = new CharacterKey(this.target.getUniqueId(), this.characterUUID);

            ItemStack[] dummyItems = new ItemStack[41];
            for(int i = 0; i < dummyItems.length; i++){
                dummyItems[i] = this.inventory.getContents()[i];
            }

            String encoded = InventoryUtility.inventoryToPaperYaml(dummyItems);

            // Read and write through GameplayFile: it sees saves still queued, and a load right after the write sees
            // the edit before it reaches the disk. With nothing queued the file is read off the main thread, so the
            // checks and the write run on the main thread once its content is here.
            GameplayFile.latest(GameplayFile.of(key)).whenComplete((current, failure) -> {
                String refusal = failure != null ? "The character's file could not be read."
                        : saveEditedInventory(key, current, this.storedInventory, encoded);
                this.opener.sendMessage(TextUtility.INSTANCE.convertToComponent(refusal == null
                        ? "&eSaved character inventory!" : "&4Inventory not saved! &e" + refusal));
            });
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }
    
    public class CharadminMenuHolder extends CharacterMenuHolder {

        public CharadminMenuHolder(OfflinePlayer player, Player opener) {
            super(player, opener);
        }

        @Override
        protected List<String> characterHints(Character character) {
            return List.of(LEFT_CLICK + "&7Show details.", KEY_F + "&7Open inventory.");
        }

        @Override
        protected boolean isAdmin() {
            return true;
        }

        /** Admins preview with a click; the panel's button and F open the inventory editor. Nothing loads or deletes. */
        @Override
        protected void clicked(int raw, ClickType click) {
            if (raw >= MENU_SIZE) {
                int i = raw - MENU_SIZE;
                if (i >= 27 && i <= 29 && click == ClickType.LEFT && selected != null) openEditor(selected);
                return;
            }
            if (click == ClickType.SWAP_OFFHAND) {
                String id = characterAt(raw);
                if (id != null) openEditor(id);
                return;
            }
            String id = characterAt(raw);
            if (id != null && id.equals(selected) && click == ClickType.LEFT) return;
            super.clicked(raw, click);
        }

        @Override
        protected void playSelected() {
            if (selected != null) openEditor(selected);
        }

        private void openEditor(String characterUUID) {
            if (!SneakyCharacterManager.getInstance().getConfig().getBoolean("manageInventories", true)) {
                this.opener.sendMessage(TextUtility.INSTANCE.convertToComponent("&cmanageInventories is currently set to false in the config. Use direct inventory editing instead."));
                return;
            }

            CharacterKey key = CharacterKey.of(playerUUID, characterUUID);
            String refusal = inventoryEditRefusal(key);
            if (refusal != null) {
                this.opener.sendMessage(TextUtility.INSTANCE.convertToComponent("&a" + refusal));
                return;
            }

            this.opener.sendMessage(TextUtility.INSTANCE.convertToComponent("&aEditing inventory for character &b'" + characterName(characterUUID) + "'&a."));

            Bukkit.getScheduler().runTaskLater(SneakyCharacterManager.getInstance(), () -> {
                File characterFile = GameplayFile.of(key);
                YamlConfiguration config = GameplayFile.read(characterFile);

                ItemStack[] inventoryContents;
                try {
                    inventoryContents = InventoryUtility.getSavedInventory(config.getString("inventory"));
                } catch (IOException | RuntimeException e) {
                    SneakyCharacterManager.getInstance().getLogger().warning(
                            "Failed to load inventory for character " + characterUUID + ": " + e.getMessage());
                    // An empty editor would save that emptiness over the stored items when it closes.
                    this.opener.sendMessage(TextUtility.INSTANCE.convertToComponent("&cThe character's file could not be read."));
                    return;
                }

                AdminInventoryHolder holder = new AdminInventoryHolder(this.opener, (this.player == null ? this.offlinePlayer : this.player), characterUUID, inventoryContents, config.getString("inventory"));
                this.opener.openInventory(holder.getInventory());

            }, 2);
        }

    }

    /**
     * The gameplay file with the admin's edited inventory, or null if the stored inventory changed since the editor
     * opened (the character was played meanwhile), so the edit would overwrite newer state.
     */
    static String editedInventory(String currentFile, String inventoryWhenOpened, String editedInventory)
            throws org.bukkit.configuration.InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(currentFile);
        if (!java.util.Objects.equals(config.getString("inventory"), inventoryWhenOpened)) return null;
        config.set("inventory", editedInventory);
        return config.saveToString();
    }

    private static final String EDIT_WHILE_WORN = "Someone is currently on this character. Use direct inventory editing instead.";
    private static final String EDIT_NEVER_LOADED = "This character has never been loaded on this server, so it has no inventory yet.";

    /**
     * Why an admin can't edit this character's stored inventory right now, or null if they can. A character someone
     * wears is live, not stored; a character that has never been loaded (no file, written or queued) would skip its
     * fresh defaults (spawn location, empty inventory) on first load if the editor created one.
     */
    static String inventoryEditRefusal(CharacterKey key) {
        if (Character.wearerOf(key) != null) return EDIT_WHILE_WORN;
        if (!GameplayFile.exists(GameplayFile.of(key))) return EDIT_NEVER_LOADED;
        return null;
    }

    /**
     * Queues the admin's edited inventory for {@code key}'s gameplay file, whose newest content is {@code currentFile}
     * (from {@link GameplayFile#latest}, empty if it has no file). Returns why it was not saved, or null if it was.
     * Main thread. The same refusals as {@link #inventoryEditRefusal}, without touching the disk.
     */
    static String saveEditedInventory(CharacterKey key, String currentFile, String inventoryWhenOpened,
                                      String editedInventory) {
        if (Character.wearerOf(key) != null) return EDIT_WHILE_WORN;
        if (currentFile.isEmpty()) return EDIT_NEVER_LOADED;
        String updated;
        try {
            updated = editedInventory(currentFile, inventoryWhenOpened, editedInventory);
        } catch (org.bukkit.configuration.InvalidConfigurationException e) {
            updated = null;
        }
        if (updated == null) return "The character was played while you were editing.";
        GameplayFile.write(GameplayFile.of(key), updated);
        return null;
    }

    public CharacterSelectionMenu() {
        activeMenus = new HashMap<>();
        characterKey = NamespacedKey.fromString("character", SneakyCharacterManager.getInstance());
    }

    public boolean menuExists(String uuid) {
        return activeMenus.containsKey(uuid);
    }

    public void openMenu(Player player) {
        if (!menuExists(player.getUniqueId().toString())) {
            CharacterMenuHolder holder = new CharacterMenuHolder(player, player);
            activeMenus.put(player.getUniqueId().toString(), holder);
            holder.open();
        }else{ //This should ever happen but just incase!
            CharacterMenuHolder holder = activeMenus.get(player.getUniqueId().toString());
            holder.open();
        }
    }

    public void openAdminMenu(OfflinePlayer player, Player opener) {
        if (!menuExists(opener.getUniqueId().toString())) {
            CharadminMenuHolder holder = new CharadminMenuHolder(player, opener);
            activeMenus.put(opener.getUniqueId().toString(), holder);
            holder.open();
        }else{ //This should ever happen but just incase!
            CharacterMenuHolder holder = activeMenus.get(opener.getUniqueId().toString());
            holder.open();
        }
    }

    public void updateInventory(String playerUUID, String ownerUUID, List<Character> characters) {
        if (!menuExists(playerUUID)) {
            SneakyCharacterManager.getInstance().getLogger().warning("Attempted to update invalid inventory!");
            return;
        }
        CharacterMenuHolder holder = activeMenus.get(playerUUID);
        if (holder == null) return; //Also should be possible
        // A late list for a menu the requester has since closed must not fill another owner's menu.
        if (!holder.playerUUID.equals(ownerUUID)) return;
        holder.receivedCharacterList(characters);
    }


    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof CharacterMenuHolder holder)) return;
        // Display-only, the player's own (masked) inventory included: nothing moves anywhere.
        event.setCancelled(true);
        if (event.getClickedInventory() == null) return;
        holder.clicked(event.getRawSlot(), event.getClick());
        // The client already moved what it was shown (a fake in the player's own slots) to its cursor. The server only
        // resends slots whose real item differs from that guess, so a fake over an empty real slot would stay gone:
        // resend the whole screen next tick (MenuMask puts the fakes back in).
        Player clicker = (Player) event.getWhoClicked();
        Bukkit.getScheduler().runTask(SneakyCharacterManager.getInstance(), () -> {
            if (clicker.isOnline() && clicker.getOpenInventory().getTopInventory().getHolder(false) instanceof CharacterMenuHolder)
                clicker.updateInventory();
        });
    }

    @EventHandler
    public void onInventoryInteract(InventoryInteractEvent event) {
        Inventory inventory = event.getView().getTopInventory();
        if (!(inventory.getHolder(false) instanceof CharacterMenuHolder)) return;
        event.setCancelled(true); //Shouldnt be able to interact with anything if they are in Character Selection
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof CharacterMenuHolder) event.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        Inventory inventory = event.getInventory();
        Player player = (Player) event.getPlayer();
        if (!(inventory.getHolder(false) instanceof CharacterMenuHolder closing)){
            if(inventory.getHolder(false) instanceof AdminInventoryHolder adminInventoryHolder){
                adminInventoryHolder.onClose();
            }
            return;
        }
        if (closing.reopening) return; // the same menu, reopened with a new title
        if (mask.closed(player)) {
            Bukkit.getScheduler().runTask(SneakyCharacterManager.getInstance(), () -> {
                if (player.isOnline()) player.updateInventory();
            });
        }
        CharacterMenuHolder menuHolder = activeMenus.get(player.getUniqueId().toString());
        if (menuHolder != null) {
            menuHolder.cleanup();
        }
        activeMenus.remove(player.getUniqueId().toString()); //Remove holder to save memory
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        mask.forget(event.getPlayer().getUniqueId());
    }

}
