package net.sneakycharactermanager.paper.api.title;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.admincommands.CommandTitleGrant;
import net.sneakycharactermanager.paper.handlers.titles.TitlePermissionGranter;
import net.sneakycharactermanager.paper.handlers.titles.TitleRegistry;
import net.sneakycharactermanager.paper.util.ProxyMessagingUtil;

class TitleCatalogueTest {
    final MockedStatic<SneakyCharacterManager> plugins = mockStatic(SneakyCharacterManager.class);
    final MockedStatic<ProxyMessagingUtil> proxy = mockStatic(ProxyMessagingUtil.class);
    final SneakyCharacterManager plugin = mock(SneakyCharacterManager.class);
    final Player carrier = mock(Player.class);

    TitleCatalogueTest() {
        plugin.titleRegistry = new TitleRegistry();
        plugins.when(SneakyCharacterManager::getInstance).thenReturn(plugin);
        when(plugin.getCharacterBackend()).thenReturn(null);
    }

    @AfterEach
    void close() {
        proxy.close();
        plugins.close();
    }

    @Test
    void aMissingTitleIsAskedForInNobodysName() {
        assertFalse(TitleCatalogue.loaded());
        assertTrue(TitleCatalogue.add(carrier, " Master Buster "));
        proxy.verify(() -> ProxyMessagingUtil.sendByteArray(carrier, "createTitle",
                TitleCatalogue.NOBODY, TitleCatalogue.NOBODY, "master_buster", "Master Buster"));
    }

    @Test
    void aKnownTitleOrAnEmptyOneIsNotAskedFor() {
        plugin.titleRegistry.replaceAll(Map.of("the_ghost", "The Ghost"));
        assertTrue(TitleCatalogue.loaded());
        assertTrue(TitleCatalogue.contains("The Ghost"));
        assertFalse(TitleCatalogue.add(carrier, "the ghost"));
        assertFalse(TitleCatalogue.add(carrier, " !? "));
        proxy.verify(() -> ProxyMessagingUtil.sendByteArray(any(), any(), any(Object[].class)), never());
    }

    @Test
    void theAnswerGrantsNothing() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
             MockedStatic<TitlePermissionGranter> granter = mockStatic(TitlePermissionGranter.class)) {
            bukkit.when(() -> Bukkit.getPlayer(UUID.fromString(TitleCatalogue.NOBODY))).thenReturn(null);
            CommandTitleGrant.handleCreateResult(TitleCatalogue.NOBODY, TitleCatalogue.NOBODY, true, "buster", "Buster", "");
            granter.verifyNoInteractions();
            verifyNoInteractions(carrier);
        }
    }

    @Test
    void thePermissionIsTheOneTitlegrantGives() {
        assertEquals("sneakycharacters.title.brick_buster", TitleCatalogue.permission("Brick Buster"));
    }
}
