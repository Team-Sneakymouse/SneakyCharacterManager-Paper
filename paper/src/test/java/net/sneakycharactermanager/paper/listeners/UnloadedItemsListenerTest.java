package net.sneakycharactermanager.paper.listeners;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.sneakycharactermanager.paper.handlers.character.Character;

/** Items stay put while a player's character hasn't loaded; which players that is, see {@code InventoryHandoverTest}. */
class UnloadedItemsListenerTest {
    final Player player = mock(Player.class);
    final UnloadedItemsListener listener = new UnloadedItemsListener();
    MockedStatic<Character> characters;

    @BeforeEach
    void setUp() {
        characters = mockStatic(Character.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        unloaded(true);
    }

    @AfterEach
    void tearDown() {
        characters.close();
    }

    @Test
    void droppingWaitsForTheCharacter() {
        assertTrue(drop().isCancelled());
        unloaded(false);
        assertFalse(drop().isCancelled());
    }

    /** The server drops the cursor item after the quit event, when the character is saved and off: that drop stands. */
    @Test
    void theCursorItemOfAPlayerWhoIsLeavingStillDrops() {
        PlayerQuitEvent quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(player);
        listener.onQuit(quit);
        assertFalse(drop().isCancelled());
    }

    @Test
    void dyingBeforeTheCharacterLoadedDropsNothing() {
        PlayerDeathEvent death = mock(PlayerDeathEvent.class);
        List<ItemStack> drops = new ArrayList<>(List.of(mock(ItemStack.class)));
        when(death.getPlayer()).thenReturn(player);
        when(death.getDrops()).thenReturn(drops);

        listener.onDeath(death);

        verify(death).setKeepInventory(true);
        assertEquals(List.of(), drops);
    }

    /** Other plugins hand items back in quit handlers up to HIGHEST; the save must come after all of them. */
    @Test
    void theQuitSaveRunsAfterEveryPluginThatHandsItemsBack() throws Exception {
        Method quit = ConnectionEventListeners.class.getMethod("onPlayerLeave", PlayerQuitEvent.class);
        assertEquals(EventPriority.MONITOR, quit.getAnnotation(EventHandler.class).priority());
    }

    private PlayerDropItemEvent drop() {
        PlayerDropItemEvent event = new PlayerDropItemEvent(player, mock(Item.class));
        listener.onDrop(event);
        return event;
    }

    private void unloaded(boolean is) {
        characters.when(() -> Character.carriesUnloadedItems(player)).thenReturn(is);
    }
}
