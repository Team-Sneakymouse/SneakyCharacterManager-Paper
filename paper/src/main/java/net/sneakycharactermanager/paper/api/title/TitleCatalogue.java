package net.sneakycharactermanager.paper.api.title;

import java.util.Objects;

import org.bukkit.entity.Player;

import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.handlers.titles.TitleRegistry;
import net.sneakycharactermanager.paper.util.ProxyMessagingUtil;

/**
 * The list of titles there are (the proxy's {@code titles.yml}, or the database), for plugins that hand titles out. A
 * title shows in {@code /title} for whoever has {@link #permission(String)}, but only once it's in this list.
 *
 * <p>All methods must be called on the server main thread.
 */
public final class TitleCatalogue {

    /** Nobody: the answer finds no admin and no target, so the title is granted to and equipped on no one. */
    static final String NOBODY = "00000000-0000-0000-0000-000000000000";

    private TitleCatalogue() {}

    /** The permission that unlocks the title with this display text (or key), keyed as {@code /titlegrant} does. */
    public static String permission(String title) {
        return TitleRegistry.permissionNode(Objects.requireNonNull(title, "title"));
    }

    /** Whether the list has arrived on this server yet: it comes with the first player who joins. */
    public static boolean loaded() {
        return !SneakyCharacterManager.getInstance().titleRegistry.all().isEmpty();
    }

    /** Whether the title with this display text (or key) is in the list. */
    public static boolean contains(String title) {
        return SneakyCharacterManager.getInstance().titleRegistry.contains(Objects.requireNonNull(title, "title"));
    }

    /**
     * Adds a title, unless its key is there already (then its display text stays as it is). Nobody gets it, and nobody is
     * told. True when it was asked for; it's in the list a moment later. False, asking for nothing, when it's there
     * already or the text has no letters or numbers.
     *
     * @param carrier any online player: the message to the proxy travels over their connection
     */
    public static boolean add(Player carrier, String display) {
        Objects.requireNonNull(carrier, "carrier");
        String key = TitleRegistry.normalizeTitleKey(Objects.requireNonNull(display, "display"));
        if (key.isEmpty() || contains(key)) return false;
        // The database needs no carrier, and a failure there would be told to them.
        Player via = SneakyCharacterManager.getInstance().getCharacterBackend() == null ? carrier : null;
        ProxyMessagingUtil.sendByteArray(via, "createTitle", NOBODY, NOBODY, key, display.trim());
        return true;
    }
}
