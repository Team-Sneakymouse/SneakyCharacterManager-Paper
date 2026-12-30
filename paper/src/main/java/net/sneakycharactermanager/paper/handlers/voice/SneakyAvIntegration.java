package net.sneakycharactermanager.paper.handlers.voice;

import org.bukkit.plugin.Plugin;

import com.sneakyav.api.SneakyAVApi;
import com.sneakyav.api.VoiceApi;
import com.sneakyav.api.VoiceFrame;
import com.sneakyav.api.VoiceListener;

/** Talking nameplates on SneakyAV's voice chat, used where Simple Voice Chat isn't installed. The only class that names its API. */
public final class SneakyAvIntegration implements VoiceListener {

    // Before SneakyVoiceChat (100), so a lookup sees the sent payload; after the plugins that mute.
    private static final int PRIORITY = 101;

    private final TalkingPlates plates;

    SneakyAvIntegration(TalkingPlates plates) {
        this.plates = plates;
    }

    /** Listens until {@code plugin} disables. False if the voice chat is off. */
    public static boolean start(Plugin plugin) {
        SneakyAVApi api = SneakyAVApi.get();
        VoiceApi voice = api == null ? null : api.voice();
        if (voice == null || !voice.running()) return false;
        TalkingBodies bodies = new TalkingBodies(plugin.getServer().getServicesManager(), plugin.getLogger());
        bodies.start(plugin.getServer().getPluginManager(), plugin);
        voice.listen(plugin, PRIORITY, new SneakyAvIntegration(new TalkingPlates(bodies, System::nanoTime)));
        return true;
    }

    @Override
    public void frame(VoiceFrame frame) {
        if (!frame.cancelled() && frame.opus().length > 0) plates.heard(frame.speaker(), frame::opus);
    }
}
