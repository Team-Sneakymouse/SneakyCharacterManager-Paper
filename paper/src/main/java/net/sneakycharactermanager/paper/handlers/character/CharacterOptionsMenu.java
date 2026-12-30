package net.sneakycharactermanager.paper.handlers.character;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import com.sneakyutils.util.DisplayOnlyInventoryHolder;
import com.sneakyutils.util.TextUtility;

import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.api.character.CharacterKey;
import net.sneakycharactermanager.paper.commands.CommandCharGender;
import net.sneakycharactermanager.paper.handlers.character.menu.MenuItems;
import net.sneakycharactermanager.paper.handlers.character.menu.MenuText;
import net.sneakycharactermanager.paper.handlers.titles.TitleSelectionMenu;

/**
 * The /char menu's two sub-menus: the race picker (the race button) and title and pronouns (the button that replaced
 * total level). Both change the character the player is playing, so they open only for that one (see {@link #refusal}).
 * Races change through SneakyRacials ({@code racials race <player> <race>}, which sets the worn character's race);
 * for a mermaid with {@code choose}, which opens the dye menu of their tail first;
 * titles open SCM's {@link TitleSelectionMenu}, pronouns go through {@link CommandCharGender#apply}.
 * Both are card screens in the wallet's window, drawn in the title; the player's own items show in its lower half.
 */
public final class CharacterOptionsMenu implements Listener {

    /** The races players may pick here, and nothing else. */
    public static final List<String> RACES = List.of("elf", "dwarf", "fae", "kobold", "turtle", "mermaid");
    /** Dyes their tail before they become one. */
    private static final String MERMAID = "mermaid";
    private static final int SIZE = 54;
    private static final int BACK_SLOT = 45;
    private static final int PREV_SLOT = 51;
    private static final int NEXT_SLOT = 53;
    private static final int CARD_COLUMNS = 3;
    private static final int CARDS_PER_PAGE = 6;
    /** The wallet's text colours, and its green for the current choice. */
    private static final int GOLD = 0xF6C85A, CREAM = 0xF5ECD7, MUTED = 0xA9BFA0, GREEN = 0x8CD678;
    private static final String L = CharacterSelectionMenu.LEFT_CLICK;

    /**
     * Why {@code player} can't change {@code what} (its race, its title...) of {@code character} from /char, or null if
     * they can: it must be their own character, the one they're playing now, and for the race not Jimmy.
     */
    static String refusal(Player player, Character character, boolean race) {
        String what = race ? "its race" : "its title or pronouns";
        if (DeadCharacters.isDead(character.getCharacterUUID())) return "This character is dead.";
        if (player == null) return "Only the owner can change " + what + ".";
        if (!character.getKey().owner().equals(player.getUniqueId())) return "Only the owner can change " + what + ".";
        if (!Character.isWearing(player, character.getKey())) return "Play this character to change " + what + ".";
        if (race && character.isJimmy()) return "Jimmy is always Jimmy: his race stays.";
        return null;
    }

    /** A title key's display text, or "" for none. */
    static String titleDisplay(String key) {
        if (key == null || key.isEmpty()) return "";
        String display = SneakyCharacterManager.getInstance().titleRegistry.getDisplay(key);
        return CharacterSelectionMenu.strip(display == null ? key : display);
    }

    public void openRaces(Player player, CharacterKey key, String current) {
        List<Card> cards = new ArrayList<>();
        for (String race : RACES) {
            String name = race.substring(0, 1).toUpperCase(Locale.ROOT) + race.substring(1);
            boolean is = race.equalsIgnoreCase(current);
            cards.add(new Card("race_" + race, name, is,
                    List.of(is ? "&aYour race now." : L + "&7Become " + (startsWithVowel(name) ? "an " : "a ") + name + "."),
                    p -> pickRace(p, key, race, name)));
        }
        String shown = current == null ? "..." : current.equals("-") ? "none" : current;
        open(player, new Screen("Choose a race", nameOf(player, key), "Your race", shown, cards), pageOfCurrent(cards));
    }

