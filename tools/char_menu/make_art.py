"""Pack art for the /char menu (SneakyCharacterManager), and a mock-up of the whole screen.

    python tools/char_menu/make_art.py <craftengine-resources root> [races.png [one.png [cards.png]]]

races.png: every look side by side; one.png: the raceless one alone. cards.png: the preview SneakySocialGames'
tools/urealms-cards/build_panel_card.py draws with three ids (a dragon's two cards, then "back"); without it the card
slots stay empty.

Writes into plugins/sneakycharactermanager-paper/resourcepack/assets/lom of the pack checkout:
  font/charmenu/art.json, textures/font/charmenu/*      the screen art as title glyphs (32 px tiles + the selected frame)
  textures/item/charmenu/{top,panel,highlight}.png   the same art as items (only for plugin builds before the title art)
  textures/item/charmenu/icon/*.png                  16x16 stat / button icons
  models/item/charmenu/*.json, items/charmenu_*.json

Layout (container GUI px, 6-row chest = 176 x 222; must match CharacterSelectionMenu and MenuText):
  y 0..125: title band, character slots rows 0-4 (y 18 + 18r), row 5 = prev (col 1) / page text / next (col 8)
  y 125..222: name band, portrait box (cols 0-1 of the player's rows 6-7), race and title wells (row 8), the wallet row
         (row 6, coin well col 2, text from x 64), two URealms card slots of 3 x 2 slots under it (rows 7-8,
         cols 3-5 and 6-8), hotbar (y 197): Play button (cols 0-2) and the play time strip
The art is drawn by the container title (font lom:charmenu/art), not by items: the client draws the title before the
slots, so item art covered every line of text.
Minecraft style: flat colours, one pixel size, no noise.
"""
import json
import sys

from pathlib import Path

from PIL import Image, ImageDraw

SCALE = 4
W = 176

FRAME_DARK = (52, 35, 20)
FRAME = (90, 61, 36)
FRAME_LIGHT = (128, 92, 56)
BG = (214, 195, 154)
BG_DARK = (190, 168, 124)
WELL = (139, 111, 78)
WELL_DARK = (92, 68, 44)
WELL_LIGHT = (240, 226, 192)
BAND = (64, 64, 64)          # the vanilla "Inventory" label colour: the label vanishes into the name band
TITLE_BAND = (52, 35, 20)
GOLD = (255, 211, 107)
GOLD_DARK = (214, 150, 40)
GREEN = (72, 150, 64)
GREEN_DARK = (34, 84, 30)
GREEN_LIGHT = (128, 200, 98)


def rect(d, x0, y0, x1, y1, c):
    """Filled, inclusive."""
    d.rectangle([x0, y0, x1, y1], fill=c)


def well(d, x, y):
    """An 18x18 slot well whose slot is at (x+1, y+1), vanilla-style shading."""
    rect(d, x, y, x + 17, y + 17, WELL)
    rect(d, x, y, x + 16, y, WELL_DARK)
    rect(d, x, y, x, y + 16, WELL_DARK)
    rect(d, x + 1, y + 17, x + 17, y + 17, WELL_LIGHT)
    rect(d, x + 17, y + 1, x + 17, y + 17, WELL_LIGHT)


def crest(d, x, y):
    """A small gold shield where slot 0's well would be."""
    rect(d, x + 3, y + 2, x + 14, y + 10, GOLD_DARK)
    rect(d, x + 4, y + 3, x + 13, y + 10, GOLD)
    for i in range(5):
        rect(d, x + 3 + i, y + 11 + i, x + 14 - i, y + 11 + i, GOLD_DARK)
        if i < 4:
            rect(d, x + 4 + i, y + 11 + i, x + 13 - i, y + 11 + i, GOLD)
    for i in range(4):  # a diamond
        rect(d, x + 8 - i, y + 4 + i, x + 9 + i, y + 4 + i, FRAME_DARK)
        rect(d, x + 8 - i, y + 11 - i, x + 9 + i, y + 11 - i, FRAME_DARK)


def frame(d, w, h, top=True):
    rect(d, 0, 0, w - 1, h - 1, FRAME)
    rect(d, 0, 0, 0, h - 1, FRAME_DARK)
    rect(d, w - 1, 0, w - 1, h - 1, FRAME_DARK)
    rect(d, 0, h - 1, w - 1, h - 1, FRAME_DARK)
    if top:
        rect(d, 0, 0, w - 1, 0, FRAME_DARK)
    rect(d, 3, 3 if top else 0, w - 4, h - 4, FRAME_LIGHT)
    rect(d, 4, 4 if top else 0, w - 5, h - 5, BG)


def coin(d, x, y):
    """A 16x16 gold coin icon with its top left at (x, y): flat colours, one pixel size."""
    dark, mid, light = COIN
    rows = [
        "................",
        "................",
        "......kkkk......",
        "....kkmmmmkk....",
        "...kmmllllmmk...",
        "...kmlmmmmlmk...",
        "..kmlmmddmmlmk..",
        "..kmlmdmmdmlmk..",
        "..kmlmdmmdmlmk..",
        "..kmlmmddmmlmk..",
        "...kmlmmmmlmk...",
        "...kmmllllmmk...",
        "....kkmmmmkk....",
        "......kkkk......",
        "................",
        "................"]
    pal = {"k": FRAME_DARK, "m": mid, "l": light, "d": dark}
    for j, row in enumerate(rows):
        for i, ch in enumerate(row):
            if ch != ".":
                d.point((x + i, y + j), fill=pal[ch])


COIN = ((176, 116, 18), (240, 190, 50), (255, 236, 140))

# Real slot positions (top left of the 16x16 item), 6-row chest: chest rows y 18 + 18r, the player's rows 139 + 18i,
# the hotbar 197. A well is drawn one px up and left of its slot.
INV_Y = 139
HOTBAR_Y = 197


# ---------------------------------------------------------------- race looks (SneakyHud's HUD textures)
# Must match MenuText.RACES / CharacterSelectionMenu. The bottom panel takes the look of the race's SneakyHud party panel
# (party/panel.png, 9-sliced) and hotbar frame. Believers and lurikeen have no HUD look of their own: the default one.
RACES = ["ageless", "centaur", "dragon", "dwarf", "elf", "fae", "giant", "gnome", "kobold", "ogre", "turtle", "wildborne"]
# Races added after the dead look: they follow it in the font, so the codes before them (and jars already out) stay right.
LATER_RACES = ["mermaid", "devil"]
HUD_TEX = "mythichud/source-pack/assets/mythichud/textures/assets/sneakyhud"
HUD_ROOT = None  # set by write_pack / mockup: the craftengine-resources root


