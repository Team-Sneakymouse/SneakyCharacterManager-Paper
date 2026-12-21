package net.sneakycharactermanager.paper.handlers.character;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectOutputStream;
import org.yaml.snakeyaml.external.biz.base64Coder.Base64Coder;

import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.api.character.CharacterKey;

/**
 * A character's Paper-local gameplay state (location, inventory, attributes) lives in
 * {@code characterdata/<owner>/<characterId>.yml}. It is keyed by the owner, never by whoever wears the character.
 *
 * <p>Writes go through the plugin's async writer. Until a write lands, {@link #read} and {@link #exists} see the
 * newest queued content, so loading a character right after it was saved (the same body reloading it, or another
 * body picking it up) never reads an older file.
 */
final class GameplayFile {

    /** Newest write queued for each file and not yet on disk. */
    private static final Map<Path, Queued> unwritten = new ConcurrentHashMap<>();

    /** One queued write. Compared by identity: only the write that queued an entry may clear it, even if a later
     *  write happens to carry the same content (A, B, A). */
    private static final class Queued {
        final String content;
        Queued(String content) { this.content = content; }
    }

    /** How many writes each file has had queued, so {@link #latest} notices one that came and landed meanwhile. */
    private static final Map<Path, Long> writeCounts = new ConcurrentHashMap<>();

    private GameplayFile() {}

    static File of(CharacterKey key) {
        return new File(ownerDirectory(key.owner()), key.characterId() + ".yml");
    }

    /** True once any character of this owner has a gameplay file on this server. */
    static boolean ownerHasFiles(CharacterKey key) {
        return ownerHasFiles(key.owner());
    }

    static boolean ownerHasFiles(UUID owner) {
        return ownerDirectory(owner).exists();
    }

    /** How many writes {@code file} has had queued: changes whenever {@link #read} may answer something new. */
    static long writeCount(File file) {
        return writeCounts.getOrDefault(path(file), 0L);
    }

    static boolean exists(File file) {
        return unwritten.containsKey(path(file)) || file.exists();
    }

    static YamlConfiguration read(File file) {
        Queued queued = unwritten.get(path(file));
        if (queued == null) return YamlConfiguration.loadConfiguration(file);
        String pending = queued.content;
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(pending);
            return config;
        } catch (InvalidConfigurationException e) {
            return YamlConfiguration.loadConfiguration(file);
        }
    }

    /**
     * The file's newest content without a disk read on the main thread, for event handlers: the queued write if there
     * is one, otherwise the file, read on another thread. An empty string means there is no file. Call on the main
     * thread; it completes there, at once if a write is queued, with content no later write has replaced.
     */
    static CompletableFuture<String> latest(File file) {
        Path path = path(file);
        Queued queued = unwritten.get(path);
        if (queued != null) return CompletableFuture.completedFuture(queued.content);
        long seen = writeCounts.getOrDefault(path, 0L);
        return SneakyCharacterManager.getInstance().readFile(path).thenCompose(onDisk ->
                writeCounts.getOrDefault(path, 0L) == seen ? CompletableFuture.completedFuture(onDisk) : latest(file));
    }

    /**
     * Queues {@code content} for the file. The future completes once the write landed (or failed) and this write's
     * queue entry is gone; see {@link Character#saveAndWait} for what landed means.
     */
    static CompletableFuture<Void> write(File file, String content) {
        file.getParentFile().mkdirs();
        Path path = path(file);
        Queued queued = new Queued(content);
        unwritten.put(path, queued);
        writeCounts.merge(path, 1L, Long::sum);
        return SneakyCharacterManager.getInstance().writeFile(path, content)
                .whenComplete((ignored, failure) -> unwritten.remove(path, queued));
    }

    /** A new character's state: world spawn and an empty inventory. */
    static YamlConfiguration fresh(int inventorySize) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("location", Bukkit.getWorlds().get(0).getSpawnLocation());
        config.set("inventory", emptyInventory(inventorySize));
        return config;
    }

    static String emptyInventory(int size) {
        try {
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            BukkitObjectOutputStream dataOutput = new BukkitObjectOutputStream(outputStream);
            dataOutput.writeInt(size);
            for (int i = 0; i < size; i++) {
                dataOutput.writeObject(new ItemStack(Material.AIR));
            }
            dataOutput.close();
            return Base64Coder.encodeLines(outputStream.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException("Could not convert inventory to base64.", e);
        }
    }

    private static Path path(File file) {
        return file.toPath().toAbsolutePath();
    }

    private static File ownerDirectory(UUID owner) {
        return new File(SneakyCharacterManager.getCharacterDataFolder(), owner.toString());
    }
}
