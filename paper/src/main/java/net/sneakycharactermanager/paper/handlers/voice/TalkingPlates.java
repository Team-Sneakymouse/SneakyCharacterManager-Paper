package net.sneakycharactermanager.paper.handlers.voice;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.sneakycharactermanager.paper.SneakyCharacterManager;

/** Lights the nameplate of whoever talks, on whichever voice chat is there, until they have been quiet for a while. */
final class TalkingPlates {

    private static final int TALKING_TIMEOUT_TICKS = 10; // 0.5 seconds of inactivity to stop talking
    private static final long NANOS_PER_TICK = 50_000_000L;
    private static final long TALKING_TIMEOUT_NANOS = TALKING_TIMEOUT_TICKS * NANOS_PER_TICK;

    // When each talking nameplate last heard a packet; a key is present exactly while its plate is lit. Written by the
    // voice thread (packets) and the main thread (expiry), so every transition is one atomic map operation.
    private final Map<UUID, Long> lastHeard = new ConcurrentHashMap<>();
    private final TalkingBodies bodies;
    private final LongSupplier clock;

    /** {@code clock} returns nanoseconds and is read from the voice thread. */
    TalkingPlates(TalkingBodies bodies, LongSupplier clock) {
        this.bodies = bodies;
        this.clock = clock;
    }

    /** Voice thread: {@code speaker} said {@code payload}, which is read only if somebody may talk through another body. */
    void heard(UUID speaker, java.util.function.Supplier<byte[]> payload) {
        UUID body = bodies.active() ? bodies.bodyFor(speaker, payload.get()) : speaker;
        if (body != null) handleTalking(body);
    }

    /**
     * Voice thread, once per packet. Only records the time: the scheduler is touched when a nameplate starts talking,
     * never per packet, because each cancel queues a scan of the server's pending tasks on the main thread.
     */
    private void handleTalking(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null) return;

        if (lastHeard.put(uuid, clock.getAsLong()) == null) {
            SneakyCharacterManager.getInstance().nametagManager.setTalking(player, true);
            scheduleExpiry(uuid, TALKING_TIMEOUT_TICKS);
        }
    }

    private void scheduleExpiry(UUID uuid, long delayTicks) {
        Bukkit.getScheduler().runTaskLater(SneakyCharacterManager.getInstance(), () -> expire(uuid), delayTicks);
    }

    /**
     * Main thread. Turns the nameplate off once no packet arrived for the timeout; otherwise checks again when the rest
     * of it has passed. Delays are converted to ticks at 20 TPS, so under lag a check runs late: a single packet at
     * 10 TPS keeps the plate lit for about a second, as the old fixed 10-tick timer did.
     */
    private void expire(UUID uuid) {
        while (true) {
            Long heard = lastHeard.get(uuid);
            if (heard == null) return; // Only expiry removes keys, and one expiry runs per lit plate.
            long remainingNanos = TALKING_TIMEOUT_NANOS - (clock.getAsLong() - heard);
            if (remainingNanos > 0) {
                scheduleExpiry(uuid, Math.max(1, (remainingNanos + NANOS_PER_TICK - 1) / NANOS_PER_TICK));
                return;
            }
            // Fails when a packet arrived since the read; that packet saw the key, started nothing, and is rechecked.
            if (lastHeard.remove(uuid, heard)) break;
        }
        Player player = Bukkit.getPlayer(uuid);
        if (player != null) SneakyCharacterManager.getInstance().nametagManager.setTalking(player, false);
    }
}
