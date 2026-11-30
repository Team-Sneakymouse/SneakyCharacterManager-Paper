package net.sneakycharactermanager.paper.handlers.character;

/**
 * Per-character play time: seconds a character has been worn, kept in its gameplay file under {@link #KEY}. A worn
 * character counts from the total its file had when it was put on ({@code base}) plus the time since ({@code since},
 * epoch millis), so every save writes the same running total and periodic saves never count a stretch twice.
 */
public final class Playtime {

	/** The gameplay file key (seconds). */
	public static final String KEY = "playtime";

	private Playtime() {}

	/** Seconds played: {@code base} plus the time worn since {@code since} (0: not being worn), never negative. */
	public static long total(long base, long since, long now) {
		long worn = since <= 0 || now < since ? 0 : (now - since) / 1000L;
		return Math.max(0, base) + worn;
	}

	/** "12h 34m", "34m" or "0m" (days count as hours). */
	public static String format(long seconds) {
		long minutes = Math.max(0, seconds) / 60;
		long hours = minutes / 60;
		minutes %= 60;
		return hours > 0 ? hours + "h " + minutes + "m" : minutes + "m";
	}
}
