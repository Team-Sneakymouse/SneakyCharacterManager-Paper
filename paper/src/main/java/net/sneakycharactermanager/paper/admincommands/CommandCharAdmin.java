package net.sneakycharactermanager.paper.admincommands;

import java.util.Locale;
import net.sneakycharactermanager.paper.handlers.character.Character;
import net.sneakycharactermanager.paper.handlers.character.DeadCharacters;
import net.sneakycharactermanager.paper.listeners.DeadCharacterListener;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import net.sneakycharactermanager.common.JimmyCharacter;
import net.sneakycharactermanager.paper.SneakyCharacterManager;
import com.sneakyutils.util.TextUtility;

public class CommandCharAdmin extends CommandBaseAdmin {

    public CommandCharAdmin() {
        super("charadmin");
        this.description = "Switch between your different characters!";
        this.setUsage("/charadmin <playerName> | killable <player|characterId> [on|off] | kill <player> | revive <characterId>");
    }

    @Override
    public boolean execute(@NotNull CommandSender sender, @NotNull String commandLabel, @NotNull String[] args) {
        if (args.length >= 1 && SUBCOMMANDS.contains(args[0].toLowerCase(Locale.ROOT))) return dead(sender, args);

        if (!(sender instanceof Player opener)) {
            sender.sendMessage(TextUtility.INSTANCE.convertToComponent("&4Must be a player to run this command"));
            return false;
        }

        if (args.length != 1) {
            opener.sendMessage(TextUtility.INSTANCE.convertToComponent("&4Invalid Usage: " + this.usageMessage));
            return false;
        }

        Bukkit.getAsyncScheduler().runNow(SneakyCharacterManager.getInstance(), (s) -> {
            OfflinePlayer player = Bukkit.getOfflinePlayer(args[0]);
            Bukkit.getScheduler().runTask(SneakyCharacterManager.getInstance(), () -> {
                String playerUUID = player.getUniqueId().toString();
                File playerDir = new File(SneakyCharacterManager.getCharacterDataFolder(), playerUUID);
                if (playerDir.exists()) {
                    opener.sendMessage(TextUtility.INSTANCE.convertToComponent("&aLoading character admin menu for player: &b" + args[0]));
                    SneakyCharacterManager.getInstance().selectionMenu.openAdminMenu(player, opener);
                } else {
                    opener.sendMessage(TextUtility.INSTANCE.convertToComponent("&aUnknown player: &b" + args[0]));
                }
            });
        });
        return true;
    }

    private static final List<String> SUBCOMMANDS = List.of("killable", "kill", "revive");

    /**
     * Dead characters (console too): {@code killable <player|characterId> [on|off]} marks the character the player
     * wears, or the character with that ID (offline too), Killable (dying makes it Dead; never a Jimmy),
     * {@code kill <player>} makes it Dead now, {@code revive <characterId>} clears Dead.
     */
    private boolean dead(CommandSender sender, String[] args) {
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("revive")) {
            if (args.length != 2) return usage(sender, "/charadmin revive <characterId>");
            DeadCharacters.Entry entry = DeadCharacters.get(args[1]);
            if (!DeadCharacters.revive(args[1])) {
                sender.sendMessage(TextUtility.INSTANCE.convertToComponent("&cNo dead character with ID " + args[1] + "."));
                return false;
            }
            sender.sendMessage(TextUtility.INSTANCE.convertToComponent("&aRevived &b" + entry.name() + "&a."));
            return true;
        }
        if (args.length < 2) return usage(sender, sub.equals("kill") ? "/charadmin kill <player>" : "/charadmin killable <player|characterId> [on|off]");
        Player target = Bukkit.getPlayerExact(args[1]);
        // killable by character ID: offline characters too (Monica's Lifenote marks her phone contacts Perma)
        if (sub.equals("killable") && target == null && isCharacterId(args[1])) {
            String id = args[1];
            if (JimmyCharacter.isAnyJimmy(id)) {
                sender.sendMessage(TextUtility.INSTANCE.convertToComponent("&cJimmy can't die: he's always there to fall back on."));
                return false;
            }
            if (DeadCharacters.isDead(id)) {
                sender.sendMessage(TextUtility.INSTANCE.convertToComponent("&c" + id + " is dead already."));
                return false;
            }
            boolean on = args.length >= 3 ? args[2].equalsIgnoreCase("on") || args[2].equalsIgnoreCase("true") : !DeadCharacters.isKillable(id);
            DeadCharacters.setKillable(id, on);
            sender.sendMessage(TextUtility.INSTANCE.convertToComponent(on ? "&cCharacter " + id + " is now Killable." : "&aCharacter " + id + " is no longer Killable."));
            return true;
        }
        Character c = target == null ? null : Character.get(target);
        if (c == null) {
            sender.sendMessage(TextUtility.INSTANCE.convertToComponent("&c" + args[1] + " isn't online playing a character."));
            return false;
        }
        String name = c.getNameUnformatted();
        if (c.isJimmy()) {
            sender.sendMessage(TextUtility.INSTANCE.convertToComponent("&cJimmy can't die: he's always there to fall back on."));
            return false;
        }
        if (sub.equals("kill")) {
            DeadCharacterListener.kill(target, c);
            DeadCharacterListener.toJimmyIfDead(target, 1L);
            sender.sendMessage(TextUtility.INSTANCE.convertToComponent("&4" + name + " &cis now dead (revive cost "
                    + DeadCharacters.get(c.getCharacterUUID()).cost() + ")."));
            return true;
        }
        boolean on = args.length >= 3 ? args[2].equalsIgnoreCase("on") || args[2].equalsIgnoreCase("true")
                : !DeadCharacters.isKillable(c.getCharacterUUID());
        DeadCharacters.setKillable(c.getCharacterUUID(), on);
        sender.sendMessage(TextUtility.INSTANCE.convertToComponent(on
                ? "&c" + name + " is now Killable: if they die, they stay dead until Monica revives them."
                : "&a" + name + " is no longer Killable."));
        return true;
    }

    private static boolean isCharacterId(String s) {
        try {
            java.util.UUID.fromString(s);
            return s.length() == 36;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private boolean usage(CommandSender sender, String usage) {
        sender.sendMessage(TextUtility.INSTANCE.convertToComponent("&4Invalid Usage: " + usage));
        return false;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] args, Location location) {
        if (args.length >= 2 && SUBCOMMANDS.contains(args[0].toLowerCase(Locale.ROOT))) {
            String sub = args[0].toLowerCase(Locale.ROOT), last = args[args.length - 1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            if (sub.equals("revive") && args.length == 2) {
                for (DeadCharacters.Entry e : DeadCharacters.list()) out.add(e.characterId());
            } else if (args.length == 2) {
                for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
            } else if (sub.equals("killable") && args.length == 3) {
                out.addAll(List.of("on", "off"));
            }
            out.removeIf(o -> !o.toLowerCase(Locale.ROOT).startsWith(last));
            return out;
        }
        if (args.length == 1) {
            List<String> playerNames = new ArrayList<>();
            for (String sub : SUBCOMMANDS) if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) playerNames.add(sub);

            for (@NotNull OfflinePlayer player : Bukkit.getOfflinePlayers()) {
                if (player.getName() != null && player.getName().toLowerCase().startsWith(args[0].toLowerCase()) && !player.getName().equals("CMI-Fake-Operator")) playerNames.add(player.getName());
            }

            return playerNames;
        } else {
            return Collections.emptyList(); // or simply "return new ArrayList<>();"
        }
    }
    
}
