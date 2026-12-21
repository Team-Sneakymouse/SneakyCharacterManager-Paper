package net.sneakycharactermanager.paper.handlers.character;

import java.util.ArrayDeque;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Once a minute saves every worn character, a few per tick so no single tick turns every inventory into text. The round
 * is kept short on purpose: items two players just traded are then in both files within about a second.
 */
public final class Autosave {

    static final int PERIOD_TICKS = 1200;
    static final int PER_TICK = 2;

    /** Bodies still to save in this round. Main thread only. */
    private final ArrayDeque<Player> due = new ArrayDeque<>();
    private int tick;

    Autosave() {}

    public static void start(Plugin plugin) {
        plugin.getServer().getScheduler().runTaskTimer(plugin, new Autosave()::tick, 0, 1);
    }

    void tick() {
        // A round that is somehow still running is finished first, not started over.
        if (tick++ % PERIOD_TICKS == 0 && due.isEmpty()) due.addAll(Character.wearers());
        for (int i = 0; i < PER_TICK && !due.isEmpty(); i++) Character.saveWorn(due.poll());
    }
}
