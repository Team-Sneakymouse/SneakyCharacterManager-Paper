package net.sneakycharactermanager.paper.api.character;

import java.util.Objects;

import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import com.destroystokyo.paper.profile.ProfileProperty;

import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.handlers.character.Character;
import net.sneakycharactermanager.paper.handlers.character.CharacterLoader;
import net.sneakycharactermanager.paper.handlers.character.CharacterUpdates;
import net.sneakycharactermanager.paper.handlers.skins.SkinQueue;
import net.sneakycharactermanager.paper.util.SkinUtil;

/**
 * Changing the skin of the character a player wears from another plugin, saved to the character as {@code /skin}
 * saves it. SneakyWizards' Outfits minor spell (2026-12-19) uses it, by reflection, to swap between a character's saved
 * outfits.
 *
 * <p>All methods must be called on the server main thread.
 */
public final class CharacterSkins {

    private CharacterSkins() {}

    /**
     * Puts an already signed skin ({@code textures} value and signature) on the player and saves it to the character
     * they wear, at once (no fetch), as {@code /skin state} does. Returns false, changing nothing, when they wear no
     * character, wear Jimmy, or a {@code CharacterSkinAppliedEvent} listener refused the skin.
     */
    public static boolean wear(Player player, String texture, String signature) {
        Objects.requireNonNull(texture, "texture");
        Objects.requireNonNull(signature, "signature");
        Character character = Character.get(Objects.requireNonNull(player, "player"));
        if (character == null || character.isJimmy()) return false;
        ProfileProperty property = new ProfileProperty("textures", texture, signature);
        if (!SkinUtil.skinAllowed(player, property)) return false;
        // a listener switched or released the body: the skin was for the character it wore before
        Character now = Character.get(player);
        if (now == null || !now.getKey().equals(character.getKey())) return false;
        // newest skin for the character: older queued skin jobs must not land on top of it later
        SneakyCharacterManager.getInstance().skinQueue.supersede(character.getKey());
        SkinUtil.putSkin(player, property);

        String url = SkinUtil.getTextureUrl(property);
        boolean slim = SkinUtil.isSlimModel(property, character.isSlim());
        if (url != null && !url.isEmpty()) {
            character.setSkin(url);
            character.setTexture(texture);
            character.setSignature(signature);
            character.setSlim(slim);
            CharacterUpdates.send(player, character.getKey(), CharacterUpdates.LEGACY_SKIN, url, "", texture, signature, slim);
            SneakyCharacterManager.getInstance().skinStateManager.recordChanged(player.getUniqueId(), character.getKey());
        }
        return true;
    }

    /**
     * Fetches, signs and puts on the skin at {@code url} for the character the player wears and saves it, as
     * {@code /skin <url> [slim|classic]} does but without its chat lines. {@code slim} null: worked out from the image.
     * The skin arrives later; returns false when it can't be asked for (no character, Jimmy).
     */
    public static boolean wearUrl(Player player, String url, @Nullable Boolean slim) {
        Objects.requireNonNull(url, "url");
        Character character = Character.get(Objects.requireNonNull(player, "player"));
        if (character == null || character.isJimmy()) return false;
        CharacterLoader.updateSkin(player, character.getKey(), url, slim, null, SkinQueue.PRIO_SKIN, true);
        return true;
    }
}
