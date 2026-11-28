package net.sneakycharactermanager.paper.handlers.character;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import com.sneakyutils.signals.ChronicleEvent;
import com.sneakyutils.util.PlayerUtil;

import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.api.character.CharacterKey;
import net.sneakycharactermanager.paper.api.character.PuppetLeaveEvent;
import net.sneakycharactermanager.paper.consolecommands.ConsoleCommandCharDisable;
import net.sneakycharactermanager.paper.handlers.skins.SkinQueue;
import net.sneakycharactermanager.paper.util.ChronicleRecorder;

/** The admins' record of a load: {@code sneakycharactermanager.character_switched}. Swaps: {@code SwapTest}. */
class CharacterSwitchReportTest {
    @TempDir Path data;

    final UUID wearerId = UUID.randomUUID();
    final UUID ownerId = UUID.randomUUID();
    final Player wearer = mock(Player.class);
    final SneakyCharacterManager plugin = mock(SneakyCharacterManager.class);
    final YamlConfiguration config = new YamlConfiguration();
    /** What happened, in order: "report:<character_id>", "loaded:<character id>". */
    final List<String> order = new ArrayList<>();
    ChronicleRecorder chronicle;
    MockedStatic<SneakyCharacterManager> plugins;
    MockedStatic<Bukkit> bukkit;
    MockedStatic<CharacterLoader> loader;
    MockedStatic<ConsoleCommandCharDisable> disables;
    MockedStatic<GameplayFile> files;
    MockedStatic<PlayerUtil> players;

    @BeforeEach
    void setUp() {
        plugins = mockStatic(SneakyCharacterManager.class);
        bukkit = mockStatic(Bukkit.class);
        loader = mockStatic(CharacterLoader.class);
        disables = mockStatic(ConsoleCommandCharDisable.class);
        files = mockStatic(GameplayFile.class, CALLS_REAL_METHODS);
        files.when(() -> GameplayFile.emptyInventory(anyInt())).thenReturn("EMPTY");
        players = mockStatic(PlayerUtil.class);
        plugins.when(SneakyCharacterManager::getInstance).thenReturn(plugin);
        plugins.when(SneakyCharacterManager::getCharacterDataFolder).thenReturn(data.toFile());
        loader.when(() -> CharacterLoader.loadCharacter(any())).thenReturn(true);
        config.set("manageInventories", false);
        when(plugin.getConfig()).thenReturn(config);
        when(plugin.writeFile(any(), anyString())).thenReturn(CompletableFuture.completedFuture(null));
        plugin.nametagManager = mock(net.sneakycharactermanager.paper.handlers.nametags.NametagManager.class);
        plugin.skinQueue = mock(SkinQueue.class);
        World world = mock(World.class);
        when(world.getSpawnLocation()).thenReturn(new Location(null, 7, 70, 7));
        bukkit.when(Bukkit::getWorlds).thenReturn(List.of(world));
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(inventory.getSize()).thenReturn(41);
        when(wearer.getInventory()).thenReturn(inventory);
        when(wearer.getUniqueId()).thenReturn(wearerId);
        when(wearer.getLocation()).thenReturn(new Location(null, 1, 2, 3));

        chronicle = new ChronicleRecorder();
        // What the recorder reads for the actor: the character the body wears at that moment.
        chronicle.onReport = report -> order.add("report:" + Character.get(wearer).getCharacterUUID());
        PluginManager events = mock(PluginManager.class);
        doAnswer(call -> {
            Event event = call.getArgument(0);
            chronicle.deliver(event);
            if (event instanceof CharacterLoadedEvent loaded) order.add("loaded:" + loaded.getCharacterUUID());
            return null;
        }).when(events).callEvent(any());
        Server server = mock(Server.class);
        when(server.getPluginManager()).thenReturn(events);
        bukkit.when(Bukkit::getServer).thenReturn(server);
        bukkit.when(Bukkit::getPluginManager).thenReturn(events);
    }

    @AfterEach
    void tearDown() {
        chronicle.close();
        Character.remove(wearer, PuppetLeaveEvent.Reason.QUIT);
        players.close(); files.close(); disables.close(); loader.close(); bukkit.close(); plugins.close();
    }

    @Test
    void aLoadOntoABodyThatWoreNothingIsReportedWithoutAPreviousCharacter() {
        character(wearerId, "own", "Own Self").load();

        List<ChronicleEvent> reports = chronicle.of("sneakycharactermanager.character_switched");
        assertEquals(1, reports.size());
        ChronicleEvent report = reports.get(0);
        assertEquals(wearerId, report.getActor().getAccount());
        assertNull(report.getActor().getCharacter(), "the recorder adds the character the body wears");
        assertEquals(List.of(), report.getTargets());
        assertEquals(List.of(), report.getThings());
        assertNull(report.getPlace(), "where the body stands once the character is on");
        assertEquals(Map.of("character_id", "own", "character_owner", wearerId.toString(), "character_name", "Own Self",
                "swap", false, "first_load", true), report.getDetails());
    }

    @Test
    void aSwitchNamesBothCharactersAndIsReportedBeforeTheLoadedEventWhileTheNewOneIsOn() {
        character(ownerId, "borrowed", "Borrowed Self").load();
        order.clear();
        chronicle.reports.clear();
        players.clearInvocations();

        character(wearerId, "own", "Own Self").load();

        assertEquals(List.of("report:own", "loaded:own"), order);
        players.verify(() -> PlayerUtil.clearCachedChecks(wearer)); // before the report, so it isn't a stale name
        ChronicleEvent report = chronicle.of("sneakycharactermanager.character_switched").get(0);
        assertEquals(wearerId, report.getActor().getAccount());
        Map<String, Object> details = report.getDetails();
        assertEquals("own", details.get("character_id"));
        assertEquals(wearerId.toString(), details.get("character_owner"));
        assertEquals("Own Self", details.get("character_name"));
        assertEquals("borrowed", details.get("previous_character_id"));
        assertEquals(ownerId.toString(), details.get("previous_character_owner"), "a puppet: owned by another account");
        assertEquals("Borrowed Self", details.get("previous_character_name"));
        assertEquals(false, details.get("swap"));
    }

    @Test
    void reloadingTheWornCharacterIsNotASwitch() {
        Character own = character(wearerId, "own", "Own Self");
        own.load();
        chronicle.reports.clear();

        own.load();

        assertEquals(List.of(), chronicle.reports);
        assertTrue(order.contains("loaded:own") && order.lastIndexOf("loaded:own") > order.indexOf("loaded:own"),
                "the reload still fired its CharacterLoadedEvent");
    }

    @Test
    void aCancelledLoadIsNotReported() {
        loader.when(() -> CharacterLoader.loadCharacter(any())).thenReturn(false);

        character(wearerId, "own", "Own Self").load();

        assertEquals(List.of(), chronicle.reports);
    }

    private Character character(UUID owner, String id, String name) {
        return new Character(new CharacterKey(owner, id), wearer, name, "", "", "", "", false, "", "");
    }
}
