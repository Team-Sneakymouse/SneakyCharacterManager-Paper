package net.sneakycharactermanager.common;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

/**
 * Jimmy: the character every account has, first in /char and outside the slot count. He is a real character with his
 * own inventory and location, but his ID is fixed per account ({@link #id}), so storage can make sure he exists without
 * ever duplicating him, and every module can tell him apart without a flag. His name and skin never change.
 */
public final class JimmyCharacter {

    public static final String NAME = "Jimmy";
    /** The orange-armour Jimmy (Citizens NPCs 23, 26, 28-30, 32, 35, 73 on dev wear it), classic arms. */
    public static final String SKIN_URL =
            "http://textures.minecraft.net/texture/926f1575b1d03e1253b07c59513cc4f1a3216e1e3422492015e75557374842a2";
    public static final boolean SLIM = false;
    private static final String TEXTURE_HASH = SKIN_URL.substring(SKIN_URL.lastIndexOf('/') + 1);

    private JimmyCharacter() {}

    /** Jimmy's character ID for this account: a name-based UUID, the same on every server and backend. */
    public static String id(String owner) {
        String key = "sneakycharactermanager:jimmy:" + owner.trim().toLowerCase(Locale.ROOT);
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
    }

    public static String id(UUID owner) {
        return id(owner.toString());
    }

    /** True if {@code characterId} is this account's Jimmy. */
    public static boolean is(String owner, String characterId) {
        if (owner == null || characterId == null || owner.isBlank()) return false;
        return id(owner).equalsIgnoreCase(characterId.trim());
    }

    public static boolean is(UUID owner, String characterId) {
        return owner != null && is(owner.toString(), characterId);
    }

    /**
     * True if {@code characterId} is some account's Jimmy, owner unknown: Jimmy IDs are name-based (version 3) UUIDs,
     * every other character ID is random (version 4).
     */
    public static boolean isAnyJimmy(String characterId) {
        if (characterId == null) return false;
        try {
            return UUID.fromString(characterId.trim()).version() == 3;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** True if a skin URL (http or https, any host form) is Jimmy's skin texture. */
    public static boolean isJimmySkin(String url) {
        return url != null && url.trim().endsWith("/" + TEXTURE_HASH);
    }
}
