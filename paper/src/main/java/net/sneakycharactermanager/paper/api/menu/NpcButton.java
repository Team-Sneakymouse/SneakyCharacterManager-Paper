package net.sneakycharactermanager.paper.api.menu;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * The /char menu's NPC button (under the wallet's coin): it opens SneakySleepers' NPC menu, {@code /sleeper}. SCM does
 * not depend on SneakySleepers; without its command, or for someone who may not use it, there is no button.
 *
 * <p>Other plugins can tell by {@link #available} that players reach the NPC menu from /char (SneakyInventoryUtils frees
 * its own NPC button then). An SCM without this class has no such button.
 */
public final class NpcButton {

    private static final String COMMAND = "sleeper";
    private static final String PERMISSION = "sneakysleepers.command.sleeper";

    private NpcButton() {}

    /** Whether /char shows the button to {@code player}. */
    public static boolean available(Player player) {
        return Bukkit.getCommandMap().getCommand(COMMAND) != null && player.hasPermission(PERMISSION);
    }

    /** Opens the NPC menu for {@code player}. Not from inside an inventory event: run it a tick later there. */
    public static void open(Player player) {
        player.performCommand(COMMAND);
    }
}