def _hud(race, rel):
    return Image.open(Path(HUD_ROOT) / HUD_TEX / race / rel).convert("RGBA")


def _lum(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def _mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def _common(im, box):
    """The most common opaque colour in box."""
    counts = {}
    for c in im.crop(box).get_flattened_data():
        if c[3] == 255:
            counts[c[:3]] = counts.get(c[:3], 0) + 1
    return max(counts, key=counts.get)


def race_style(race):
    """Colours and source images for one race's panel, from its HUD textures."""
    try:  # a panel drawn for slicing, where the party one has a picture on it (SneakyHud's draw_races.py)
        panel_im = _hud(race, "party/panel_menu.png")
    except FileNotFoundError:
        panel_im = _hud(race, "party/panel.png")
    hot = _hud(race, "hotbar/frame.png")
    page = _common(panel_im, (6, 6, 104, 34))
    edge = panel_im.getpixel((0, 20))[:3]
    accent = _common(hot, (24, 2, 218, 4))          # the hotbar's cell lines
    dark = _lum(page) < 110
    strip = _mix(page, (255, 255, 255), 0.14) if dark else _mix(page, (0, 0, 0), 0.14)
    light_text = _lum(strip) < 120               # ink by the strip the text sits on
    ink = (248, 244, 232) if light_text else (30, 22, 14)
    label = _mix(accent, (255, 255, 255), 0.35) if light_text else _mix(accent, (0, 0, 0), 0.45)
    if abs(_lum(label) - _lum(strip)) < 110:
        label = _mix(ink, strip, 0.25)
    try:
        icon_im = _hud(race, "icon/power.png")
    except FileNotFoundError:
        icon_im = _hud(race, "icon/runepower.png")
    return {"panel": panel_im, "page": page, "edge": edge, "accent": accent, "strip": strip, "ink": ink,
            "label": label, "well": (_mix(edge, (0, 0, 0), 0.2), _mix(page, (0, 0, 0), 0.35), _mix(accent, page, 0.3)),
            "icon": icon_im}


DEFAULT_STYLE = {"panel": None, "page": BG, "edge": FRAME_DARK, "accent": GOLD_DARK, "strip": BG_DARK,
                 "ink": (52, 35, 20), "label": (122, 90, 56), "well": (WELL_DARK, WELL, WELL_LIGHT), "icon": None}


# ---------------------------------------------------------------- the dead look (DeadCharacters)
# A dead character's panel: black and red, with blood marks. Its font codes follow RACES' (look len(RACES) + 1).
DEAD = "dead"
BLOOD_DARK = (92, 0, 0)
BLOOD = (150, 8, 8)
BLOOD_LIGHT = (200, 28, 22)


def dead_panel():
    """A 16 x 16 nine-slice source: black page, blood-red edge."""
    im = Image.new("RGBA", (16, 16), (16, 8, 8, 255))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=(60, 0, 0))
    d.rectangle([1, 1, 14, 14], outline=BLOOD)
    d.rectangle([2, 2, 13, 13], outline=(36, 6, 6))
    return im


def dead_style():
    return {"panel": dead_panel(), "page": (16, 8, 8), "edge": (60, 0, 0), "accent": BLOOD, "strip": (42, 12, 12),
            "ink": (244, 226, 222), "label": (226, 84, 72), "well": ((6, 2, 2), (46, 14, 14), (110, 16, 16)),
            "icon": icon(*ICONS["skull"]), "play": ((40, 0, 0), (112, 6, 6), (170, 30, 26))}


def style(look):
    if look is None:
        return DEFAULT_STYLE
    return dead_style() if look == DEAD else race_style(look)


