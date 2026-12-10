package net.sneakycharactermanager.paper.api.wallet;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Tells the /char menu what a character's wallet holds. Without one, the menu's wallet row shows no amount. The
 * economy plugin registers one; SCM does not depend on it.
 *
 * <p>Register it in Bukkit's {@link org.bukkit.plugin.ServicesManager}, on the main thread:
 *
 * <pre>{@code
 * Bukkit.getServicesManager().register(WalletLookup.class,
 *         character -> balanceLater(character).thenApply(money -> Optional.of(textOf(money))),
 *         myPlugin, ServicePriority.Normal);
 * }</pre>
 *
 * SCM asks the highest-priority registration once per character each time /char opens, when that character is
 * first shown, and keeps the answer while the menu stays open: an amount can be out of date until /char is opened
 * again. It asks none once the lookup is unregistered, which Bukkit does when the registering plugin disables.
 */
@FunctionalInterface
public interface WalletLookup {

    /**
     * Called on the main thread, so it must not block.
     *
     * @param character the character's id
     * @return the amount to show, as the player reads it (the economy writes it, money symbols included); empty if
     *         the wallet is not known. It may complete on any thread. Until it completes, and if it fails or the
     *         lookup throws, the row shows no amount.
     */
    CompletableFuture<Optional<String>> wallet(UUID character);
}
