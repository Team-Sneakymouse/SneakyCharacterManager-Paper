package net.sneakycharactermanager.paper.handlers.nametags;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import com.sneakyutils.danger.Danger;
import com.sneakyutils.util.TextUtility;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.sneakycharactermanager.paper.handlers.character.Character;

/**
 * The red name of a character in Danger Mode (Rob, 2026-12-20). Only the character's own name turns red, whatever
 * colour or gradient it has: prefixes, skulls, gender signs, the title and the account line keep their look. A plate
 * that shows some other name is left alone, so red never points out who is behind it.
 *
 * <p>Monica Rupert is never red: that name keeps SneakySDG's pink gradient and powered-up wave (Rob, 2026-12-20).
 * Neither is a Jimmy: he is always in Danger Mode, but he shouldn't look intimidating (Rob, 2026-12-28).
 */
final class DangerName {

    static final TextColor RED = TextColor.color(0xFF1E1E);

    /** Who SneakySDG gives the gradient to (its {@code Monica.is}): this account, or Rob's own Monica character. */
    static final UUID MONICA_ACCOUNT = UUID.fromString("055f6954-d23d-44be-8b6d-cc8b97c0161d");
    static final String MONICA_CHARACTER = "5eec0b3e-926d-4752-b6f5-c9c750d440a0";

    private DangerName() {}

    /** The plain name to draw red on {@code player}'s plate, or null: none worn, not in Danger Mode, a Jimmy, or Monica's. */
    static @Nullable String of(Player player) {
        if (MONICA_ACCOUNT.equals(player.getUniqueId()) || !isOn(player)) return null;
        Character character = Character.get(player);
        if (character == null || character.getName() == null || character.isJimmy()) return null;
        if (MONICA_CHARACTER.equalsIgnoreCase(character.getCharacterUUID())) return null;
        String own = plain(TextUtility.INSTANCE.convertToComponent(character.getName())).strip();
        return own.isEmpty() ? null : own;
    }

    private static boolean isOn(Player player) {
        try {
            return Danger.isOn(player);
        } catch (LinkageError olderSneakyUtils) { // without the Danger gate
            return false;
        }
    }

    /** {@code text} with {@code own} in red where its first line shows it; unchanged when it doesn't. */
    static Component paint(Component text, @Nullable String own) {
        if (own == null || own.isEmpty()) return text;
        String shown = plain(text);
        int lineEnd = shown.indexOf('\n');
        if (lineEnd >= 0) shown = shown.substring(0, lineEnd);
        int start = shown.lastIndexOf(own); // prefixes come before the name
        return start < 0 ? text : paint(text, start, start + own.length(), new int[1]);
    }

    private static Component paint(Component part, int start, int end, int[] offset) {
        String content = part instanceof TextComponent text ? text.content() : "";
        int from = Math.clamp(start - offset[0], 0, content.length());
        int to = Math.clamp(end - offset[0], 0, content.length());
        offset[0] += content.length();

        List<Component> children = new ArrayList<>();
        if (from < to) {
            if (from > 0) children.add(Component.text(content.substring(0, from)));
            children.add(Component.text(content.substring(from, to), RED));
            if (to < content.length()) children.add(Component.text(content.substring(to)));
        }
        for (Component child : part.children()) children.add(paint(child, start, end, offset));
        return from < to ? ((TextComponent) part).content("").children(children) : part.children(children);
    }

    private static String plain(Component component) {
        StringBuilder out = new StringBuilder();
        plain(component, out);
        return out.toString();
    }

    private static void plain(Component component, StringBuilder out) {
        if (component instanceof TextComponent text) out.append(text.content());
        for (Component child : component.children()) plain(child, out);
    }
}
