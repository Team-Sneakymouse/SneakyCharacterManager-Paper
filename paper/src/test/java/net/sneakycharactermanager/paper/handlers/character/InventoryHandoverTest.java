package net.sneakycharactermanager.paper.handlers.character;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import com.sneakyutils.util.InventoryUtility;
import com.sneakyutils.util.PlayerUtil;

import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.api.character.CharacterKey;
import net.sneakycharactermanager.paper.api.character.PuppetLeaveEvent;
import net.sneakycharactermanager.paper.consolecommands.ConsoleCommandCharDisable;
import net.sneakycharactermanager.paper.handlers.nametags.NametagManager;
import net.sneakycharactermanager.paper.handlers.skins.SkinQueue;

/**
 * Which character's file a body's items end up in when characters change, load or fail to load. An inventory is one
 * word here: {@link #carried} is what the body carries, and the file stores that word.
 */
class InventoryHandoverTest {
    @TempDir Path data;

    final UUID id = UUID.randomUUID();
    final Player body = mock(Player.class);
    final SneakyCharacterManager plugin = mock(SneakyCharacterManager.class);
    final YamlConfiguration config = new YamlConfiguration();
    String carried = "live";
    /** Runs while {@code LoadCharacterEvent} is out. */
    Runnable listener = () -> {};
    boolean cancelled;
    MockedStatic<SneakyCharacterManager> plugins;
    MockedStatic<Bukkit> bukkit;
    MockedStatic<CharacterLoader> loader;
    MockedStatic<ConsoleCommandCharDisable> disables;
    MockedStatic<InventoryUtility> items;
    MockedStatic<PlayerUtil> players;