def splat(d, cx, cy, r, drops):
    """A flat blood splat: a blob of rows round (cx, cy), a highlight, and drops at the given offsets."""
    for dy in range(-r, r + 1):
        half = int((r * r - dy * dy) ** 0.5 + 0.5)
        rect(d, cx - half, cy + dy, cx + half, cy + dy, BLOOD)
    rect(d, cx - r + 1, cy + r - 1, cx + r - 1, cy + r, BLOOD_DARK)
    rect(d, cx - r // 2, cy - r // 2, cx - r // 2 + 1, cy - r // 2, BLOOD_LIGHT)
    for ox, oy, size in drops:
        rect(d, cx + ox, cy + oy, cx + ox + size - 1, cy + oy + size - 1, BLOOD)


def drip(d, x, y, length, w=2):
    """A drip running down from (x, y), with a drop at the end."""
    rect(d, x, y, x + w - 1, y + length, BLOOD)
    rect(d, x + w - 1, y, x + w - 1, y + length, BLOOD_DARK)
    rect(d, x - 1, y + length - 1, x + w, y + length + 2, BLOOD)
    rect(d, x, y + length + 3, x + w - 1, y + length + 3, BLOOD_DARK)


def blood(im):
    """The dead panel's blood marks: drips off the seam and the accent lines, splats in the corners and on the frame.
    Kept off the wallet and played strips' text rows (y 141..150, 199..208 at x 82..167) and off the card slots."""
    d = ImageDraw.Draw(im)
    for x, length in ((14, 5), (30, 9), (47, 3), (72, 7), (118, 4), (151, 8), (165, 3)):
        drip(d, x, 125, length)   # off the seam with the chest, over the name band
    for x, length in ((10, 6), (23, 11), (38, 4), (52, 8)):
        drip(d, x, 138, length)   # down the portrait box and a coin well
    splat(d, 6, 214, 5, ((7, -4, 2), (9, 1, 1), (-1, -8, 2)))
    splat(d, 170, 133, 4, ((-7, 3, 2), (-5, 7, 1)))
    splat(d, 154, 213, 3, ((-6, -2, 1), (5, -4, 2)))
    splat(d, 48, 192, 3, ((5, 1, 1), (-5, 2, 2)))
    for x in (3, 4):
        rect(d, x, 150, x, 172 - 6 * (x - 3), BLOOD)   # a smear down the left frame
    rect(d, W - 4, 176, W - 4, 196, BLOOD)
    rect(d, W - 5, 182, W - 5, 190, BLOOD_DARK)


def blood_top(im):
    """The dead look's marks above the panel: drips off the title band, splats on the frame and between the rows."""
    d = ImageDraw.Draw(im)
    for x, length in ((70, 4), (98, 7), (131, 3), (159, 6)):
        drip(d, x, 16, length)
    splat(d, 169, 8, 4, ((-7, 4, 2), (-4, 7, 1)))
    splat(d, 3, 62, 3, ((3, 6, 1), (1, 9, 2)))
    splat(d, 172, 92, 3, ((-4, 5, 2),))
    splat(d, 140, 117, 2, ((-3, 3, 1),))
    for y0, y1 in ((30, 44), (70, 77)):
        rect(d, 2, y0, 2, y1, BLOOD)


def nine_slice(src, w, h, c=5):
    """src stretched to w x h keeping its c px border; the middle is tiled, not stretched."""
    out = Image.new("RGBA", (w, h))
    sw, sh = src.size
    mid = src.crop((c, c, sw - c, sh - c))
    for y in range(c, h - c, mid.height):
        for x in range(c, w - c, mid.width):
            out.paste(mid, (x, y))
    top, bot = src.crop((c, 0, sw - c, c)), src.crop((c, sh - c, sw - c, sh))
    left, right = src.crop((0, c, c, sh - c)), src.crop((sw - c, c, sw, sh - c))
    for x in range(c, w - c, top.width):
        out.paste(top, (x, 0))
        out.paste(bot, (x, h - c))
    for y in range(c, h - c, left.height):
        out.paste(left, (0, y))
        out.paste(right, (w - c, y))
    out.paste(src.crop((0, 0, c, c)), (0, 0))
    out.paste(src.crop((sw - c, 0, sw, c)), (w - c, 0))
    out.paste(src.crop((0, sh - c, c, sh)), (0, h - c))
    out.paste(src.crop((sw - c, sh - c, sw, sh)), (w - c, h - c))
    return out


def swell(d, x, y, s, cols=1, rows=1):
    """well() in a style's colours, over cols x rows slots."""
    dark, mid, light = s["well"]
    x1, y1 = x + 18 * cols - 1, y + 18 * rows - 1
    rect(d, x, y, x1, y1, mid)
    rect(d, x, y, x1 - 1, y, dark)
    rect(d, x, y, x, y1 - 1, dark)
    rect(d, x + 1, y1, x1, y1, light)
    rect(d, x1, y + 1, x1, y1, light)


# The panel (must match CharacterSelectionMenu.title()/fillPanel()):
#   name band y 126..136; the portrait box over the 2 x 2 slots of cols 0-1, rows 6-7 (x 7..42, y 138..173); under it
#   (row 8) the race well (col 0) and the title & pronouns well (col 1); row 6 right: the wallet, a coin well at col 2
#   and a wide strip (x 62..168) for the amount, the NPC button under the coin (npc_button); hotbar: Play (cols 0-2), play time strip (x 61..168, clock at 62).
WALLET_STRIP = (62, 168)
PLAYED_STRIP = (61, 168)
PORTRAIT_BOX = (7, 138, 42, 173)
# the two URealms card slots, 3 x 2 slots each: their top left corners. The cards are items (menu/UrealmsCards.java),
# SneakySocialGames' lom:horizontal_card_panel: CARD_SIZE px, centred in the slot so its frame shows all around.
CARD_SLOTS = ((61, 156), (115, 156))
CARD_SIZE = (46.4, 32.48)   # 2.9 x (16, 11.2): SCALE in its tools/urealms-cards/build_panel_card.py


def draw_panel(im, s):
    d = ImageDraw.Draw(im)
    if s["panel"] is not None:
        solid = Image.new("RGBA", (W, 97), s["page"] + (255,))
        solid.alpha_composite(nine_slice(s["panel"], W, 97))
        im.paste(solid, (0, 125))
    else:
        rect(d, 4, 125, W - 5, 125, FRAME_LIGHT)   # seam with the chest
    rect(d, 4, 126, W - 5, 136, BAND)          # name band; the client's "Inventory" label (y 128) vanishes in it
    rect(d, 4, 137, W - 5, 137, s["accent"])
    # portrait box: the face fills it (CharacterSelectionMenu puts the head in slot row 6 col 0, the model centres it)
    x0, y0, x1, y1 = PORTRAIT_BOX
    box = _mix(s["page"], (0, 0, 0), 0.25)
    rect(d, x0 - 1, y0 - 1, x1 + 1, y1 + 1, s["well"][0])
    rect(d, x0, y0, x1, y1, box)
    rect(d, x0 + 1, y0 + 1, x1 - 1, y1 - 1, _mix(box, (255, 255, 255), 0.12))
    # row 8 under it: race and title & pronouns
    yr = INV_Y + 36 - 1
    swell(d, 7, yr, s)
    if s["icon"] is not None:
        ic = s["icon"]
        im.alpha_composite(ic, (8 + (16 - ic.width) // 2, yr + 1 + (16 - ic.height) // 2))
    else:
        im.alpha_composite(icon(*ICONS["race"]), (8, yr + 1))
    swell(d, 25, yr, s)
    im.alpha_composite(icon(*ICONS["identity"]), (26, yr + 1))
    # the wallet row (row 6): a coin well and the strip for the amount; under it the two card slots
    y = INV_Y - 1
    swell(d, 43, y, s)
    coin(d, 44, y + 1)
    rect(d, WALLET_STRIP[0], y + 1, WALLET_STRIP[1], y + 16, s["strip"])
    for cx, cy in CARD_SLOTS:
        swell(d, cx, cy, s, 3, 2)
    rect(d, 5, HOTBAR_Y - 3, W - 6, HOTBAR_Y - 3, s["accent"])  # divider above the hotbar
    # Play button over the hotbar's cols 0-2
    y = HOTBAR_Y - 1
    pdark, pmid, plight = s.get("play", (GREEN_DARK, GREEN, GREEN_LIGHT))
    rect(d, 7, y, 60, y + 17, pdark)
    rect(d, 8, y + 1, 59, y + 16, pmid)
    rect(d, 8, y + 1, 59, y + 1, plight)
    rect(d, 8, y + 1, 8, y + 16, plight)
    # play time (art only: the hotbar row shows in the HUD too, so nothing visible may be an item there)
    rect(d, PLAYED_STRIP[0], y + 1, PLAYED_STRIP[1], y + 16, s["strip"])
    im.alpha_composite(icon(*ICONS["playtime"]), (PLAYED_STRIP[0] + 1, HOTBAR_Y))


NPC_WELL = (43, INV_Y + 18 - 1)   # under the coin: the slot of the player's row 7, col 2


def npc_button(s):
    """The NPC button (Rob, 2026-12-23): N P C in blue, red and green in a slot well of look s. A glyph of its own, so
    CharacterSelectionMenu draws it only when the button is there."""
    im = Image.new("RGBA", (18, 18))
    d = ImageDraw.Draw(im)
    swell(d, 0, 0, s)
    rect(d, 1, 4, 16, 13, (22, 18, 28))
    letters = (("#..#", "##.#", "##.#", "#.##", "#.##", "#..#", "#..#", "#..#"),
               ("###.", "#..#", "#..#", "#..#", "###.", "#...", "#...", "#..."),
               (".###", "#...", "#...", "#...", "#...", "#...", "#...", ".###"))
    for i, (rows, c) in enumerate(zip(letters, ((92, 160, 255), (255, 78, 66), (92, 224, 92)))):
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                if ch == "#":
                    im.putpixel((2 + 5 * i + x, 5 + y), c + (255,))
    return im


def screen(race=None):
    """The whole 176 x 222 screen, drawn under everything by the title (font lom:charmenu/art), all of it in one look:
    race (or DEAD) restyles the frame, title band, slot wells, page strip and the bottom panel alike."""
    s = style(race)
    im = Image.new("RGBA", (W, 222))
    if s["panel"] is None:
        d = ImageDraw.Draw(im)
        frame(d, W, 222)
        band, line = TITLE_BAND, GOLD_DARK
    else:
        solid = Image.new("RGBA", (W, 222), s["page"] + (255,))
        solid.alpha_composite(nine_slice(s["panel"], W, 222))
        im.paste(solid, (0, 0))
        d = ImageDraw.Draw(im)
        band, line = _mix(s["edge"], (0, 0, 0), 0.35), s["accent"]
    rect(d, 4, 4, W - 5, 15, band)
    rect(d, 4, 16, W - 5, 16, line)
    for r in range(5):
        for c in range(9):
            if r or c:  # slot 0: a crest instead of a well
                swell(d, 7 + 18 * c, 17 + 18 * r, s)
    crest(d, 7, 17)
    # row 5: page buttons in slots 46 and 53, a strip for the page text
    swell(d, 7 + 18, 107, s)
    swell(d, 7 + 18 * 8, 107, s)
    rect(d, 46, 110, 135, 121, s["strip"])
    draw_panel(im, s)
    if race == DEAD:
        slots = [(x, y, x + 54, y + 36) for x, y in CARD_SLOTS]
        clean = [im.crop(box).tobytes() for box in slots]
        blood(im)
        blood_top(im)
        assert clean == [im.crop(box).tobytes() for box in slots], "blood on a card slot"
    return im


def top():
    """Old item art (slot 0) for plugin builds before the title art; same picture."""
    return screen().crop((0, 0, W, 125))


def panel():
    """Old item art (slot 45) for plugin builds before the title art; same picture."""
    return screen().crop((0, 125, W, 222))


def highlight():
    im = Image.new("RGBA", (18, 18))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 17, 17], outline=GOLD_DARK)
    d.rectangle([1, 1, 16, 16], outline=GOLD)
    for x, y in ((0, 0), (17, 0), (0, 17), (17, 17)):
        im.putpixel((x, y), (0, 0, 0, 0))
    return im


def icon(rows, palette):
    im = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                im.putpixel((x, y), palette[ch] + (255,))
    return im


ICONS = {
    # the dead look's race well: a skull
    "skull": ([
        "................",
        "....kkkkkkkk....",
        "...kwwwwwwwwk...",
        "..kwwwwwwwwwwk..",
        "..kwwwwwwwwwwk..",
        "..kwkkkwwkkkwk..",
        "..kwkrkwwkrkwk..",
        "..kwkkkwwkkkwk..",
        "..kwwwwkkwwwwk..",
        "...kwwwwwwwwk...",
        "....kwkwkwkk....",
        "....kwwwwwwk....",
        ".....kkkkkk.....",
        "................",
        "................",
        "................"], {"k": (30, 6, 6), "w": (226, 218, 204), "r": (200, 20, 20)}),
    "race": ([
        "................",
        ".....kkkkkk.....",
        "....kssssssk....",
        "...kssssssssk...",
        "...ksekssekssk..",
        "...ksssssssssk..",
        "...kssssmmsssk..",
        "....kssssssk....",
        ".....kkssk......",
        "...kkbbkkbbkk...",
        "..kbbbbbbbbbbk..",
        ".kbbbbbbbbbbbbk.",
        ".kbbbbbbbbbbbbk.",
        ".kbbbbbbbbbbbbk.",
        ".kkkkkkkkkkkkkk.",
        "................"], {"k": (52, 35, 20), "s": (230, 180, 140), "e": (40, 40, 60), "m": (170, 90, 80), "b": (70, 110, 170)}),
    "identity": ([
        "................",
        "................",
        "................",
        "....kkkkkkkkkkk.",
        "...kyyyyyyyyyyyk",
        "..kyyyyyyyyyyyyk",
        ".kyykkyywwwwwyyk",
        ".kyk..kyyyyyyyyk",
        ".kyk..kywwwwyyyk",
        ".kyykkyyyyyyyyyk",
        "..kyyyyyyyyyyyyk",
        "...kyyyyyyyyyyyk",
        "....kkkkkkkkkkk.",
        "................",
        "................",
        "................"], {"k": (52, 35, 20), "y": (255, 211, 107), "w": (150, 104, 40)}),
    "gender_masculine": ([
        "................",
        ".........kkkkkk.",
        ".........kbbbbk.",
        "..........kkbbk.",
        ".........kbkbbk.",
        "....kkkkkbbkkbk.",
        "...kbbbbbbk..k..",
        "..kbbkkkkbbk....",
        "..kbk....kbk....",
        "..kbk....kbk....",
        "..kbk....kbk....",
        "..kbbkkkkbbk....",
        "...kbbbbbbk.....",
        "....kkkkkk......",
        "................",
        "................"], {"k": (30, 40, 70), "b": (110, 170, 240)}),
    "gender_feminine": ([
        "................",
        ".....kkkkkk.....",
        "....kppppppk....",
        "...kppkkkkppk...",
        "...kpk....kpk...",
        "...kpk....kpk...",
        "...kpk....kpk...",
        "...kppkkkkppk...",
        "....kppppppk....",
        ".....kkppkk.....",
        "....kkkppkkk....",
        "....kppppppk....",
        "....kkkppkkk....",
        "......kppk......",
        "......kkkk......",
        "................"], {"k": (70, 30, 50), "p": (240, 130, 180)}),
    "gender_nonbinary": ([
        "................",
        "......kkkk......",
        "....kkvvvvkk....",
        "...kvvkkkkvvk...",
        "..kvvk....kvvk..",
        "..kvk......kvk..",
        "..kvk......kvk..",
        "..kvk......kvk..",
        "..kvk......kvk..",
        "..kvvk....kvvk..",
        "...kvvkkkkvvk...",
        "....kkvvvvkk....",
        "......kkkk......",
        "................",
        "................",
        "................"], {"k": (50, 30, 70), "v": (190, 140, 240)}),
    "gender_clear": ([
        "................",
        "................",
        "...kk......kk...",
        "..kggk....kggk..",
        "...kggk..kggk...",
        "....kggkkggk....",
        ".....kggggk.....",
        "......kggk......",
        ".....kggggk.....",
        "....kggkkggk....",
        "...kggk..kggk...",
        "..kggk....kggk..",
        "...kk......kk...",
        "................",
        "................",
        "................"], {"k": (60, 60, 60), "g": (190, 190, 190)}),
    "playtime": ([
        "................",
        ".....kkkkkk.....",
        "...kkwwwwwwkk...",
        "..kwwwwkwwwwwk..",
        "..kwwwwkwwwwwk..",
        ".kwwwwwkwwwwwwk.",
        ".kwwwwwkwwwwwwk.",
        ".kwwwwwkkkkwwwk.",
        ".kwwwwwwwwwwwwk.",
        ".kwwwwwwwwwwwwk.",
        "..kwwwwwwwwwwk..",
        "..kwwwwwwwwwwk..",
        "...kkwwwwwwkk...",
        ".....kkkkkk.....",
        "................",
        "................"], {"k": (52, 35, 20), "w": (245, 235, 205)}),
    "create": ([
        "................",
        "................",
        "......kkkk......",
        "......kggk......",
        "......kggk......",
        "......kggk......",
        "..kkkkkggkkkkk..",
        "..kggggggggggk..",
        "..kggggggggggk..",
        "..kkkkkggkkkkk..",
        "......kggk......",
        "......kggk......",
        "......kggk......",
        "......kkkk......",
        "................",
        "................"], {"k": (34, 84, 30), "g": (110, 200, 90)}),
    "prev": ([
        "................",
        "................",
        "......kk........",
        ".....kgk........",
        "....kggk........",
        "...kgggkkkkkkk..",
        "..kggggggggggk..",
        ".kgggggggggggk..",
        "..kggggggggggk..",
        "...kgggkkkkkkk..",
        "....kggk........",
        ".....kgk........",
        "......kk........",
        "................",
        "................",
        "................"], {"k": (52, 35, 20), "g": GOLD}),
}
ICONS["next"] = ([r[::-1] for r in ICONS["prev"][0]], ICONS["prev"][1])


def _dead_icon():
    """The grid slot of a dead character: DEAD in red, 3 x 6 letters with a dark shadow down-right."""
    glyphs = {"D": ["rr.", "r.r", "r.r", "r.r", "r.r", "rr."], "E": ["rrr", "r..", "rr.", "r..", "r..", "rrr"],
              "A": [".r.", "r.r", "r.r", "rrr", "r.r", "r.r"]}
    grid = [["."] * 16 for _ in range(16)]
    for i, ch in enumerate("DEAD"):
        for y, row in enumerate(glyphs[ch]):
            for x, c in enumerate(row):
                if c == "r":
                    gx, gy = i * 4 + x, 5 + y
                    if grid[gy + 1][gx + 1] == ".":
                        grid[gy + 1][gx + 1] = "k"
                    grid[gy][gx] = "r"
    return (["".join(r) for r in grid], {"r": (214, 22, 22), "k": (40, 0, 0)})


ICONS["dead"] = _dead_icon()

# The race picker's icons (CharacterOptionsMenu.RACES): each race's SneakyHud power icon on a 16 x 16 canvas.
PICKER_RACES = ["elf", "dwarf", "fae", "kobold", "turtle", "mermaid"]


def race_icon(race):
    ic = race_style(race)["icon"]
    if ic.width > 16 or ic.height > 16:
        ic = ic.copy()
        ic.thumbnail((16, 16), Image.NEAREST)
    im = Image.new("RGBA", (16, 16))
    im.alpha_composite(ic, ((16 - ic.width) // 2, (16 - ic.height) // 2))
    return im


def icon_names():
    return list(ICONS) + [f"race_{r}" for r in PICKER_RACES]


def dead_stamp():
    """The DEAD stamp over a dead character's portrait: 36 x 14, one texel per GUI px (plane 16 units at scale 2.25)."""
    red, dark = (206, 18, 18), (130, 0, 0)
    im = Image.new("RGBA", (36, 14))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 35, 13], outline=red)
    d.rectangle([2, 2, 33, 11], outline=dark)
    # letters 6 x 6, strokes 2 px (1 px across the middle), 2 px apart, from x 5, y 4
    def letter(x, ch):
        y = 4
        if ch == "D":
            rect(d, x, y, x + 1, y + 5, red)
            rect(d, x, y, x + 4, y, red)
            rect(d, x, y + 5, x + 4, y + 5, red)
            rect(d, x + 4, y, x + 5, y + 5, red)
            im.putpixel((x + 5, y), (0, 0, 0, 0))
            im.putpixel((x + 5, y + 5), (0, 0, 0, 0))
        elif ch == "E":
            rect(d, x, y, x + 1, y + 5, red)
            rect(d, x, y, x + 5, y, red)
            rect(d, x, y + 2, x + 4, y + 3, red)
            rect(d, x, y + 5, x + 5, y + 5, red)
        elif ch == "A":
            rect(d, x, y + 1, x + 1, y + 5, red)
            rect(d, x + 4, y + 1, x + 5, y + 5, red)
            rect(d, x + 1, y, x + 4, y, red)
            rect(d, x, y + 3, x + 5, y + 3, red)
    for i, ch in enumerate("DEAD"):
        letter(5 + i * 7, ch)
    for x, y in ((1, 9), (34, 3), (16, 13), (25, 0)):   # worn ink: gaps in the border
        im.putpixel((x, y), (0, 0, 0, 0))
    return im


def big(im):
    return im.resize((im.width * SCALE, im.height * SCALE), Image.NEAREST)


def jdump(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


ART_DISPLAY_HIDDEN = {k: {"scale": [0, 0, 0]} for k in ("ground", "fixed", "firstperson_righthand", "thirdperson_righthand", "head")}


def art_model(tex, y0, y1, ty):
    """A flat picture over the whole screen width (SneakyCalendar's board/panel geometry)."""
    return {
        "gui_light": "front",
        "textures": {"particle": tex, "0": tex},
        "elements": [{"from": [-14.0, y0, 8.0], "to": [30.0, y1, 8.0], "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#0"}}}],
        "display": {"gui": {"translation": [72, ty, 0], "scale": [4.0, 4.0, 4.0]}, **ART_DISPLAY_HIDDEN},
    }


