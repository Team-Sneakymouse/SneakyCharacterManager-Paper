package net.sneakycharactermanager.paper.handlers.character;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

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
import net.sneakycharactermanager.paper.handlers.titles.TitleSelectionMenu;

/**
 * The /char menu's two sub-menus: the race picker (the race button) and title and pronouns (the button that replaced
 * total level). Both change the character the player is playing, so they open only for that one (see {@link #refusal}).
 * Races change through SneakyRacials ({@code racials race <player> <race>}, which sets the worn character's race);
 * titles open SCM's {@link TitleSelectionMenu}, pronouns go through {@link CommandCharGender#apply}.
 */
public final class CharacterOptionsMenu implements Listener {

    /** The races players may pick here, and nothing else. */
    public static final List<String> RACES = List.of("elf", "dwarf", "fae", "kobold", "turtle", "mermaid");
    private static final int SIZE = 27;
    private static final int BACK_SLOT = 18;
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
        Holder h = new Holder(key, "&8Choose a race");
        int slot = 11;
        for (String race : RACES) {
            String name = race.substring(0, 1).toUpperCase(Locale.ROOT) + race.substring(1);
            boolean is = race.equalsIgnoreCase(current);
            h.set(slot++, MenuItems.icon("race_" + race, (is ? "&a" : "&e") + name,
                    List.of(is ? "&aYour race now." : L + "&7Become " + (startsWithVowel(name) ? "an " : "a ") + name + ".")),
                    p -> pickRace(p, key, race, name));
        }
        h.set(BACK_SLOT, MenuItems.icon("prev", "&aBack", List.of(L + "&7Back to your characters.")), this::back);
        player.openInventory(h.inventory);
    }

    public void openIdentity(Player player, CharacterKey key) {
        Character c = Character.get(player);
        if (c == null || !c.getKey().equals(key)) return;
        Holder h = new Holder(key, "&8Title & Pronouns");
        String title = titleDisplay(c.getTitle());
        h.set(10, MenuItems.icon("identity", "&eTitle: &f" + (title.isEmpty() ? "none" : title),
                List.of(L + "&7Choose a title.")), p -> SneakyCharacterManager.getInstance().titleSelectionMenu.open(p));
        Gender[] genders = {Gender.MASCULINE, Gender.FEMININE, Gender.NONBINARY, null};
        String[] icons = {"gender_masculine", "gender_feminine", "gender_nonbinary", "gender_clear"};
        for (int i = 0; i < genders.length; i++) {
            Gender g = genders[i];
            boolean is = c.getGender() == g;
            String label = g == null ? "No pronouns" : CharacterPanel.pronouns(g);
            h.set(12 + i, MenuItems.icon(icons[i], (is ? "&a" : "&e") + label,
                    List.of(is ? "&aShown now." : L + "&7Use " + label.toLowerCase(Locale.ROOT) + ".")),
                    p -> pickGender(p, key, g));
        }
        h.set(BACK_SLOT, MenuItems.icon("prev", "&aBack", List.of(L + "&7Back to your characters.")), this::back);
        player.openInventory(h.inventory);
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

    private static net.kyori.adventure.text.Component text(String s) {
        return TextUtility.INSTANCE.convertToComponent(s);
    }

    /** One open sub-menu: its buttons and what each does. */
    static final class Holder implements DisplayOnlyInventoryHolder {
        final CharacterKey key;
        final Inventory inventory;
        final Map<Integer, Consumer<Player>> actions = new HashMap<>();

        Holder(CharacterKey key, String title) {
            this.key = key;
            this.inventory = Bukkit.createInventory(this, SIZE, text(title));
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
