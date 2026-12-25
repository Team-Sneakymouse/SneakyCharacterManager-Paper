package net.sneakycharactermanager.paper.listeners;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerTeleportEvent;

import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.api.nameplate.ReleaseReason;
import net.sneakycharactermanager.paper.handlers.character.CharacterSwap;
import net.sneakycharactermanager.paper.handlers.nametags.NametagManager;

public class TeleportEvents implements Listener {

    /**
     * A plate on the player rides along, to another world too, and one on an anchor stays there on a same-world
     * teleport. Changing world ends an attachment (its anchor stays behind), and the plate is rebuilt on the player.
     *
     * <p>MONITOR + ignoreCancelled: only teleports that will actually happen, at their final destination.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGamemodeChange(PlayerTeleportEvent event) {
        if (event.getFrom().getWorld() == event.getTo().getWorld()) return;
        Player player = event.getPlayer();
        // A swap whose teleport a listener sends to another world is refused, and puts the body back.
        if (CharacterSwap.isSwapping(player)) return;
        NametagManager manager = SneakyCharacterManager.getInstance().nametagManager;
        if (manager.dropAttachment(player.getUniqueId(), ReleaseReason.OWNER_CHANGED_WORLD)) manager.rebuild(player);
    }

}
