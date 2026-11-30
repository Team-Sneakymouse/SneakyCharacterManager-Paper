package net.sneakycharactermanager.paper.handlers.character.menu;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import net.sneakycharactermanager.paper.SneakyCharacterManager;

/**
 * Reads SneakyVariables values of any owner (online or not) for the /char menu: {@code offline().all(owner)}.
 * SneakyVariables loads after SCM (it depends on SCM for character scope), so SCM can't join its classpath; this goes
 * through its class loader by reflection instead. Without SneakyVariables, or if that ever fails (logged once), every
 * read completes with an empty map.
 */
public final class Variables {

    private static boolean broken;

    private Variables() {}

    public static CompletableFuture<Map<String, Object>> character(String characterId) {
        return all("character", characterId);
    }

    static CompletableFuture<Map<String, Object>> player(UUID player) {
        return all("player", player.toString());
    }

    @SuppressWarnings("unchecked")
    private static CompletableFuture<Map<String, Object>> all(String scope, String id) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("SneakyVariables");
        if (broken || plugin == null || !plugin.isEnabled()) return CompletableFuture.completedFuture(Collections.emptyMap());
        try {
            ClassLoader loader = plugin.getClass().getClassLoader();
            Class<?> entry = Class.forName("com.sneakyvariables.api.SneakyVariables", true, loader);
            if (!(boolean) entry.getMethod("isAvailable").invoke(null)) return CompletableFuture.completedFuture(Collections.emptyMap());
            Object api = entry.getMethod("api").invoke(null);
            Object offline = api.getClass().getMethod("offline").invoke(api);
            Class<?> ownerRef = Class.forName("com.sneakyvariables.api.OwnerRef", true, loader);
            Object owner = ownerRef.getMethod(scope, scope.equals("player") ? UUID.class : String.class)
                    .invoke(null, scope.equals("player") ? UUID.fromString(id) : id);
            Class<?> offlineType = Class.forName("com.sneakyvariables.api.OfflineVariables", true, loader);
            Method all = offlineType.getMethod("all", ownerRef);
            CompletableFuture<Map<String, Object>> f = (CompletableFuture<Map<String, Object>>) all.invoke(offline, owner);
            return f.exceptionally(ex -> Collections.emptyMap());
        } catch (Throwable ex) {
            broken = true;
            SneakyCharacterManager.getInstance().getLogger().warning(
                    "Couldn't read SneakyVariables for the /char menu (" + ex + "); race, occupation and bank show '?'.");
            return CompletableFuture.completedFuture(Collections.emptyMap());
        }
    }

    /** The value as text, or null if unset/blank. Numbers lose a trailing ".0". */
    public static String text(Map<String, Object> values, String name) {
        Object v = values.get(name);
        if (v == null) return null;
        if (v instanceof Number n) {
            double d = n.doubleValue();
            return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
        }
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    public static long number(Map<String, Object> values, String name) {
        Object v = values.get(name);
        if (v instanceof Number n) return (long) Math.floor(n.doubleValue());
        if (v != null) try { return (long) Math.floor(Double.parseDouble(v.toString())); } catch (NumberFormatException ignored) { }
        return 0;
    }
}
