package net.sneakycharactermanager.paper.handlers.voice;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import net.sneakycharactermanager.paper.SneakyCharacterManager;

/**
 * Simple Voice Chat integration: toggles talking nameplates based on incoming voice packets. A registered
 * {@link net.sneakycharactermanager.paper.api.voice.TalkingNameplateLookup} picks whose nameplate a packet lights up.
 */
public class SimpleVoiceChatIntegration implements VoicechatPlugin {

    // Must run before plugins like SneakyVoiceChat (priority 100) that cancel this event;
    // SVC stops dispatching to lower-priority listeners once cancelled.
    private static final int MIC_EVENT_PRIORITY = 101;

    private final TalkingPlates plates;

    public SimpleVoiceChatIntegration(TalkingBodies bodies) {
        this(bodies, System::nanoTime);
    }

    /** {@code clock} returns nanoseconds and is read from the voice thread. */
    SimpleVoiceChatIntegration(TalkingBodies bodies, LongSupplier clock) {
        plates = new TalkingPlates(bodies, clock);
    }

    @Override
    public String getPluginId() {
        return "sneakycharactermanager";
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, onMicPacket(), MIC_EVENT_PRIORITY);
    }

    private Consumer<MicrophonePacketEvent> onMicPacket() {
        return event -> {
            // Use INFO so we can confirm packets are coming through without changing the global log level
            UUID uuid = resolveSender(event);
            if (uuid == null) {
                SneakyCharacterManager.getInstance().getLogger().info("[SVC] Could not resolve speaker for MicrophonePacketEvent");
                return;
            }
            // This listener runs before SneakyVoiceChat (100) cancels the event, so the lookup sees the sent payload.
            plates.heard(uuid, () -> event.getPacket().getOpusEncodedData());
        };
    }

    private UUID resolveSender(MicrophonePacketEvent event) {
        try {
            var conn = event.getSenderConnection();
            if (conn != null && conn.getPlayer() != null) return conn.getPlayer().getUuid();
        } catch (Throwable ignored) {}
        try {
            var senderMethod = event.getClass().getMethod("getSender");
            Object sender = senderMethod.invoke(event);
            if (sender != null) {
                var uuidMethod = sender.getClass().getMethod("getUuid");
                Object uuidObj = uuidMethod.invoke(sender);
                if (uuidObj instanceof UUID) return (UUID) uuidObj;
            }
        } catch (Throwable ignored) {}
        SneakyCharacterManager.getInstance().getLogger().fine("[SVC] resolveSender: no sender found");
        return null;
    }
}
