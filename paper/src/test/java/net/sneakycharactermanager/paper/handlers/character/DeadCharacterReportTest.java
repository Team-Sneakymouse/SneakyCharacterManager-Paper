package net.sneakycharactermanager.paper.handlers.character;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import com.sneakyutils.signals.ChronicleEvent;

import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.listeners.DeadCharacterListener;
import net.sneakycharactermanager.paper.util.ChronicleRecorder;

/** The admins' record of a character dying for good, coming back, and being made killable. */
class DeadCharacterReportTest {
    @TempDir Path data;

    final UUID id = UUID.randomUUID();
    final UUID owner = UUID.randomUUID();
    final Player player = mock(Player.class);
    final Character worn = mock(Character.class);
    ChronicleRecorder chronicle;
    MockedStatic<SneakyCharacterManager> plugins;
    MockedStatic<Bukkit> bukkit;
    MockedStatic<Character> characters;

    @BeforeEach
    void setUp() {
        plugins = mockStatic(SneakyCharacterManager.class);
        bukkit = mockStatic(Bukkit.class);
        characters = mockStatic(Character.class);
        SneakyCharacterManager plugin = mock(SneakyCharacterManager.class);
        when(plugin.getDataFolder()).thenReturn(data.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger());
        plugins.when(SneakyCharacterManager::getInstance).thenReturn(plugin);
        chronicle = new ChronicleRecorder();
        PluginManager events = mock(PluginManager.class);
        doAnswer(call -> {
            chronicle.deliver(call.getArgument(0));
            return null;
        }).when(events).callEvent(any());
        bukkit.when(Bukkit::getPluginManager).thenReturn(events);
        bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
        DeadCharacters.load(); // nothing on disk: forgets what another test left

        when(player.getUniqueId()).thenReturn(owner);
        when(player.isOnline()).thenReturn(true);
        when(worn.getCharacterUUID()).thenReturn(id.toString());
        when(worn.getOwnerUUID()).thenReturn(owner);
        when(worn.getNameUnformatted()).thenReturn("&cBob");
        when(worn.getPlayer()).thenReturn(player);
        characters.when(() -> Character.get(player)).thenReturn(worn);
        characters.when(Character::getAll).thenReturn(List.of(worn));
    }

    @AfterEach
    void tearDown() {
        DeadCharacters.load();
        chronicle.close();
        characters.close(); bukkit.close(); plugins.close();
    }

    @Test
    void aKillableCharactersDeathNamesItsKillerAndIsNotAlsoAKillableChange() {
        DeadCharacters.setKillable(id.toString(), true);
        chronicle.reports.clear();
        Player killer = mock(Player.class);
        UUID killerId = UUID.randomUUID();
        when(killer.getUniqueId()).thenReturn(killerId);
        bukkit.when(() -> Bukkit.getPlayer(killerId)).thenReturn(killer);
        when(player.getKiller()).thenReturn(killer);

        die();

        assertEquals(1, chronicle.reports.size());
        ChronicleEvent report = chronicle.reports.get(0);
        assertEquals("sneakycharactermanager.character_died", report.getType());
        assertEquals(owner, report.getActor().getAccount());
        assertEquals(List.of(killerId), report.getTargets().stream().map(ChronicleEvent.Subject::getAccount).toList());
        assertEquals(Map.of("character_id", id.toString(), "character_owner", owner.toString(), "character_name", "Bob",
                "revive_cost", 1L, "while_killable", true), report.getDetails());
    }

    @Test
    void anNpcKillerIsNotReportedAsAnAccount() {
        DeadCharacters.setKillable(id.toString(), true);
        Player npc = mock(Player.class);
        when(npc.getUniqueId()).thenReturn(UUID.randomUUID()); // Bukkit.getPlayer doesn't know it
        when(player.getKiller()).thenReturn(npc);

        die();

        assertEquals(List.of(), chronicle.of("sneakycharactermanager.character_died").get(0).getTargets());
    }

    @Test
    void anOrdinaryDeathIsNotReported() {
        die();

        assertEquals(List.of(), chronicle.reports);
    }

    @Test
    void beingMarkedDeadNamesNoKillerAndCountsOnce() {
        when(player.getKiller()).thenReturn(mock(Player.class)); // whoever hit them last didn't do this

        DeadCharacterListener.kill(player, worn);
        DeadCharacterListener.kill(player, worn);

        assertEquals(1, chronicle.reports.size());
        assertEquals(false, chronicle.reports.get(0).getDetails().get("while_killable"));
        assertEquals(List.of(), chronicle.reports.get(0).getTargets());
    }

    @Test
    void aReviveIsReportedOnceForTheCharacterWhenNobodyWearsIt() {
        DeadCharacters.markDead(new DeadCharacters.Entry(id.toString(), owner, "Bob", "", false, "", "", 1234, 5));
        characters.when(Character::getAll).thenReturn(List.of());

        assertTrue(DeadCharacters.revive(id.toString()));
        assertFalse(DeadCharacters.revive(id.toString()));

        assertEquals(1, chronicle.reports.size());
        ChronicleEvent report = chronicle.reports.get(0);
        assertEquals("sneakycharactermanager.character_revived", report.getType());
        assertNull(report.getActor());
        assertEquals(List.of(new ChronicleEvent.Subject(null, id, null)), report.getTargets());
        assertEquals(Map.of("character_id", id.toString(), "character_owner", owner.toString(), "character_name", "Bob",
                "revive_cost", 1234L), report.getDetails());
    }

    @Test
    void killableIsReportedForTheWearerOnlyWhenItChanges() {
        DeadCharacters.setKillable(id.toString(), true);
        DeadCharacters.setKillable(id.toString(), true);
        DeadCharacters.setKillable(id.toString(), false);

        List<ChronicleEvent> reports = chronicle.of("sneakycharactermanager.character_killable_changed");
        assertEquals(List.of(true, false), reports.stream().map(r -> r.getDetails().get("killable")).toList());
        assertEquals(List.of(new ChronicleEvent.Subject(owner, null, null)), reports.get(0).getTargets());
    }

    private void die() {
        PlayerDeathEvent death = mock(PlayerDeathEvent.class);
        when(death.getPlayer()).thenReturn(player);
        new DeadCharacterListener().onDeath(death);
    }
}
