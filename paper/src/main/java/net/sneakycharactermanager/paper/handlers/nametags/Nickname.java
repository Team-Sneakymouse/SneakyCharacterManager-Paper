package net.sneakycharactermanager.paper.handlers.nametags;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import net.kyori.adventure.text.minimessage.MiniMessage;

public class Nickname {

    private String nickname;
    private String title;
    /** The plain name drawn red, or null. */
    private String redName;
    private final String uuid;
    private final UUID ownerId;
    private final NicknameEntity nametag;
    /** Viewers SCM has hidden this plate from with its own plugin key; reset with every new display. */
    final Set<UUID> hiddenFrom = new HashSet<>();

    /**
     * Nickname type helper class. Handles most function calling and string formatting for Nicknames.
     * @param player Player this nickname is owned by
     * @param nickname Starter nickname for the player
     * */
    public Nickname(Player player, String nickname) {
        this(player, nickname, null);
    }

    public Nickname(Player player, String nickname, String title) {
        this(player, nickname, title, NicknameEntity::new);
    }

    Nickname(Player player, String nickname, String title, Function<Player, NicknameEntity> entities) {
        this.nametag = entities.apply(player);
        this.ownerId = player.getUniqueId();
        this.uuid = ownerId.toString();
        this.nickname = nickname;
        try {
            this.setNickname(nickname, title);
        } catch (RuntimeException | Error failure) {
            try {
                nametag.destroy();
            } catch (RuntimeException | Error cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    /**
     * Set the nickname of the owning player.
     * This nickname by default supports MiniMessages! So you can format the name as needed!
     * @see MiniMessage
     * @param nickname New nickname to set.
     * */
    public void setNickname(String nickname) {
        setNickname(nickname, null);
    }

    public void setNickname(String nickname, String title) {
        Player player = Bukkit.getPlayer(UUID.fromString(this.uuid));
        if (player == null) return;
        this.nickname = nickname;
        this.title = title;
        nametag.updatePackets(nickname, title);
    }

    /**
     * Draws {@code ownName} red where the plate shows it ({@link DangerName}); null for the plain look. The nickname
     * itself stays as it was set.
     * @return whether the plate's text changed and has to be sent again
     */
    boolean setRedName(String ownName) {
        if (Objects.equals(redName, ownName)) return false;
        redName = ownName;
        nametag.setRedName(ownName);
        nametag.updatePackets(nickname, title);
        return true;
    }

    /**
     * Send the requester the nicknamed players real name!
     * This function is called by another player, not the person who owns this nickname.
     * @param requester Player who requested to see the real name of this player
     * @param enabled Are they turning the feature on or off
     * */
    public void showRealName(Player requester, boolean enabled) {
        if (enabled) {
            nametag.sendOn(requester);
        }
        else {
            nametag.sendCharacter(requester);
        }
    }

    /**
     * Remove the nickname of a player.
     * This destroys the fake nameplate
     * */
    public void unNick() {
        nametag.destroy();
    }

    /**
     * Set the nametag hidden state for the requester
     * @param requester Player who wants to hide names
     * */
    public void hideName(Player requester) {
        nametag.sendOff(requester);
    }

    public void showHiddenName(Player requester) {
        nametag.sendHiddenOn(requester);
    }

    public String getOwnerUuid() {
        return uuid;
    }

    UUID ownerId() {
        return ownerId;
    }

    TextDisplay display() {
        return nametag.display();
    }

    boolean isValid() {
        return nametag.isValid();
    }

    boolean mountOn(Entity vehicle) {
        return nametag.mountOn(vehicle);
    }

    public void setTalking(boolean talking) {
        nametag.setTalking(talking);
    }

    /**
     * Get the players current Nickname!
     * @return The Players Nickname
     * */
    public String getNickname() { return nickname; }

}