    @BeforeEach
    void setUp() {
        plugins = mockStatic(SneakyCharacterManager.class);
        bukkit = mockStatic(Bukkit.class);
        loader = mockStatic(CharacterLoader.class);
        disables = mockStatic(ConsoleCommandCharDisable.class);
        items = mockStatic(InventoryUtility.class);
        players = mockStatic(PlayerUtil.class);
        plugins.when(SneakyCharacterManager::getInstance).thenReturn(plugin);
        plugins.when(SneakyCharacterManager::getCharacterDataFolder).thenReturn(data.toFile());
        loader.when(() -> CharacterLoader.loadCharacter(any())).thenAnswer(call -> { listener.run(); return !cancelled; });
        items.when(() -> InventoryUtility.inventoryToPaperYaml(any(Inventory.class))).thenAnswer(call -> carried);
        items.when(() -> InventoryUtility.getSavedInventory(any())).thenAnswer(call -> {
            String saved = call.getArgument(0);
            if (saved.equals("broken")) throw new IOException("no such item");
            return new ItemStack[] {item(saved)};
        });
        config.set("manageInventories", true);
        config.set("manageLocations", false);
        when(plugin.getConfig()).thenReturn(config);
        when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger());
        when(plugin.writeFile(any(), anyString())).thenAnswer(call -> {
            Path target = call.getArgument(0);
            Files.createDirectories(target.getParent());
            Files.writeString(target, call.getArgument(1));
            return CompletableFuture.completedFuture(null);
        });
        plugin.nametagManager = mock(NametagManager.class);
        plugin.skinQueue = mock(SkinQueue.class);
        plugin.selectionMenu = mock(CharacterSelectionMenu.class);
        Server server = mock(Server.class);
        PluginManager events = mock(PluginManager.class);
        when(server.getPluginManager()).thenReturn(events);
        bukkit.when(Bukkit::getServer).thenReturn(server);
        bukkit.when(Bukkit::getPluginManager).thenReturn(events);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(body);
        PlayerInventory inventory = mock(PlayerInventory.class);
        doAnswer(call -> { carried = word(((ItemStack[]) call.getArgument(0))[0]); return null; }).when(inventory).setContents(any());
        when(body.getInventory()).thenReturn(inventory);
        when(body.getUniqueId()).thenReturn(id);
        when(body.isOnline()).thenReturn(true);
        when(body.getLocation()).thenReturn(new Location(null, 1, 2, 3));
    }

    @AfterEach
    void tearDown() {
        Character.remove(body, PuppetLeaveEvent.Reason.QUIT);
        players.close(); items.close(); disables.close(); loader.close(); bukkit.close(); plugins.close();
    }

    @Test
    void itemsHandedBackDuringTheSwitchGoToTheCharacterBeingLeft() throws Exception {
        saved("old", "sword");
        saved("new", "bread");
        character("old").load();
        carried = "nothing"; // the sword is in the air
        listener = () -> carried = "sword"; // its plugin puts it back

        assertTrue(character("new").load(LoadReason.OWN_SELECT));

        assertEquals("sword", stored("old"));
        assertEquals("bread", carried);
        assertEquals("bread", stored("new"));
    }

    @Test
    void itemsHandedBackDuringAReloadAreKept() throws Exception {
        saved("old", "sword");
        character("old").load();
        carried = "nothing";
        listener = () -> carried = "sword";

        assertTrue(character("old").load(LoadReason.OTHER));

        assertEquals("sword", carried);
        assertEquals("sword", stored("old"));
    }

    @Test
    void aCancelledSwitchStillSavesTheOldCharacterAndKeepsItOn() throws Exception {
        saved("old", "sword");
        saved("new", "bread");
        character("old").load();
        carried = "shield";
        cancelled = true;

        assertFalse(character("new").load(LoadReason.OWN_SELECT));

        assertEquals("shield", stored("old"));
        assertEquals("shield", carried);
        assertTrue(Character.isWearing(body, key("old")));
    }

    @Test
    void aListenerThatTakesTheBodyOffItsCharacterStopsTheSecondSave() throws Exception {
        saved("old", "sword");
        saved("new", "bread");
        character("old").load();
        listener = () -> { Character.remove(body, PuppetLeaveEvent.Reason.LOCKED_OUT); carried = "someone else's"; };

        character("new").load(LoadReason.OWN_SELECT);

        assertEquals("sword", stored("old"));
    }

    @Test
    void aCharacterWithAnUnreadableInventoryIsNotPutOnAndItsFileIsKept() throws Exception {
        saved("old", "sword");
        saved("new", "broken");
        character("old").load();
        String before = Files.readString(file("new").toPath());
        boolean[] asked = {false};
        listener = () -> asked[0] = true;

        assertFalse(character("new").load(LoadReason.OWN_SELECT));

        assertFalse(asked[0], "nothing may react to a load that doesn't happen");
        assertTrue(Character.isWearing(body, key("old")));
        assertEquals("sword", carried);
        assertEquals(before, Files.readString(file("new").toPath()));
        verify(plugin.selectionMenu, never()).openMenu(any());
    }

    @Test
    void aFileWithoutAnInventoryIsNotReplacedEither() throws Exception {
        saved("old", "sword");
        saved("new", null);
        character("old").load();

        assertFalse(character("new").load(LoadReason.OWN_SELECT));
        assertTrue(Character.isWearing(body, key("old")));
    }

    @Test
    void loggingInAsAnUnreadableCharacterOffersTheMenuAndStopsAsking() throws Exception {
        saved("last", "broken");
        saved("other", "bread");

        assertFalse(character("last").load(LoadReason.OWN_JOIN));

        verify(plugin.selectionMenu).openMenu(body);
        assertTrue(Character.hasUnreadableFile(body));
        assertTrue(Character.carriesUnloadedItems(body));

        assertTrue(character("other").load(LoadReason.OWN_SELECT));
        assertFalse(Character.hasUnreadableFile(body));
        assertEquals("bread", carried);
    }

    @Test
    void aFirstCharacterStillStartsFromWhatTheBodyCarries() throws Exception {
        assertFalse(Character.carriesUnloadedItems(body), "nothing is saved yet, so there is no second copy");

        assertTrue(character("first").load(LoadReason.OWN_JOIN));

        assertEquals("live", carried);
        assertEquals("live", stored("first"));
    }

    @Test
    void itemsAreOnlyHeldUntilTheCharacterIsOn() throws Exception {
        saved("old", "sword");
        assertTrue(Character.carriesUnloadedItems(body));

        disables.when(() -> ConsoleCommandCharDisable.isPlayerCharDisabled(id.toString())).thenReturn(true);
        assertFalse(Character.carriesUnloadedItems(body), "locked out of its characters on purpose");
        disables.when(() -> ConsoleCommandCharDisable.isPlayerCharDisabled(id.toString())).thenReturn(false);

        config.set("manageInventories", false);
        assertFalse(Character.carriesUnloadedItems(body), "no load replaces the inventory");
        config.set("manageInventories", true);

        Player npc = mock(Player.class);
        when(npc.getUniqueId()).thenReturn(id);
        assertFalse(Character.carriesUnloadedItems(npc));

        character("old").load();
        assertFalse(Character.carriesUnloadedItems(body));
    }

    @Test
    void theAutosaveSpreadsPlayersOverTicksAndSavesEachOnceAMinute() throws Exception {
        List<Player> bodies = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            UUID other = UUID.randomUUID();
            Player player = mock(Player.class);
            PlayerInventory inventory = mock(PlayerInventory.class);
            when(player.getUniqueId()).thenReturn(other);
            when(player.isOnline()).thenReturn(true);
            when(player.getInventory()).thenReturn(inventory);
            when(player.getLocation()).thenReturn(new Location(null, i, 0, 0));
            bodies.add(player);
            new Character(new CharacterKey(other, "c"), player, "C", "", "", "", "", false, "", "").load();
        }
        clearInvocations(plugin);
        Autosave autosave = new Autosave();

        autosave.tick();
        verify(plugin, times(2)).writeFile(any(), anyString());
        autosave.tick();
        verify(plugin, times(4)).writeFile(any(), anyString());
        Character.remove(bodies.get(0), PuppetLeaveEvent.Reason.QUIT); // saved by its own quit
        for (int i = 2; i < Autosave.PERIOD_TICKS; i++) autosave.tick();
        verify(plugin, atMost(5)).writeFile(any(), anyString());
        clearInvocations(plugin);
        for (int i = 0; i < Autosave.PERIOD_TICKS; i++) autosave.tick();
        verify(plugin, times(4)).writeFile(any(), anyString());

        for (Player player : bodies) Character.remove(player, PuppetLeaveEvent.Reason.QUIT);
    }

    private final List<ItemStack> made = new ArrayList<>();
    private final List<String> words = new ArrayList<>();

    private ItemStack item(String word) {
        ItemStack item = mock(ItemStack.class);
        made.add(item);
        words.add(word);
        return item;
    }

    private String word(ItemStack item) {
        for (int i = 0; i < made.size(); i++) if (made.get(i) == item) return words.get(i);
        throw new AssertionError("unknown item");
    }

    private CharacterKey key(String character) {
        return new CharacterKey(id, character);
    }

    private Character character(String character) {
        return new Character(key(character), body, character, "", "", "", "", false, "", "");
    }

    private File file(String character) {
        return new File(new File(data.toFile(), id.toString()), character + ".yml");
    }

    private void saved(String character, String inventory) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("playtimeSeconds", 5);
        yaml.set("inventory", inventory);
        yaml.save(file(character));
    }

    private String stored(String character) {
        return YamlConfiguration.loadConfiguration(file(character)).getString("inventory");
    }
}
