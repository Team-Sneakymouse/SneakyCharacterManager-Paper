package net.sneakycharactermanager.paper.handlers.voice;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.logging.Logger;

import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicesManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sneakyav.api.VoiceFrame;
import net.sneakycharactermanager.paper.api.voice.TalkingNameplateLookup;
import net.sneakycharactermanager.paper.handlers.nametags.NameplateFixture;

/** {@link SimpleVoiceChatIntegrationTest} covers the plates themselves; this, what they get from SneakyAV. */
class SneakyAvIntegrationTest {

    private final ServicesManager services = mock(ServicesManager.class);
    private NameplateFixture f;
    private TalkingBodies bodies;
    private SneakyAvIntegration voice;
    private Player driver;
    private Player supporter;

    @BeforeEach
    void setUp() {
        f = new NameplateFixture();
        driver = f.character("Driver");
        supporter = f.character("Supporter");
        f.nick(driver, supporter);
        bodies = new TalkingBodies(services, Logger.getLogger("SneakyAvIntegrationTest"));
        voice = new SneakyAvIntegration(new TalkingPlates(bodies, () -> f.currentTick() * 50_000_000L));
    }

    @AfterEach
    void tearDown() {
        f.close();
    }

    private static VoiceFrame says(Player who, boolean cancelled) {
        var id = who.getUniqueId();
        VoiceFrame frame = mock(VoiceFrame.class);
        when(frame.speaker()).thenReturn(id);
        when(frame.opus()).thenReturn(new byte[] {1, 2});
        when(frame.cancelled()).thenReturn(cancelled);
        return frame;
    }

    @Test
    void whoeverIsHeardLightsUpUntilTheyStop() {
        voice.frame(says(supporter, true));
        voice.frame(says(driver, false));
        verify(f.plate(driver).entity).setTalking(true);
        verify(f.plate(supporter).entity, never()).setTalking(anyBoolean());
        f.ticks(10);
        verify(f.plate(driver).entity).setTalking(false);
    }

    @Test
    void theLookupPicksTheBody() {
        var body = supporter.getUniqueId();
        TalkingNameplateLookup lookup = mock(TalkingNameplateLookup.class);
        when(lookup.bodyFor(eq(driver.getUniqueId()), any())).thenReturn(body);
        when(services.load(TalkingNameplateLookup.class)).thenReturn(lookup);
        bodies.refresh();
        voice.frame(says(driver, false));
        verify(f.plate(supporter).entity).setTalking(true);
        verify(f.plate(driver).entity, never()).setTalking(anyBoolean());
    }
}
