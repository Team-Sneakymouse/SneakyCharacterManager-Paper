package net.sneakycharactermanager.paper.listeners;

import net.sneakycharactermanager.paper.storage.CharacterResultEffects;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;

import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.api.character.PuppetLeaveEvent;
import net.sneakycharactermanager.paper.api.nameplate.ReleaseReason;
import net.sneakycharactermanager.paper.commands.CommandChar;
import net.sneakycharactermanager.paper.consolecommands.ConsoleCommandCharDisable;
import net.sneakycharactermanager.paper.handlers.character.Character;
import net.sneakycharactermanager.paper.handlers.skins.SkinCache;
import net.sneakycharactermanager.paper.handlers.skins.SkinQueue;
import net.sneakycharactermanager.paper.storage.DatabaseBackend;
import net.sneakycharactermanager.paper.util.ProxyMessagingUtil;

public class ConnectionEventListeners implements Listener {

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (SneakyCharacterManager.getInstance().getCharacterBackend() instanceof DatabaseBackend) {
            // A previous visit's local skin/undo history must not override SneakyDB on rejoin.
            // Keep history within this backend session so uniforms and character reloads still work.
            SneakyCharacterManager.getInstance().skinStateManager.clearPlayer(player.getUniqueId());
        }
        //We need to load other players names when a person joins
        SneakyCharacterManager.getInstance().nametagManager.loadNames(player);

        Bukkit.getScheduler().runTaskLater(SneakyCharacterManager.getInstance(), () -> {
            ProxyMessagingUtil.sendByteArray(player, "syncCharacters", player.getUniqueId().toString(), player.getUniqueId().toString());

            SneakyCharacterManager.getInstance().skinQueue.updatePriority(player, SkinQueue.PRIO_ONLINE);

            if (!ConsoleCommandCharDisable.isPlayerCharDisabled(player.getUniqueId().toString())) {
                new BukkitRunnable() {
                    private final PendingCharacterJoinTask pendingJoin = new PendingCharacterJoinTask(
                            player,
                            this::cancel,
                            () -> Character.isPlayedMapped(player),
                            () -> {
                                if (!Character.hasUnreadableFile(player))
                                    ProxyMessagingUtil.sendByteArray(player, "playerJoin", player.getUniqueId().toString());
                            });

                    @Override
                    public void run() {
                        pendingJoin.run();
                    }
                }.runTaskTimer(SneakyCharacterManager.getInstance(), 1, 20);
            }
        }, 5);
    }

    /**
     * MONITOR: other plugins put items they were holding for the player (a thrown weapon, a hat set aside) back into the
     * inventory in their own quit handlers, up to HIGHEST. Only then is the character saved and taken off, in one step.
     * Any handler that still changes the inventory must run earlier; one that needs the save done registers after us.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerLeave(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        var backend = SneakyCharacterManager.getInstance().getCharacterBackend();
        if (backend != null) backend.disconnect(player);
        CharacterResultEffects.forget(player);
            
        //Un-Nick player who is disconnecting from the server
        var nametags = SneakyCharacterManager.getInstance().nametagManager;
        nametags.dropAttachment(player.getUniqueId(), ReleaseReason.OWNER_QUIT);
        nametags.clearHidingOwnName(player);
        nametags.unnicknamePlayer(player);
        nametags.forgetPlayer(player.getUniqueId());

        //SkinCache.remove(player.getUniqueId().toString());

        Character character = Character.get(player);

        if (character == null) {
            if (!ConsoleCommandCharDisable.isPlayerCharDisabled(player.getUniqueId().toString())) SneakyCharacterManager.getInstance().getLogger().severe("SneakyCharacterManager found a player who quit out but wasn't a character. This should never happen: " + player.getName());
        } else {
            character.save();
        }
        SneakyCharacterManager.getInstance().skinQueue.updatePriority(player, SkinQueue.PRIO_OFFLINE);
        Character.remove(player, PuppetLeaveEvent.Reason.QUIT);

    }

}
