package net.sneakycharactermanager.paper.handlers.character.menu;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

/**
 * Draws text anywhere on the /char screen through the container title, with the pack's line fonts
 * {@code lom:leaderboards/menu/line_<y>} (made for SneakyLeaderboards by its tools/menu_art; printable ASCII, 8 px
 * tall, glyph top at container y) and their private-use spaces that move the pen. x and y are container GUI px; the
 * pen starts at 8. Every glyph is followed by KERN (-1), which undoes the client's 1 px gap after bitmap glyphs.
 */
public final class MenuText {

    private static final int FIRST_LINE = 5;
    private static final int LAST_LINE = 222;
    private static final int SHIFT_BASE = 0xE110;
    private static final char KERN = '';
    /** Advance of ASCII 32..126 in the line fonts (from SneakyLeaderboards' menu_font.txt). */
    private static final int[] WIDTHS = {
        3, 2, 3, 4, 4, 6, 5, 2, 3, 2, 3, 4, 2, 2, 2, 2, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 2, 2, 4, 4, 4, 4, 6, 5, 5, 5, 5,
        5, 4, 5, 5, 2, 4, 5, 4, 5, 5, 5, 5, 5, 5, 4, 4, 5, 5, 6, 5, 5, 4, 3, 2, 2, 4, 4, 2, 4, 4, 4, 4, 4, 3, 4, 4, 2,
        2, 4, 2, 6, 4, 4, 4, 4, 3, 4, 3, 4, 4, 6, 4, 4, 4, 3, 2, 3, 4
    };

    private Component title = Component.empty();
    private int pen = 8;

    public MenuText text(int x, int y, String text, int color) {
        moveTo(x);
        String clean = clean(text);
        title = title.append(Component.text(kerned(clean)).font(line(y)).color(TextColor.color(color)));
        pen += width(clean);
        return this;
    }

    public MenuText right(int x, int y, String text, int color) {
        return text(x - width(text), y, text, color);
    }

    public MenuText center(int x, int y, String text, int color) {
        return text(x - width(text) / 2, y, text, color);
    }

    public Component build() {
        return title;
    }

    private void moveTo(int x) {
        int delta = x - pen;
        StringBuilder shifts = new StringBuilder();
        for (int bit = 7; bit >= 0; bit--) {
            int step = 1 << bit;
            while (delta >= step) {
                shifts.append((char) (SHIFT_BASE + 8 + bit));
                delta -= step;
            }
            while (delta <= -step) {
                shifts.append((char) (SHIFT_BASE + bit));
                delta += step;
            }
        }
        if (!shifts.isEmpty()) title = title.append(Component.text(shifts.toString()).font(line(FIRST_LINE)));
        pen = x;
    }

    /** Only the fonts' glyphs: printable ASCII; anything else becomes '?'. */
    static String clean(String text) {
        StringBuilder b = new StringBuilder(text.length());
        for (char c : text.toCharArray()) b.append(c >= 32 && c <= 126 ? c : '?');
        return b.toString();
    }

    private static String kerned(String text) {
        StringBuilder b = new StringBuilder(text.length() * 2);
        for (char c : text.toCharArray()) {
            b.append(c);
            if (c != ' ') b.append(KERN);
        }
        return b.toString();
    }

    public static int width(String text) {
        int w = 0;
        for (char c : clean(text).toCharArray()) w += WIDTHS[c - 32];
        return w;
    }

    /** text cut to fit max px, ending in ".." when cut */
    public static String fit(String text, int max) {
        if (width(text) <= max) return text;
        String cut = text;
        while (!cut.isEmpty() && width(cut + "..") > max) cut = cut.substring(0, cut.length() - 1);
        return cut.stripTrailing() + "..";
    }

    private static Key line(int y) {
        return Key.key("lom", "leaderboards/menu/line_" + Math.max(FIRST_LINE, Math.min(LAST_LINE, y)));
    }
}