def write_pack(root):
    global HUD_ROOT
    HUD_ROOT = root
    lom = Path(root) / "plugins/sneakycharactermanager-paper/resourcepack/assets/lom"
    tex = lom / "textures/item/charmenu"
    (tex / "icon").mkdir(parents=True, exist_ok=True)
    big(top()).save(tex / "top.png")
    big(panel()).save(tex / "panel.png")
    big(highlight()).save(tex / "highlight.png")
    for name, (rows, pal) in ICONS.items():
        icon(rows, pal).save(tex / "icon" / f"{name}.png")
    for race in PICKER_RACES:
        race_icon(race).save(tex / "icon" / f"race_{race}.png")

    big(dead_stamp()).save(tex / "dead_stamp.png")
    write_font(lom)

    models = lom / "models/item/charmenu"
    # top: slot 0 (8,18) -> covers y 0..125; panel: slot 45 (8,108) -> covers y 125..222
    jdump(models / "top.json", art_model("lom:item/charmenu/top", -7.75, 23.5, -36))
    jdump(models / "panel.json", art_model("lom:item/charmenu/panel", -4.0, 20.25, -58))
    jdump(models / "highlight.json", {
        "gui_light": "front",
        "textures": {"particle": "lom:item/charmenu/highlight", "0": "lom:item/charmenu/highlight"},
        "elements": [{"from": [-1, -1, 0], "to": [17, 17, 0], "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#0"}}}],
        "display": {"gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}, **ART_DISPLAY_HIDDEN},
    })
    # the portrait: the player head special model, face on, filling the 2 x 2 portrait box. It sits in the box's top-left
    # slot (row 6 col 0, centre x 16 y 147); the box centre is 9 px right and 9 px down. From the 3/4 view measured in
    # game (2026-12-03): this client's head special has its face on model -Z, upside down, and its centre at model
    # (-0.5, -0.75, -0.5) blocks from the pivot; z 180 turns it upright, y 180 then turns the face to the camera, which
    # puts the centre at screen (-0.5, +0.75) blocks: 16 GUI px per block per unit of scale. Scale 4 makes the face
    # 32 px (8/16 block); translation (+8 * 4 + 9, -12 * 4 - 9) brings the centre onto the box centre.
    jdump(models / "portrait.json", {
        "parent": "minecraft:block/template_skull",
        "display": {"gui": {"rotation": [0, 180, 180], "translation": [41, -57, 0], "scale": [4, 4, 4]}},
    })
    # the DEAD stamp: a flat plane in front of the portrait head, slightly turned (36 x 14 GUI px)
    jdump(models / "dead_stamp.json", {
        "gui_light": "front",
        "textures": {"particle": "lom:item/charmenu/dead_stamp", "0": "lom:item/charmenu/dead_stamp"},
        "elements": [{"from": [0, 4.89, 16], "to": [16, 11.11, 16], "shade": False,
                      "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#0"}}}],
        # same slot as the portrait: the box centre is 9 px right, 9 px down; z in front of the head
        "display": {"gui": {"rotation": [0, 0, 12], "translation": [9, -9, 40], "scale": [2.25, 2.25, 2.25]}, **ART_DISPLAY_HIDDEN},
    })
    for name in icon_names():
        jdump(models / "icon" / f"{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"lom:item/charmenu/icon/{name}"}})

    items = lom / "items"
    jdump(items / "charmenu_top.json", {"oversized_in_gui": True, "model": {"type": "minecraft:model", "model": "lom:item/charmenu/top"}})
    jdump(items / "charmenu_panel.json", {"oversized_in_gui": True, "model": {"type": "minecraft:model", "model": "lom:item/charmenu/panel"}})
    jdump(items / "charmenu_portrait.json", {"oversized_in_gui": True, "model": {
        "type": "minecraft:special", "base": "lom:item/charmenu/portrait", "model": {"type": "minecraft:player_head"}}})
    jdump(items / "charmenu_portrait_dead.json", {"oversized_in_gui": True, "model": {"type": "minecraft:composite", "models": [
        {"type": "minecraft:special", "base": "lom:item/charmenu/portrait", "model": {"type": "minecraft:player_head"}},
        {"type": "minecraft:model", "model": "lom:item/charmenu/dead_stamp"},
    ]}})
    jdump(items / "charmenu_head_selected.json", {"oversized_in_gui": True, "model": {"type": "minecraft:composite", "models": [
        {"type": "minecraft:model", "model": "lom:item/charmenu/highlight"},
        {"type": "minecraft:special", "base": "minecraft:block/template_skull", "model": {"type": "minecraft:player_head"}},
    ]}})
    jdump(items / "charmenu_icon.json", {"model": {
        "type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0,
        "cases": [{"when": n, "model": {"type": "minecraft:model", "model": f"lom:item/charmenu/icon/{n}"}} for n in icon_names()],
        "fallback": {"type": "minecraft:empty"}}})


# ---------------------------------------------------------------- title font (must match menu/MenuText.java)
ART_BASE = 0xE200     # screen tiles: code = ART_BASE + row * 6 + col
FRAME_BASE = 0xE240   # selected-slot frame, one code per character row 0..4
NPC_BASE = 0xE260     # the NPC button, one code per look (the default one first)
TILE = 128            # texels (32 GUI px); the client's font atlas pages are 256 px
RACE_BASE = 0xE300    # per-look screens (all 7 tile rows): code = RACE_BASE + look_index * 0x30 + row * 6 + col
RACE_FIRST_ROW = 0
RACE_STRIDE = 0x30


def _tiles(art):
    cols = (art.width + TILE - 1) // TILE
    rows = (art.height + TILE - 1) // TILE
    assert (cols, rows) == (6, 7), (cols, rows)
    for r in range(rows):
        for c in range(cols):
            tile = art.crop((c * TILE, r * TILE, min((c + 1) * TILE, art.width), min((r + 1) * TILE, art.height)))
            assert tile.getchannel("A").getextrema()[0] == 255, "the art must be opaque: MenuText assumes full-width advances"
            yield r, c, tile


def write_font(lom):
    """lom:charmenu/art: the screen cut into 32 px tiles (the title draws them first, so the text and the slot items go
    over them) and the selected-slot frame. Glyph top = container y 13 - ascent (title at y 6, baseline 7)."""
    tex = lom / "textures/font/charmenu"
    tex.mkdir(parents=True, exist_ok=True)
    for old in tex.glob("*.png"):
        old.unlink()
    providers = []
    for r, c, tile in _tiles(big(screen())):
        name = f"art_{c}_{r}.png"
        tile.save(tex / name)
        providers.append({"type": "bitmap", "file": f"lom:font/charmenu/{name}", "height": tile.height // SCALE,
                          "ascent": 13 - r * TILE // SCALE, "chars": [chr(ART_BASE + r * 6 + c)]})
    for i, race in enumerate(looks()):
        (tex / race).mkdir(exist_ok=True)
        for old in (tex / race).glob("*.png"):
            old.unlink()
        for r, c, tile in _tiles(big(screen(race))):
            if r < RACE_FIRST_ROW:
                continue
            name = f"{race}/art_{c}_{r}.png"
            tile.save(tex / name)
            providers.append({"type": "bitmap", "file": f"lom:font/charmenu/{name}", "height": tile.height // SCALE,
                              "ascent": 13 - r * TILE // SCALE,
                              "chars": [chr(RACE_BASE + i * RACE_STRIDE + (r - RACE_FIRST_ROW) * 6 + c)]})
    big(highlight()).save(tex / "frame.png")
    for r in range(5):
        providers.append({"type": "bitmap", "file": "lom:font/charmenu/frame.png", "height": 18,
                          "ascent": 13 - (17 + 18 * r), "chars": [chr(FRAME_BASE + r)]})
    for i, race in enumerate([None] + looks()):
        name = f"{race}/npc.png" if race else "npc.png"
        big(npc_button(style(race))).save(tex / name)
        providers.append({"type": "bitmap", "file": f"lom:font/charmenu/{name}", "height": 18, "ascent": 13 - NPC_WELL[1],
                          "chars": [chr(NPC_BASE + i)]})
    path = lom / "font/charmenu/art.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps({"providers": providers}, ensure_ascii=True, indent=1) + "\n", encoding="utf-8", newline="\n")
    write_money_fonts(lom)


# ---------------------------------------------------------------- money symbols (must match menu/MenuText.java)
# SneakyEconomy's money symbols, U+ED60 on in this order (its core/Lom.java), and their 8 x 8 PNGs, which its
# tools/money_glyphs.py writes into the pack's plugins/sneakyeconomy folder.
MONEY = ["gold", "silver", "penny", "dragon_coin", "street_cred"]
FIRST_SYMBOL = 0xED60
MONEY_GLYPHS = [8, 7, 6, 8, 8]   # opaque columns of each PNG: MenuText.SYMBOL_GLYPHS
WALLET_LINE = 143                # CharacterSelectionMenu.WALLET_Y: the only line MenuText draws symbols on
MONEY_TEX = "plugins/sneakyeconomy/resourcepack/assets/lom/textures/font/money"


def money_font(y):
    """lom:charmenu/money_<y>: the symbols for text on line y of the line fonts (glyph top at container y, baseline at
    y + 7). Each symbol's bottom row rests on that baseline, as in the default font: top at y - 1."""
    return {"providers": [{"type": "bitmap", "file": f"lom:font/money/{name}.png", "height": 8, "ascent": 13 - (y - 1),
                           "chars": [chr(FIRST_SYMBOL + i)]} for i, name in enumerate(MONEY)]}


def write_money_fonts(lom):
    for i, name in enumerate(MONEY):
        im = Image.open(Path(HUD_ROOT) / MONEY_TEX / f"{name}.png").convert("RGBA")
        assert im.size == (8, 8), (name, im.size)
        assert im.getchannel("A").getbbox()[2] == MONEY_GLYPHS[i], f"{name}: width changed, update MONEY_GLYPHS and MenuText"
    for old in (lom / "font/charmenu").glob("money_*.json"):
        old.unlink()
    path = lom / f"font/charmenu/money_{WALLET_LINE}.json"
    path.write_text(json.dumps(money_font(WALLET_LINE), ensure_ascii=True, indent=1) + "\n", encoding="utf-8", newline="\n")


# ---------------------------------------------------------------- mock-up

def font_drawer(pack):
    sheet = Image.open(Path(pack) / "plugins/sneakyleaderboards/resourcepack/assets/lom/textures/font/leaderboards/menu/text.png").convert("RGBA")
    cell = sheet.width // 16
    chars = "!\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~"
    widths = [3, 2, 3, 4, 4, 6, 5, 2, 3, 2, 3, 4, 2, 2, 2, 2, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 2, 2, 4, 4, 4, 4, 6, 5, 5, 5, 5,
              5, 4, 5, 5, 2, 4, 5, 4, 5, 5, 5, 5, 5, 5, 4, 4, 5, 5, 6, 5, 5, 4, 3, 2, 2, 4, 4, 2, 4, 4, 4, 4, 4, 3, 4, 4, 2,
              2, 4, 2, 6, 4, 4, 4, 4, 3, 4, 3, 4, 4, 6, 4, 4, 4, 3, 2, 3, 4]

    symbols = [big(Image.open(Path(pack) / MONEY_TEX / f"{name}.png").convert("RGBA")) for name in MONEY]

    def symbol(ch):
        i = ord(ch) - FIRST_SYMBOL
        return i if 0 <= i < len(MONEY) else None

    def width(s):
        return sum(MONEY_GLYPHS[symbol(c)] + 2 if symbol(c) is not None else widths[ord(c) - 32] for c in s)

    def draw(img, x, y, s, color):
        """img is the 4x screen; x, y container px. The sheet is 4 texels per container px. A money symbol as MenuText
        draws it: 1 px gap, its own colours with its top 1 px above the text's, the client's 1 px gap."""
        for ch in s:
            if symbol(ch) is not None:
                img.alpha_composite(symbols[symbol(ch)], ((x + 1) * 4, (y - 1) * 4))
                x += MONEY_GLYPHS[symbol(ch)] + 2
                continue
            if ch != " ":
                i = chars.index(ch)
                g = sheet.crop(((i % 16) * cell, (i // 16) * cell, (i % 16 + 1) * cell, (i // 16 + 1) * cell))
                tint = Image.new("RGBA", g.size, color + (255,))
                img.paste(tint, (x * 4, y * 4), g)
            x += widths[ord(ch) - 32]
    return draw, width


def face(skin_path, size=16):
    s = Image.open(skin_path).convert("RGBA")
    f = s.crop((8, 8, 16, 16))
    f.alpha_composite(s.crop((40, 8, 48, 16)))
    return f.resize((size, size), Image.NEAREST)


def looks():
    """Every look but the default one, in font order."""
    return RACES + [DEAD] + LATER_RACES


def _hex(c):
    return "0x%02X%02X%02X" % c


def write_java():
    """menu/MenuRaces.java: the races with a panel look, in font order, and their text colours."""
    rows = [DEFAULT_STYLE] + [style(look) for look in looks()]
    names = ", ".join(f'"{look}"' for look in looks())
    ink = ", ".join(_hex(s["ink"]) for s in rows)
    label = ", ".join(_hex(s["label"]) for s in rows)
    out = Path(__file__).resolve().parents[2] / "paper/src/main/java/net/sneakycharactermanager/paper/handlers/character/menu/MenuRaces.java"
    out.write_text(f"""package net.sneakycharactermanager.paper.handlers.character.menu;

import java.util.List;
import java.util.Locale;

/**
 * GENERATED by tools/char_menu/make_art.py: do not edit. The races whose /char panel takes their SneakyHud look (font
 * lom:charmenu/art, codes MenuText.RACE_BASE + index * 0x30), and the panel's text colours per look (0: no race;
 * {{@link #DEAD}}: a dead character).
 */
public final class MenuRaces {{

    private MenuRaces() {{}}

    private static final String DEAD_LOOK = "dead";
    /**
     * Font order: races (SneakyHud texture folders) and the dead look, which keeps its place, so races added later come
     * after it. Believers have no HUD look: the default one.
     */
    public static final List<String> LOOKS = List.of({names});
    /** A dead character's look (DeadCharacters): black and red with blood. */
    public static final int DEAD = LOOKS.indexOf(DEAD_LOOK) + 1;
    private static final int[] INK = {{{ink}}};
    private static final int[] LABEL = {{{label}}};

    /** 1 + the race's index, or 0 (the default look) for no race or one without a HUD of its own. */
    public static int look(String race) {{
        if (race == null) return 0;
        String r = race.toLowerCase(Locale.ROOT).trim();
        return r.equals(DEAD_LOOK) ? 0 : LOOKS.indexOf(r) + 1;
    }}

    public static int ink(int look) {{
        return INK[look];
    }}

    public static int label(int look) {{
        return LABEL[look];
    }}
}}
""", encoding="utf-8", newline=chr(10))


_G, _S, _P = (chr(FIRST_SYMBOL + i) for i in range(3))
SAMPLE_WALLETS = ["13.1k" + _G, "5" + _G + "20" + _P, "0" + _G, "999" + _G + "49" + _S + "49" + _P, "1.31M" + _G, "37" + _S]


def mockup(pack, out, one=None, cards=None):
    """Every look side by side, with sample text where CharacterSelectionMenu.title() draws it."""
    global HUD_ROOT
    HUD_ROOT = pack
    draw0, width = font_drawer(pack)
    all_looks = [None] + looks()
    skins = sorted(Path(__file__).resolve().parents[4].joinpath("knowledge/world/reference/npc-skins").glob("*.png"))[:6]
    dealt = cards and [Image.open(cards).convert("RGBA").crop((1000 * i, 0, 1000 * i + 1000, 700)) for i in range(3)]
    cols = 5
    sheet_rows = (len(all_looks) + cols - 1) // cols
    big_img = Image.new("RGBA", ((W + 8) * cols * 4 + 32, (222 + 8) * sheet_rows * 4 + 32), (24, 24, 28, 255))
    for n, race in enumerate(all_looks):
        s = style(race)
        texts = []
        shot = screen(race)
        for i, sk in enumerate(skins):
            x, y = 8 + 18 * (i + 1), 18
            if i == 2:
                shot.alpha_composite(highlight(), (x - 1, y - 1))
            shot.alpha_composite(face(sk), (x, y))
        shot.alpha_composite(icon(*ICONS["next"]), (8 + 18 * 8, 108))
        texts.append((8, 6, "Characters", GOLD))
        texts.append((88 - width("Page 1/2") // 2, 112, "Page 1/2", s["ink"]))
        shot.alpha_composite(face(skins[2], 32), (9, 140))
        shot.alpha_composite(npc_button(s), NPC_WELL)
        if race == DEAD:
            st = dead_stamp()
            rot = st.rotate(12, expand=True, resample=Image.NEAREST)
            shot.alpha_composite(rot, (25 - rot.width // 2, 156 - rot.height // 2))
            shot.alpha_composite(icon(*ICONS["dead"]), (8 + 18 * 2, 18))
        texts.append((64, 128, race or "no race", GOLD))
        texts.append((168 - width("he/him"), 128, "he/him", (200, 200, 200)))
        # the wallet row: MoneyText's short form, a different amount per look
        amt = SAMPLE_WALLETS[n % len(SAMPLE_WALLETS)]
        texts.append((64, WALLET_LINE, "Wallet", s["label"]))
        texts.append((167 - width(amt), WALLET_LINE, amt, s["ink"]))
        play = "DEAD" if race == DEAD else "PLAY"
        texts.append((34 - width(play) // 2, HOTBAR_Y + 4, play, (255, 59, 48) if race == DEAD else (255, 255, 255)))
        texts.append((PLAYED_STRIP[0] + 19, HOTBAR_Y + 4, "12h 34m", s["ink"]))
        ox, oy = 16 + (n % cols) * (W + 8) * 4, 16 + (n // cols) * (222 + 8) * 4
        big_img.alpha_composite(big(shot), (ox, oy))
        for i, (x, y) in enumerate(CARD_SLOTS if dealt else ()):
            w, h = (round(v * 4) for v in CARD_SIZE)
            card = dealt[i if race == "dragon" else 2].resize((w, h), Image.BOX)
            big_img.alpha_composite(card, (ox + (x + 27) * 4 - w // 2, oy + (y + 18) * 4 - h // 2))
        for x, y, t, color in texts:
            draw0(big_img, x + ox // 4, y + oy // 4, t, color)
    Path(out).parent.mkdir(parents=True, exist_ok=True)
    big_img.save(out)
    if one:
        big_img.crop((0, 0, (W + 8) * 4, (222 + 8) * 4)).save(one)


if __name__ == "__main__":
    write_pack(sys.argv[1])
    write_java()
    if len(sys.argv) > 2:
        mockup(sys.argv[1], *sys.argv[2:5])
