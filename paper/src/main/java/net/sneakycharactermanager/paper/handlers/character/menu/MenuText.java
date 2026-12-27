package net.sneakycharactermanager.paper.handlers.character.menu;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

/**
 * Draws text anywhere on the /char screen through the container title, with the pack's line fonts
 * {@code lom:leaderboards/menu/line_<y>} (made for SneakyLeaderboards by its tools/menu_art; printable ASCII, 8 px
 * tall, glyph top at container y) and their private-use spaces that move the pen. x and y are container GUI px; the
 * pen starts at 8. Every glyph is followed by KERN (-1), which undoes the client's 1 px gap after bitmap glyphs.
 *
 * The screen art is drawn here too, first, as glyphs of {@code lom:charmenu/art} (tools/char_menu/make_art.py): the
 * client draws the container title before the slots, so items lie over it. Art drawn as items would hide all the text
 * (it did); art in the title sits under both the text and the real items in the slots.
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

    /**
     * SneakyEconomy's money symbols (gold, silver, penny, Dragon Coin, Street Cred), as its MoneyText writes amounts.
     * They are drawn in {@code lom:charmenu/money_<y>} (tools/char_menu/make_art.py), the pack's 8 x 8
     * {@code lom:font/money/*.png} with the glyph's bottom on the line font's baseline; the pack has that font only for
     * the lines make_art.py lists (the wallet row). SYMBOL_GLYPHS are the glyphs' widths (opaque columns), in order.
     */
    private static final char FIRST_SYMBOL = '\uED60';
    private static final int[] SYMBOL_GLYPHS = {8, 7, 6, 8, 8};

    private static final Key ART_FONT = Key.key("lom", "charmenu/art");
    /** The card screens' font (tools/char_menu/picker_art.py), and the wallet's text fonts: the same widths as ours. */
    private static final Key PICKER_FONT = Key.key("lom", "charmenu/picker");
    private static final String OWN_LINES = "leaderboards/menu/line_", WALLET_LINES = "npc3/line_";
    private static final Key NAME_FONT = Key.key("lom", "npc3/name");
    /** Advance of ASCII 32..126 in NAME_FONT (from SneakyNPCs' npc3_font.txt). */
    private static final int[] NAME_WIDTHS = {
        3, 3, 4, 5, 5, 8, 7, 2, 3, 3, 4, 5, 2, 3, 2, 3, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 3, 3, 5, 5, 5, 5, 9, 7, 6, 7, 6,
        6, 6, 7, 6, 2, 5, 7, 6, 7, 6, 7, 6, 7, 7, 6, 6, 6, 6, 9, 6, 6, 6, 3, 3, 3, 5, 6, 3, 5, 6, 5, 5, 5, 4, 5, 5, 2,
        3, 5, 2, 8, 5, 6, 6, 5, 4, 5, 3, 5, 5, 8, 5, 5, 5, 4, 2, 4, 5
    };
    private static final TextColor WHITE = TextColor.color(0xFFFFFF);
    /** The art: 176 x 222 container px cut into 32 px tiles, 6 per row (the last 16 px wide), 7 rows (the last 30 tall). */
    private static final int ART_BASE = 0xE200;
    private static final int TILE = 32;
    private static final int TILE_COLUMNS = 6;
    private static final int TILE_ROWS = 7;
    /** The selected-slot frame (18 x 18), one code per character row 0..4. */
    private static final int FRAME_BASE = 0xE240;
    /** The NPC button, one code per look. */
    private static final int NPC_BASE = 0xE260;
    /** The card screens: window tiles (8 rows), a card per card row (plain, then current), the page arrows. */
    private static final int PICKER_ROWS = 8;
    private static final int CARD_BASE = 0xE230;
    private static final int ARROW_BASE = 0xE234;

    private Component title = Component.empty();
    private int pen = 8;
    private String lines = OWN_LINES;

    public MenuText text(int x, int y, String text, int color) {
        moveTo(x);
        String clean = clean(text);
        int start = 0;
        for (int i = 0; i <= clean.length(); i++) {
            if (i < clean.length() && !isSymbol(clean.charAt(i))) continue;
            if (i > start) {
                String run = clean.substring(start, i);
                title = title.append(Component.text(kerned(run)).font(line(y)).color(TextColor.color(color)));
                pen += width(run);
            }
            if (i < clean.length()) symbol(y, clean.charAt(i));
            start = i + 1;
        }
        return this;
    }

    /**
     * A money symbol: 1 px gap, the glyph in its own colours (white leaves them as they are), and the client's 1 px
     * gap after it, which stays (no KERN).
     */
    private void symbol(int y, char symbol) {
        moveTo(pen + 1);
        title = title.append(Component.text(symbol).font(money(y)).color(WHITE));
        pen += SYMBOL_GLYPHS[symbol - FIRST_SYMBOL] + 1;
    }

    public MenuText right(int x, int y, String text, int color) {
        return text(x - width(text), y, text, color);
    }

    public MenuText center(int x, int y, String text, int color) {
        return text(x - width(text) / 2, y, text, color);
    }

    /** Per-look screens (every tile row, so the top matches the panel): RACE_BASE + (look - 1) * 0x30 + row * 6 + col. */
    private static final int RACE_BASE = 0xE300;
    private static final int RACE_FIRST_ROW = 0;
    private static final int RACE_STRIDE = 0x30;

    /** The whole screen's art, under everything else: call first. */
    public MenuText screen() {
        return screen(0);
    }

    /** The whole screen's art in a race's look ({@link MenuRaces#look}, 0: the default one). */
    public MenuText screen(int look) {
        for (int row = 0; row < TILE_ROWS; row++)
            for (int col = 0; col < TILE_COLUMNS; col++) {
                int code = look > 0 && row >= RACE_FIRST_ROW
                        ? RACE_BASE + (look - 1) * RACE_STRIDE + (row - RACE_FIRST_ROW) * TILE_COLUMNS + col
                        : ART_BASE + row * TILE_COLUMNS + col;
                glyph(col * TILE, (char) code, (col == TILE_COLUMNS - 1 ? 16 : TILE) + 1);
            }
        return this;
    }

    /** The gold frame around chest slot (row 0..4, col 0..8). */
    public MenuText frame(int row, int col) {
        if (row < 0 || row > 4 || col < 0 || col > 8) return this;
        return glyph(7 + 18 * col, (char) (FRAME_BASE + row), 19);
    }

    /** The NPC button (18 x 18) under the wallet's coin, in a look's slot well. */
    public MenuText npc(int look) {
        return glyph(43, (char) (NPC_BASE + look), 19);
    }

    /** The card screens' window, under everything else: call first. The text after it is in the wallet's font. */
    public MenuText picker() {
        lines = WALLET_LINES;
        for (int row = 0; row < PICKER_ROWS; row++)
            for (int col = 0; col < TILE_COLUMNS; col++)
                glyph(PICKER_FONT, col * TILE, (char) (ART_BASE + row * TILE_COLUMNS + col), (col == TILE_COLUMNS - 1 ? 16 : TILE) + 1);
        return this;
    }

    /** A card over 3 x 2 slots: row 0..1, col 0..2. */
    public MenuText card(int row, int col, boolean current) {
        return glyph(PICKER_FONT, 6 + 54 * col, (char) (CARD_BASE + (current ? 2 : 0) + row), 57);
    }

    /** The previous or next page's arrow, over chest slot col of the last row. */
    public MenuText arrow(boolean next, int col) {
        return glyph(PICKER_FONT, 6 + 18 * col, (char) (ARROW_BASE + (next ? 1 : 0)), 21);
    }

    /** A card screen's header, in the wallet's larger font. */
    public MenuText header(int x, String text, int color) {
        moveTo(x);
        String clean = clean(text);
        title = title.append(Component.text(kerned(clean)).font(NAME_FONT).color(TextColor.color(color)));
        for (char c : clean.toCharArray()) pen += NAME_WIDTHS[c - 32];
        return this;
    }

    /** An art glyph with its left edge at x; advance is its width + 1 (the client's gap after bitmap glyphs). */
    private MenuText glyph(int x, char code, int advance) {
        return glyph(ART_FONT, x, code, advance);
    }

    private MenuText glyph(Key font, int x, char code, int advance) {
        moveTo(x);
        title = title.append(Component.text(code).font(font).color(WHITE));
        pen += advance;
        return this;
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

    /** Only the fonts' glyphs: printable ASCII and the money symbols; anything else becomes '?'. */
    static String clean(String text) {
        StringBuilder b = new StringBuilder(text.length());
        for (char c : text.toCharArray()) b.append(c >= 32 && c <= 126 || isSymbol(c) ? c : '?');
        return b.toString();
    }

    private static boolean isSymbol(char c) {
        return c >= FIRST_SYMBOL && c < FIRST_SYMBOL + SYMBOL_GLYPHS.length;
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
        for (char c : clean(text).toCharArray()) w += isSymbol(c) ? SYMBOL_GLYPHS[c - FIRST_SYMBOL] + 2 : WIDTHS[c - 32];
        return w;
    }

    /** text cut to fit max px, ending in ".." when cut */
    public static String fit(String text, int max) {
        if (width(text) <= max) return text;
        String cut = text;
        while (!cut.isEmpty() && width(cut + "..") > max) cut = cut.substring(0, cut.length() - 1);
        return cut.stripTrailing() + "..";
    }

    /**
     * Text at a new height looks blurry until the height is in craftengine-resources {@code plugins/sneakycharactermanager-paper/text-heights.yml}
     * ("Text heights" in its {@code plugins/README.md}).
     */
    private Key line(int y) {
        return Key.key("lom", lines + Math.max(FIRST_LINE, Math.min(LAST_LINE, y)));
    }

    private static Key money(int y) {
        return Key.key("lom", "charmenu/money_" + y);
    }
}