    public void openIdentity(Player player, CharacterKey key) {
        Character c = Character.get(player);
        if (c == null || !c.getKey().equals(key)) return;
        String title = titleDisplay(c.getTitle());
        String shown = title.isEmpty() ? "none" : title;
        List<Card> cards = new ArrayList<>();
        cards.add(new Card("identity", "Title", false, List.of("&7Now: &f" + shown, L + "&7Choose a title."),
                p -> SneakyCharacterManager.getInstance().titleSelectionMenu.open(p)));
        Gender[] genders = {Gender.MASCULINE, Gender.FEMININE, Gender.NONBINARY, null};
        String[] icons = {"gender_masculine", "gender_feminine", "gender_nonbinary", "gender_clear"};
        for (int i = 0; i < genders.length; i++) {
            Gender g = genders[i];
            boolean is = c.getGender() == g;
            String label = g == null ? "No pronouns" : CharacterPanel.pronouns(g);
            cards.add(new Card(icons[i], label, is,
                    List.of(is ? "&aShown now." : L + "&7Use " + label.toLowerCase(Locale.ROOT) + "."), p -> pickGender(p, key, g)));
        }
        open(player, new Screen("Title & Pronouns", nameOf(player, key), "Title", shown, cards), pageOfCurrent(cards));
    }

    /** One choice: its icon ({@code lom:charmenu_icon}), name, whether it's the current one, its hover lines, its click. */
    record Card(String icon, String name, boolean current, List<String> hint, Consumer<Player> action) {}

    /** A card screen: any number of cards, six to a page. The box under the header says what's chosen now. */
    record Screen(String header, String character, String label, String value, List<Card> cards) {}

    static int pages(int cards) {
        return Math.max(1, (cards + CARDS_PER_PAGE - 1) / CARDS_PER_PAGE);
    }

    /** The page (from 0) with the current choice, or the first. */
    static int pageOfCurrent(List<Card> cards) {
        for (int i = 0; i < cards.size(); i++) if (cards.get(i).current()) return i / CARDS_PER_PAGE;
        return 0;
    }

    /** The top left chest slot of the page's nth card: cards are 3 x 2 slots, in rows 1-2 and 3-4. */
    static int cardSlot(int n) {
        return 9 + 18 * (n / CARD_COLUMNS) + 3 * (n % CARD_COLUMNS);
    }

    private static List<Card> onPage(Screen screen, int page) {
        int from = page * CARDS_PER_PAGE;
        return screen.cards().subList(from, Math.min(from + CARDS_PER_PAGE, screen.cards().size()));
    }

    /** The screen's art and text: the wallet's window (tools/char_menu/picker_art.py) with a card per choice. */
    static Component title(Screen screen, int page) {
        MenuText t = new MenuText().picker();
        List<Card> cards = onPage(screen, page);
        for (int n = 0; n < cards.size(); n++) t.card(n / CARD_COLUMNS, n % CARD_COLUMNS, cards.get(n).current());
        int pages = pages(screen.cards().size());
        if (page > 0) t.arrow(false, PREV_SLOT % 9);
        if (page < pages - 1) t.arrow(true, NEXT_SLOT % 9);

        t.header(9, screen.header(), GOLD);
        t.right(167, 6, MenuText.fit(screen.character(), 70), MUTED);
        t.text(12, 22, screen.label(), GOLD);
        t.right(164, 22, MenuText.fit(screen.value(), 144 - MenuText.width(screen.label())), CREAM);
        for (int n = 0; n < cards.size(); n++) {
            Card card = cards.get(n);
            t.center(34 + 54 * (n % CARD_COLUMNS), 55 + 36 * (n / CARD_COLUMNS), MenuText.fit(card.name(), 48),
                    card.current() ? GREEN : GOLD);
        }
        t.text(29, 112, "Back", MUTED);
        if (pages > 1) t.center(142, 112, (page + 1) + "/" + pages, MUTED);
        return t.build();
    }

