package net.sneakycharactermanager.paper.listeners;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.server.PluginDisableEvent;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;

import io.papermc.paper.event.player.PlayerTrackEntityEvent;

import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.api.nameplate.ReleaseReason;
import net.sneakycharactermanager.paper.handlers.nametags.NametagManager;
import net.sneakycharactermanager.paper.handlers.nametags.NicknameEntity;

/** Ends nameplate attachments whose consumer, anchor or world went away, and remounts plates knocked off. */
public class NameplateLifecycleListener implements Listener {

    private final SneakyCharacterManager plugin;

    public NameplateLifecycleListener(SneakyCharacterManager plugin) {
        this.plugin = plugin;
    }

    private NametagManager manager() {
        return plugin.nametagManager;
    }

    /** Fired before the consumer's onDisable, so its plates can still be returned. SCM's own disable is separate. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPluginDisable(PluginDisableEvent event) {
        if (event.getPlugin() == plugin) return;
        manager().releaseConsumer(event.getPlugin());
    }

    /** Removal, chunk unload or world change of an anchor. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityRemove(EntityRemoveFromWorldEvent event) {
        manager().anchorRemoved(event.getEntity().getUniqueId());
    }

    /** Backstop for world changes that did not go through a non-cancelled teleport event (e.g. respawn). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        manager().releaseOwner(event.getPlayer().getUniqueId(), ReleaseReason.OWNER_CHANGED_WORLD);
    }

    /** Someone new sees a plate: walked up, arrived, or the plate's owner did. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlateTracked(PlayerTrackEntityEvent event) {
        if (!event.getEntity().getScoreboardTags().contains(NicknameEntity.SCOREBOARD_TAG)) return;
        manager().plateTracked(event.getEntity(), event.getPlayer());
    }

    /** Another plugin ejected the plate (e.g. legacy {@code setPassenger} on its owner): remount it next tick. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlateDismount(EntityDismountEvent event) {
        if (!event.getEntity().getScoreboardTags().contains(NicknameEntity.SCOREBOARD_TAG)) return;
        manager().plateDismounted(event.getEntity());
    }
}
