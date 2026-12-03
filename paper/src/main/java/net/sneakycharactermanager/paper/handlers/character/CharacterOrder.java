package net.sneakycharactermanager.paper.handlers.character;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import net.sneakycharactermanager.common.JimmyCharacter;
import net.sneakycharactermanager.paper.SneakyCharacterManager;

/**
 * The order of an account's characters in /char, which the owner sets with F in the menu. Jimmy is always first and
 * never in the stored order. Stored as runtime data, one character ID per line, in
 * {@code character-order/<owner>.txt}; characters not in it (new ones) follow in storage order.
 */
public final class CharacterOrder {

    private static final Map<UUID, List<String>> cache = new ConcurrentHashMap<>();

    private CharacterOrder() {}

    /** The owner's stored order (character IDs, Jimmy left out). Completes on the main thread. */
    public static CompletableFuture<List<String>> load(UUID owner) {
        List<String> cached = cache.get(owner);
        if (cached != null) return CompletableFuture.completedFuture(cached);
        return SneakyCharacterManager.getInstance().readFile(file(owner)).handle((content, failure) -> {
            List<String> order = failure == null ? parse(content) : List.of();
            cache.putIfAbsent(owner, order);
            return cache.get(owner);
        });
    }

    /** Saves the owner's order (main thread). */
    public static void save(UUID owner, List<String> order) {
        List<String> copy = List.copyOf(order);
        cache.put(owner, copy);
        Path path = file(owner);
        path.getParent().toFile().mkdirs();
        SneakyCharacterManager.getInstance().writeFile(path, String.join("\n", copy) + "\n");
    }

    static List<String> parse(String content) {
        List<String> ids = new ArrayList<>();
        if (content == null) return ids;
        for (String line : content.split("\\R")) {
            String id = line.trim();
            if (!id.isEmpty() && !ids.contains(id)) ids.add(id);
        }
        return List.copyOf(ids);
    }

    /**
     * {@code characters} in /char order: the owner's Jimmy first, then the ones in {@code order} as listed there, then
     * the rest in the order they came in.
     */
    public static <T> List<T> sorted(List<T> characters, Function<T, String> id, String owner, List<String> order) {
        Map<String, Integer> rank = new HashMap<>();
        for (int i = 0; i < order.size(); i++) rank.putIfAbsent(order.get(i), i);
        List<T> jimmy = new ArrayList<>(), ranked = new ArrayList<>(), rest = new ArrayList<>();
        for (T c : characters) {
            String cid = id.apply(c);
            if (JimmyCharacter.is(owner, cid)) {
                if (jimmy.isEmpty()) jimmy.add(c);
            } else if (rank.containsKey(cid)) {
                ranked.add(c);
            } else {
                rest.add(c);
            }
        }
        ranked.sort((a, b) -> Integer.compare(rank.get(id.apply(a)), rank.get(id.apply(b))));
        List<T> out = new ArrayList<>(jimmy);
        out.addAll(ranked);
        out.addAll(rest);
        return out;
    }

    /**
     * The order (Jimmy left out) after moving {@code picked} to position {@code target} of {@code shown} (the list as
     * /char shows it, Jimmy first). A target on Jimmy, or before him, puts it right after him; a target past the end puts
     * it last. Jimmy himself can't be moved: the order stays as it is.
     */
    public static List<String> move(List<String> shown, String owner, String picked, int target) {
        List<String> ids = new ArrayList<>();
        for (String id : shown) if (!JimmyCharacter.is(owner, id)) ids.add(id);
        if (JimmyCharacter.is(owner, picked) || !ids.contains(picked)) return List.copyOf(ids);
        boolean jimmyShown = shown.stream().anyMatch(id -> JimmyCharacter.is(owner, id));
        int index = target - (jimmyShown ? 1 : 0);
        ids.remove(picked);
        index = Math.max(0, Math.min(index, ids.size()));
        ids.add(index, picked);
        return List.copyOf(ids);
    }

    private static Path file(UUID owner) {
        return new File(new File(SneakyCharacterManager.getInstance().getDataFolder(), "character-order"),
                owner + ".txt").toPath().toAbsolutePath();
    }
}
