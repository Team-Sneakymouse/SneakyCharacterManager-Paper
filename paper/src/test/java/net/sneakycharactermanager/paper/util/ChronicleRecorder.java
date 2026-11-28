package net.sneakycharactermanager.paper.util;

import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;

import com.sneakyutils.signals.ChronicleEvent;

/**
 * Stands in for SneakyChronicle in a test: a listener on {@link ChronicleEvent}, so reports are made at all, and the
 * reports it heard. A test's {@code PluginManager} mock hands every event to {@link #deliver}. Close it after the test.
 */
public final class ChronicleRecorder implements AutoCloseable {
    private final Plugin recorder = mock(Plugin.class);
    public final List<ChronicleEvent> reports = new ArrayList<>();
    /** Runs inside each report, as the recorder's listener; null for none. */
    public java.util.function.Consumer<ChronicleEvent> onReport;

    public ChronicleRecorder() {
        when(recorder.isEnabled()).thenReturn(true);
        Listener listener = new Listener() {};
        ChronicleEvent.getHandlerList().register(new RegisteredListener(listener, (l, event) -> {
            ChronicleEvent report = (ChronicleEvent) event;
            reports.add(report);
            if (onReport != null) onReport.accept(report);
        }, EventPriority.MONITOR, recorder, false));
    }

    /** Delivers {@code event} to the listener if it is a report, as the server's plugin manager would. */
    public void deliver(Event event) {
        if (!(event instanceof ChronicleEvent)) return;
        for (RegisteredListener listener : ChronicleEvent.getHandlerList().getRegisteredListeners()) {
            try {
                listener.callEvent(event);
            } catch (org.bukkit.event.EventException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    public List<ChronicleEvent> of(String type) {
        return reports.stream().filter(r -> r.getType().equals(type)).toList();
    }

    @Override
    public void close() {
        ChronicleEvent.getHandlerList().unregister(recorder);
    }
}
