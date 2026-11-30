package net.sneakycharactermanager.paper.handlers.character.menu;

import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * The wallet rows of the /char panel. For now these are placeholder numbers for looks (Rob, 2026-11-30): stable per
 * character, so a character always shows the same wallet. The real wallets come from SneakyEconomy later
 * ({@code SneakyEconomy.api().balance(UUID characterId)} -> {@code CompletableFuture<Balance>} with
 * {@code gold()/silver()/penny()}); when it's wired in, change {@link #of} only. No SneakyEconomy dependency yet.
 */
public final class BankBalances {

    /** Pennies, silver and gold; {@code known} is false when the balance couldn't be read. */
    public record Balance(long penny, long silver, long gold, boolean known) {
        public static final Balance UNKNOWN = new Balance(0, 0, 0, false);
    }

    private BankBalances() {}

    /** The wallet of {@code characterId}. Never fails. */
    public static CompletableFuture<Balance> of(UUID owner, String characterId) {
        return CompletableFuture.completedFuture(placeholder(characterId));
    }

    /** Made-up but stable numbers for {@code characterId}. */
    static Balance placeholder(String characterId) {
        SplittableRandom r = new SplittableRandom(characterId == null ? 0 : characterId.hashCode());
        return new Balance(r.nextLong(0, 100), r.nextLong(0, 40), r.nextLong(0, 12), true);
    }
}
