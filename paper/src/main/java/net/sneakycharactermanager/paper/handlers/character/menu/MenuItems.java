package net.sneakycharactermanager.paper.handlers.character.menu;

import java.util.List;

import com.sneakyutils.util.TextUtility;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * The /char menu's items (SneakyCalendar's Items pattern): screen art pictures, invisible buttons over the art, icons.
 * Looks are {@code lom:} item models from craftengine-resources ({@code charmenu_*}, made by tools/char_menu).
 */
public final class MenuItems {

    private MenuItems() {}

    private static Component text(String s) {
        return TextUtility.INSTANCE.convertToComponent(s).decoration(TextDecoration.ITALIC, false);
    }

    /** Sets the stack's look to {@code lom:<model>}. */
    public static ItemStack model(ItemStack stack, String model) {
        stack.setData(DataComponentTypes.ITEM_MODEL, Key.key("lom", model));
        return stack;
    }

    private static ItemStack paper(String model, String variant) {
        ItemStack it = model(new ItemStack(Material.PAPER), model);
        if (variant != null)
            it.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addString(variant).build());
        return it;
    }

    private static void named(ItemStack it, String name, List<String> lore) {
        it.editMeta(m -> {
            m.itemName(text(name));
            m.lore(lore.stream().map(MenuItems::text).toList());
        });
    }

    /** A picture with no tooltip. */
    public static ItemStack picture(String model) {
        ItemStack it = paper(model, null);
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        return it;
    }

    /** An invisible button over the art: only its tooltip shows. */
    public static ItemStack button(String name, List<String> lore) {
        ItemStack it = paper("invisible", null);
        named(it, name, lore);
        return it;
    }

    /** A {@code lom:charmenu_icon} icon (create, prev, next, race, occupation, playtime). */
    public static ItemStack icon(String variant, String name, List<String> lore) {
        ItemStack it = paper("charmenu_icon", variant);
        named(it, name, lore);
        return it;
    }

    /** A bank coin (the pack's {@code lom:coin_copper / coin_silver / coin_gold}). */
    public static ItemStack coin(String model, String name, String lore) {
        ItemStack it = paper(model, null);
        named(it, name, List.of(lore));
        return it;
    }
}
