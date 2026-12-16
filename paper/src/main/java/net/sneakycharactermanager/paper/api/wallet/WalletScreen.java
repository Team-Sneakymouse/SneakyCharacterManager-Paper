package net.sneakycharactermanager.paper.api.wallet;

import org.bukkit.entity.Player;

/**
 * Opens the screen where a player takes coins and notes out of the wallet of the character they wear and puts them in.
 * The plugin that has that screen registers one (SneakyNPCs); SCM does not depend on it. Without one, the /char menu's
 * wallet row only shows the amount.
 *
 * <p>Register it in Bukkit's {@link org.bukkit.plugin.ServicesManager}, on the main thread:
 *
 * <pre>{@code
 * Bukkit.getServicesManager().register(WalletScreen.class, (player, back) -> open(player, back), myPlugin, ServicePriority.Normal);
 * }</pre>
 *
 * Any plugin may open it, from a purse for example: load the service and call {@link #open}.
 */
@FunctionalInterface
public interface WalletScreen {

    /**
     * Called on the main thread, and not from inside an inventory event: run it a tick later there.
     *
     * @param player who looks into the wallet of the character they wear
     * @param back   opens the screen this one was opened from again; runs on the main thread when the player closes the
     *               wallet or clicks its back button, while they are online. It may open nothing.
     */
    void open(Player player, Runnable back);
}
