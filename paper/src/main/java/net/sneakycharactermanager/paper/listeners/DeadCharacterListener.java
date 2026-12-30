package net.sneakycharactermanager.paper.listeners;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;

import me.clip.placeholderapi.PlaceholderAPI;
import net.sneakycharactermanager.common.JimmyCharacter;
import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.handlers.character.Character;
import net.sneakycharactermanager.paper.handlers.character.CharacterLoadedEvent;
import net.sneakycharactermanager.paper.handlers.character.DeadCharacters;
import net.sneakycharactermanager.paper.util.ProxyMessagingUtil;
import com.sneakyutils.util.TextUtility;

/**
 * A Killable character that dies becomes Dead (its revive cost locked in from Monica's money vision, SneakySDG's
 * {@code %sneakysdg_networth%}), and its owner respawns as their Jimmy. Anyone found wearing a dead character of their
 * own (a join, a forced load) is put on their Jimmy too.
 */
public class DeadCharacterListener implements Listener {

    /** Before anything clears the inventory or drops: the worth counts carried coins. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        Character c = Character.get(player);
        if (c == null || c.isJimmy() || !DeadCharacters.isKillable(c.getCharacterUUID())) return;
        if (cannotDie(player)) return;
        kill(player, c, player.getKiller(), true);
    }

    /**
     * Marks {@code c} (worn by {@code player}) Dead now, its revive cost from the player's money-vision worth. For an
     * admin or another plugin (SneakyMobile and SneakyHoldover, by reflection); a Killable character's death goes
     * through {@link #onDeath}.
     */
    public static void kill(Player player, Character c) {
        kill(player, c, null, false);
    }

    private static void kill(Player player, Character c, Player killer, boolean whileKillable) {
        boolean already = DeadCharacters.isDead(c.getCharacterUUID());
        DeadCharacters.Entry entry = new DeadCharacters.Entry(c.getCharacterUUID(), c.getOwnerUUID(),
                strip(c.getNameUnformatted()), c.getSkin(), c.isSlim(), c.getTexture(), c.getSignature(),
                DeadCharacters.cost(networth(player)), System.currentTimeMillis());
        DeadCharacters.markDead(entry);
        if (!already) DeadCharacters.reportDeath(player, entry, killer, whileKillable);
        SneakyCharacterManager.getInstance().getLogger().info("Character " + c.getCharacterUUID() + " ("
                + strip(c.getNameUnformatted()) + ") died while Killable and is now Dead.");
    }

    @EventHandler
    public void onRespawn(PlayerPostRespawnEvent event) {
        toJimmyIfDead(event.getPlayer(), 1L);
    }

    @EventHandler
    public void onLoaded(CharacterLoadedEvent event) {
        if (event.isSwap()) return;
        toJimmyIfDead(event.getPlayer(), 1L);
    }

    /** If the body wears a dead character of its own: tell them and load their Jimmy (after {@code delay} ticks). */
    public static void toJimmyIfDead(Player player, long delay) {
        if (DeadCharacters.isPlayableDead()) return;   // another plugin keeps the dead by their body instead
        Character c = Character.get(player);
        if (c == null || c.isJimmy() || !DeadCharacters.isDead(c.getCharacterUUID())) return;
        if (!c.getOwnerUUID().equals(player.getUniqueId())) return;
        String name = strip(c.getNameUnformatted());
        String dead = c.getCharacterUUID();
        Bukkit.getScheduler().runTaskLater(SneakyCharacterManager.getInstance(), () -> {
            Character now = Character.get(player);
            if (!player.isOnline() || now == null || !now.getCharacterUUID().equals(dead) || player.isDead()) return;
            player.sendMessage(TextUtility.INSTANCE.convertToComponent("&4" + name + " is dead. &7You wake up as Jimmy."));
            String owner = player.getUniqueId().toString();
            ProxyMessagingUtil.sendByteArray(player, "selectCharacter", owner, JimmyCharacter.id(owner));
        }, delay);
    }

    /** A Devil (SneakyRacials): this death is about to be called off. */
    private static boolean cannotDie(Player player) {
        if (!Bukkit.getPluginManager().isPluginEnabled("SneakyRacials")) return false;
        try {
            return Racials.cannotDie(player);
        } catch (RuntimeException | LinkageError e) {   // an older SneakyRacials
            return false;
        }
    }

    /** Touches SneakyRacials' class; loaded only once it's known to be on. */
    private static final class Racials {
        static boolean cannotDie(Player player) {
            return com.sneakymouse.sneakyracials.SneakyRacialsApi.cannotDie(player);
        }
    }

    private static String networth(Player player) {
        if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) return null;
        try {
            String v = PlaceholderAPI.setPlaceholders(player, "%sneakysdg_networth%");
            return v == null || v.contains("%") ? null : v;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static String strip(String s) {
        if (s == null) return "";
        return s.replaceAll("(?i)[&§][0-9a-fk-orx]", "").replaceAll("<[^>]*>", "").trim();
    }
}
