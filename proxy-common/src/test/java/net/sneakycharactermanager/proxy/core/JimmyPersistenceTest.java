package net.sneakycharactermanager.proxy.core;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.sneakycharactermanager.common.JimmyCharacter;
import net.sneakycharactermanager.proxy.common.ProxyLogger;
import net.sneakycharactermanager.proxy.common.ProxyPlatform;
import net.sneakycharactermanager.proxy.common.YamlFiles;

class JimmyPersistenceTest {

    @TempDir
    File dataFolder;

    @Test
    void everyAccountGetsOneJimmyWhoKeepsHisNameAndCantBeDeleted() {
        String owner = UUID.randomUUID().toString();
        String jimmyId = JimmyCharacter.id(owner);
        PlayerData data = repository().get(owner);
        CharacterData jimmy = data.getCharacter(jimmyId);
        assertNotNull(jimmy);
        assertEquals("Jimmy", jimmy.name());
        assertTrue(jimmy.enabled());
        assertTrue(JimmyCharacter.isJimmySkin(jimmy.skin()));

        data.setCharacterName(jimmyId, "Bob");
        data.setCharacterEnabled(jimmyId, false);
        assertEquals("Jimmy", data.getCharacter(jimmyId).name());
        assertTrue(data.getCharacter(jimmyId).enabled());

        // a reload keeps the same file: last played, the first character and Jimmy, nothing added
        PlayerData reloaded = repository().get(owner);
        assertNotNull(reloaded.getCharacter(jimmyId));
        File file = new File(new File(dataFolder, "characterdata"), owner + ".yml");
        assertEquals(3, YamlFiles.load(file, new NoLog()).size());
    }

    private static final class NoLog implements ProxyLogger {
        @Override public void info(String message) {}
        @Override public void warning(String message) {}
        @Override public void severe(String message) {}
        @Override public void severe(String message, Throwable throwable) {}
    }

    private PlayerDataRepository repository() {
        ProxyLogger logger = new NoLog();
        ProxyPlatform platform = new ProxyPlatform() {
            @Override public File dataFolder() { return dataFolder; }
            @Override public ProxyLogger logger() { return logger; }
            @Override public String playerName(UUID uuid) { return "Player"; }
        };
        return new PlayerDataRepository(platform, new GlobalSkinCache(dataFolder, logger));
    }
}
