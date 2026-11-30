package net.sneakycharactermanager.paper.handlers.character.menu;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * The bank rows of the /char panel. Balances are the SneakyVariables player variables {@code bankPenny},
 * {@code bankSilver} and {@code bankGold} (account-wide, so every character of an account shows the same; SneakyNPCs
 * deposits and withdraws). If they move to character scope (or to SneakyEconomy), change {@link #of} only.
 */
public final class BankBalances {

    /** Pennies, silver and gold; {@code known} is false when SneakyVariables couldn't be read. */
    public record Balance(long penny, long silver, long gold, boolean known) {
        public static final Balance UNKNOWN = new Balance(0, 0, 0, false);
    }

    private BankBalances() {}

    /** The bank of the account owning {@code characterId}. Completes off the main thread; never fails. */
    public static CompletableFuture<Balance> of(UUID owner, String characterId) {
        return Variables.player(owner).thenApply(BankBalances::from);
    }

    static Balance from(Map<String, Object> v) {
        if (v.isEmpty()) return Balance.UNKNOWN;
        return new Balance(Variables.number(v, "bankPenny"), Variables.number(v, "bankSilver"), Variables.number(v, "bankGold"), true);
    }
}