    private void open(Player player, Screen screen, int page) {
        Holder h = new Holder(title(screen, page));
        List<Card> cards = onPage(screen, page);
        for (int n = 0; n < cards.size(); n++) {
            Card card = cards.get(n);
            String name = (card.current() ? "&a" : "&e") + card.name();
            ItemStack around = MenuItems.button(name, card.hint());
            for (int i = 0; i < 6; i++)
                h.set(cardSlot(n) + 9 * (i / 3) + i % 3,
                        i == 1 ? MenuItems.icon(card.icon(), name, card.hint()) : around, card.action());
        }
        ItemStack back = MenuItems.button("&aBack", List.of(L + "&7Back to your characters."));
        for (int slot = BACK_SLOT; slot < BACK_SLOT + 3; slot++) h.set(slot, back, this::back);
        if (page > 0) h.set(PREV_SLOT, MenuItems.button("&ePrevious page", List.of()), p -> open(p, screen, page - 1));
        if (page < pages(screen.cards().size()) - 1)
            h.set(NEXT_SLOT, MenuItems.button("&eNext page", List.of()), p -> open(p, screen, page + 1));
        player.openInventory(h.inventory);
    }

    /** The played character's name for the header, or "" if it's no longer key's. */
    private static String nameOf(Player player, CharacterKey key) {
        Character c = Character.get(player);
        return c == null || !c.getKey().equals(key) ? "" : CharacterSelectionMenu.strip(c.getNameUnformatted());
    }

    private void pickRace(Player player, CharacterKey key, String race, String name) {
        Character c = Character.get(player);
        String refusal = c == null || !c.getKey().equals(key) ? "Your character changed. Open /char again."
                : refusal(player, c, true);
        if (refusal != null) {
            player.sendMessage(text("&c" + refusal));
            player.closeInventory();
            return;
        }
        if (!Bukkit.getPluginManager().isPluginEnabled("SneakyRacials")) {
            player.sendMessage(text("&cRaces can't be changed right now."));
            player.closeInventory();
            return;
        }
        if (race.equals(MERMAID)) {
            // SneakyRacials opens the tail's dye menu, and tells them when they've confirmed it
            player.closeInventory();
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "racials race " + player.getName() + " " + race + " choose");
            return;
        }
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "racials race " + player.getName() + " " + race);
        player.sendMessage(text("&aYou are now " + (startsWithVowel(name) ? "an " : "a ") + name + "."));
        player.closeInventory();
    }

    private void pickGender(Player player, CharacterKey key, Gender gender) {
        Character c = Character.get(player);
        if (c == null || !c.getKey().equals(key)) {
            player.sendMessage(text("&cYour character changed. Open /char again."));
            player.closeInventory();
            return;
        }
        CommandCharGender.apply(player, c, gender);
        openIdentity(player, key);
    }

    private void back(Player player) {
        player.closeInventory();
        SneakyCharacterManager.getInstance().selectionMenu.openMenu(player);
    }

    private static boolean startsWithVowel(String s) {
        return !s.isEmpty() && "AEIOU".indexOf(java.lang.Character.toUpperCase(s.charAt(0))) >= 0;
    }

    private static Component text(String s) {
        return TextUtility.INSTANCE.convertToComponent(s);
    }

    /** One open sub-menu: its buttons and what each does. */
    static final class Holder implements DisplayOnlyInventoryHolder {
        final Inventory inventory;
        final Map<Integer, Consumer<Player>> actions = new HashMap<>();

        Holder(Component title) {
            this.inventory = Bukkit.createInventory(this, SIZE, title);
        }

        void set(int slot, ItemStack item, Consumer<Player> action) {
            inventory.setItem(slot, item);
            actions.put(slot, action);
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Holder holder)) return;
        event.setCancelled(true);
        if (event.getClick() != ClickType.LEFT || event.getRawSlot() >= SIZE) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Consumer<Player> action = holder.actions.get(event.getRawSlot());
        if (action == null) return;
        // opening another inventory from inside a click event is unsafe: next tick
        Bukkit.getScheduler().runTask(SneakyCharacterManager.getInstance(), () -> {
            if (player.isOnline() && player.getOpenInventory().getTopInventory().getHolder(false) == holder)
                action.accept(player);
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Holder) event.setCancelled(true);
    }
}
