package net.sneakycharactermanager.paper.handlers.character.menu;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.logging.Level;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import net.sneakycharactermanager.paper.SneakyCharacterManager;

/**
 * The two URealms cards under the /char wallet. A dragon has two attribute or cornerstone cards of their own, every
 * other race two card backs. The cards come from SneakySocialGames ({@code urealmsApi()}, by reflection: it is
 * optional); their 3 x 2 slot looks {@code lom:horizontal_card_panel} and {@code _back} are in its pack module
 * (tools/urealms-cards/build_panel_card.py there).
 */
public final class UrealmsCards {

    /** How many cards the panel shows. */
    public static final int COUNT = 2;

    private UrealmsCards() {}

    /** The cards of a character of {@code race}, always {@link #COUNT}; backs when SneakySocialGames can't answer. */
    public static List<ItemStack> of(String race, String characterId) {
        List<ItemStack> cards = new ArrayList<>();
        if (hasCards(race)) {
            try {
                cards.addAll(drawn(characterId));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                SneakyCharacterManager.getInstance().getLogger().log(Level.WARNING, "No URealms cards for /char", e);
            }
        }
        while (cards.size() < COUNT) cards.add(back());
        return cards;
    }

    static boolean hasCards(String race) {
        return "dragon".equalsIgnoreCase(race);
    }

    private static List<ItemStack> drawn(String characterId) throws ReflectiveOperationException {
        Plugin games = Bukkit.getPluginManager().getPlugin("SneakySocialGames");
        if (games == null || !games.isEnabled()) return List.of();
        Object api = games.getClass().getMethod("urealmsApi").invoke(games);
        List<String> ids = new ArrayList<>();
        for (String title : List.of("Attribute", "Cornerstone"))
            for (Object id : (List<?>) api.getClass().getMethod("cardIds", String.class, String.class).invoke(api, "attribute", title))
                ids.add((String) id);
        List<ItemStack> cards = new ArrayList<>();
        for (String id : draw(ids, characterId)) {
            ItemStack card = (ItemStack) api.getClass().getMethod("cardItem", String.class, boolean.class).invoke(api, id, false);
            if (card != null) cards.add(MenuItems.model(card, "horizontal_card_panel"));
        }
        return cards;
    }

    /**
     * {@link #COUNT} different ids, random per character but always the same for one: those whose hash with the
     * character is lowest, so a card added to the game changes hardly anyone's.
     */
    static List<String> draw(List<String> ids, String characterId) {
        return ids.stream().distinct().sorted(Comparator.comparing((String id) -> hash(characterId + "/" + id))).limit(COUNT).toList();
    }

    private static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ItemStack back() {
        return withoutTooltip(MenuItems.model(new ItemStack(Material.PAPER), "horizontal_card_panel_back"));
    }

    private static ItemStack withoutTooltip(ItemStack it) {
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        return it;
    }

    /** The same card with nothing drawn, for the other slots of its box: its tooltip shows there too. */
    public static ItemStack unseen(ItemStack card) {
        return MenuItems.model(card.clone(), "invisible");
    }
}
