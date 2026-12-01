"""Pack art for the /char menu (SneakyCharacterManager), and a mock-up of the whole screen.

    python tools/char_menu/make_art.py <craftengine-resources root> [mockup.png]

Writes into resources/dev/resourcepack/assets/lom of the pack checkout:
  font/charmenu/art.json, textures/font/charmenu/*      the screen art as title glyphs (32 px tiles + the selected frame)
  textures/item/charmenu/{top,panel,highlight}.png   the same art as items (only for plugin builds before the title art)
  textures/item/charmenu/icon/*.png                  16x16 stat / button icons
  models/item/charmenu/*.json, items/charmenu_*.json

Layout (container GUI px, 6-row chest = 176 x 222; must match CharacterSelectionMenu and MenuText):
  y 0..125: title band, character slots rows 0-4 (y 18 + 18r), row 5 = prev (col 1) / page text / next (col 8)
  y 125..222: name band, portrait box (cols 0-2 of the player's rows, y 139/157/175), stat rows (icon col 3, text x 82),
         hotbar (y 197): Play button (cols 0-2) and penny / silver / gold coins drawn in the art (cols 3, 5, 7)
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


def coin(d, x, y, kind):
    """A 16x16 coin icon with its top left at (x, y): flat colours, one pixel size."""
    dark, mid, light = COINS[kind]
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


COINS = {
    "penny": ((122, 66, 28), (184, 115, 51), (232, 170, 104)),
    "silver": ((120, 124, 138), (196, 198, 210), (244, 246, 252)),
    "gold": ((176, 116, 18), (240, 190, 50), (255, 236, 140)),
}

# Real slot positions (top left of the 16x16 item), 6-row chest: chest rows y 18 + 18r, the player's rows 139 + 18i,
# the hotbar 197. A well is drawn one px up and left of its slot.
INV_Y = 139
HOTBAR_Y = 197


def screen():
    """The whole 176 x 222 screen, drawn under everything by the title (font lom:charmenu/art)."""
    im = Image.new("RGBA", (W, 222))
    d = ImageDraw.Draw(im)
    frame(d, W, 222)
    rect(d, 4, 4, W - 5, 15, TITLE_BAND)
    rect(d, 4, 16, W - 5, 16, GOLD_DARK)
    for r in range(5):
        for c in range(9):
            if r or c:  # slot 0: a crest instead of a well
                well(d, 7 + 18 * c, 17 + 18 * r)
    crest(d, 7, 17)
    # row 5: page buttons in slots 46 and 53, a strip for the page text
    well(d, 7 + 18, 107)
    well(d, 7 + 18 * 8, 107)
    rect(d, 46, 110, 135, 121, BG_DARK)
    # the player's inventory part
    rect(d, 4, 125, W - 5, 125, FRAME_LIGHT)   # seam with the chest
    rect(d, 4, 126, W - 5, 136, BAND)          # name band; the client's "Inventory" label (y 128) vanishes in it
    rect(d, 4, 137, W - 5, 137, GOLD_DARK)
    # portrait box over the slots of cols 0-2, rows 6-8 (x 7..60, y 138..191)
    y0 = INV_Y - 1
    rect(d, 6, y0, 61, y0 + 54, FRAME_DARK)
    rect(d, 7, y0 + 1, 60, y0 + 53, (120, 96, 66))
    rect(d, 8, y0 + 2, 59, y0 + 52, (156, 128, 90))
    rect(d, 8, y0 + 44, 59, y0 + 52, (138, 112, 78))  # floor
    # stat rows: icon wells (col 3) and text strips
    for i in range(3):
        y = y0 + 18 * i
        well(d, 61, y)
        rect(d, 80, y + 1, 168, y + 16, BG_DARK)
    rect(d, 5, HOTBAR_Y - 3, W - 6, HOTBAR_Y - 3, FRAME_LIGHT)  # divider above the hotbar
    # Play button over the hotbar's cols 0-2
    y = HOTBAR_Y - 1
    rect(d, 7, y, 60, y + 17, GREEN_DARK)
    rect(d, 8, y + 1, 59, y + 16, GREEN)
    rect(d, 8, y + 1, 59, y + 1, GREEN_LIGHT)
    rect(d, 8, y + 1, 8, y + 16, GREEN_LIGHT)
    # coins in the art (the hotbar row shows in the HUD too, so no coin items there): wells at cols 3, 5, 7
    for c, kind in zip((3, 5, 7), ("penny", "silver", "gold")):
        well(d, 7 + 18 * c, y)
        coin(d, 8 + 18 * c, HOTBAR_Y, kind)
        rect(d, 7 + 18 * c + 18, y + 1, 7 + 18 * c + 34, y + 16, BG_DARK)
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
    "occupation": ([
        "................",
        "...kkkkkkkk.....",
        "..kgggggggggk...",
        "..kgGGGGGGggk...",
        "..kkkkwwkkkkk...",
        "......kwk.......",
        "......kwk.......",
        "......kwk.......",
        "......kwk.......",
        "......kwk.......",
        "......kwk.......",
        "......kwk.......",
        "......kwk.......",
        "......kkk.......",
        "................",
        "................"], {"k": (52, 35, 20), "g": (150, 150, 160), "G": (210, 210, 220), "w": (150, 100, 55)}),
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
    lom = Path(root) / "resources/dev/resourcepack/assets/lom"
    tex = lom / "textures/item/charmenu"
    (tex / "icon").mkdir(parents=True, exist_ok=True)
    big(top()).save(tex / "top.png")
    big(panel()).save(tex / "panel.png")
    big(highlight()).save(tex / "highlight.png")
    for name, (rows, pal) in ICONS.items():
        icon(rows, pal).save(tex / "icon" / f"{name}.png")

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
    # the portrait: the player head special model, 3x in the GUI (placed in the centre slot of the 3x3 box, x 26 y 157).
    # The head special renders off-centre in this client: in game (2026-11-30) translation [0, 9, 0] put the head's
    # centre at container (0, 187), 34 px left and 22 px below the slot centre (34, 165). The GUI translation is in GUI
    # px, applied before rotation and scale, so [34, 31, 0] moves the head onto the slot centre (the box's middle).
    jdump(models / "portrait.json", {
        "parent": "minecraft:block/template_skull",
        "display": {"gui": {"rotation": [30, 45, 0], "translation": [34, 31, 0], "scale": [3, 3, 3]}},
    })
    for name in ICONS:
        jdump(models / "icon" / f"{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"lom:item/charmenu/icon/{name}"}})

    items = lom / "items"
    jdump(items / "charmenu_top.json", {"oversized_in_gui": True, "model": {"type": "minecraft:model", "model": "lom:item/charmenu/top"}})
    jdump(items / "charmenu_panel.json", {"oversized_in_gui": True, "model": {"type": "minecraft:model", "model": "lom:item/charmenu/panel"}})
    jdump(items / "charmenu_portrait.json", {"oversized_in_gui": True, "model": {
        "type": "minecraft:special", "base": "lom:item/charmenu/portrait", "model": {"type": "minecraft:player_head"}}})
    jdump(items / "charmenu_head_selected.json", {"oversized_in_gui": True, "model": {"type": "minecraft:composite", "models": [
        {"type": "minecraft:model", "model": "lom:item/charmenu/highlight"},
        {"type": "minecraft:special", "base": "minecraft:block/template_skull", "model": {"type": "minecraft:player_head"}},
    ]}})
    jdump(items / "charmenu_icon.json", {"model": {
        "type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0,
        "cases": [{"when": n, "model": {"type": "minecraft:model", "model": f"lom:item/charmenu/icon/{n}"}} for n in ICONS],
        "fallback": {"type": "minecraft:empty"}}})


# ---------------------------------------------------------------- title font (must match menu/MenuText.java)
ART_BASE = 0xE200     # screen tiles: code = ART_BASE + row * 6 + col
FRAME_BASE = 0xE240   # selected-slot frame, one code per character row 0..4
TILE = 128            # texels (32 GUI px); the client's font atlas pages are 256 px


def write_font(lom):
    """lom:charmenu/art: the screen cut into 32 px tiles (the title draws them first, so the text and the slot items go
    over them) and the selected-slot frame. Glyph top = container y 13 - ascent (title at y 6, baseline 7)."""
    tex = lom / "textures/font/charmenu"
    tex.mkdir(parents=True, exist_ok=True)
    for old in tex.glob("*.png"):
        old.unlink()
    art = big(screen())
    providers = []
    cols = (art.width + TILE - 1) // TILE
    rows = (art.height + TILE - 1) // TILE
    assert (cols, rows) == (6, 7), (cols, rows)
    for r in range(rows):
        for c in range(cols):
            tile = art.crop((c * TILE, r * TILE, min((c + 1) * TILE, art.width), min((r + 1) * TILE, art.height)))
            assert tile.getchannel("A").getextrema()[0] == 255, "the art must be opaque: MenuText assumes full-width advances"
            name = f"art_{c}_{r}.png"
            tile.save(tex / name)
            providers.append({"type": "bitmap", "file": f"lom:font/charmenu/{name}", "height": tile.height // SCALE,
                              "ascent": 13 - r * TILE // SCALE, "chars": [chr(ART_BASE + r * cols + c)]})
    big(highlight()).save(tex / "frame.png")
    for r in range(5):
        providers.append({"type": "bitmap", "file": "lom:font/charmenu/frame.png", "height": 18,
                          "ascent": 13 - (17 + 18 * r), "chars": [chr(FRAME_BASE + r)]})
    path = lom / "font/charmenu/art.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps({"providers": providers}, ensure_ascii=True, indent=1) + "\n", encoding="utf-8", newline="\n")


# ---------------------------------------------------------------- mock-up

def font_drawer(pack):
    sheet = Image.open(Path(pack) / "resources/dev/resourcepack/assets/lom/textures/font/leaderboards/menu/text.png").convert("RGBA")
    cell = sheet.width // 16
    chars = "!\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~"
    widths = [3, 2, 3, 4, 4, 6, 5, 2, 3, 2, 3, 4, 2, 2, 2, 2, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 2, 2, 4, 4, 4, 4, 6, 5, 5, 5, 5,
              5, 4, 5, 5, 2, 4, 5, 4, 5, 5, 5, 5, 5, 5, 4, 4, 5, 5, 6, 5, 5, 4, 3, 2, 2, 4, 4, 2, 4, 4, 4, 4, 4, 3, 4, 4, 2,
              2, 4, 2, 6, 4, 4, 4, 4, 3, 4, 3, 4, 4, 6, 4, 4, 4, 3, 2, 3, 4]

    def width(s):
        return sum(widths[ord(c) - 32] for c in s)

    def draw(img, x, y, s, color):
        """img is the 4x screen; x, y container px. The sheet is 4 texels per container px."""
        for ch in s:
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


def mockup(pack, out):
    draw0, width = font_drawer(pack)
    texts = []

    def draw(_img, x, y, t, color):
        texts.append((x, y, t, color))
    shot = screen()
    skins = sorted(Path(__file__).resolve().parents[4].joinpath("knowledge/world/reference/npc-skins").glob("*.png"))[:6]
    for i, sk in enumerate(skins):
        x, y = 8 + 18 * (i + 1), 18
        if i == 2:
            shot.alpha_composite(highlight(), (x - 1, y - 1))
        shot.alpha_composite(face(sk), (x, y))
    for i in range(len(skins) + 1, len(skins) + 3):
        shot.alpha_composite(icon(*ICONS["create"]), (8 + 18 * i, 18))
    shot.alpha_composite(icon(*ICONS["next"]), (8 + 18 * 8, 108))
    screen_ = shot
    draw(screen_, 8, 6, "Characters", GOLD)
    draw(screen_, 88 - width("Page 1/2") // 2, 112, "Page 1/2", (59, 38, 20))
    # panel (same positions as CharacterSelectionMenu.title())
    sel = skins[2]
    screen_.alpha_composite(face(sel, 40), (14, 145))
    draw(screen_, 64, 128, "Mr Chapeau", GOLD)
    draw(screen_, 168 - width("he/him"), 128, "he/him", (200, 200, 200))
    rows = [("race", "Race", "Gnome", "the Dapper"), ("occupation", "Occupation", "Haberdasher", "Lv 312"),
            ("playtime", "Played", "12h 34m", "**")]
    for i, (ic, label, value, extra) in enumerate(rows):
        y = INV_Y + 18 * i
        screen_.alpha_composite(icon(*ICONS[ic]), (62, y))
        draw(screen_, 82, y + 1, label, (122, 90, 56))
        draw(screen_, 167 - width(extra), y + 1, extra, (176, 48, 42) if extra == "**" else (122, 90, 56))
        draw(screen_, 82, y + 9, value, (52, 35, 20))
    draw(screen_, 34 - width("PLAY") // 2, HOTBAR_Y + 4, "PLAY", (255, 255, 255))
    for c, n in zip((3, 5, 7), ("37", "4", "1")):
        draw(screen_, 8 + 18 * c + 18, HOTBAR_Y + 5, n, (52, 35, 20))
    out_img = Image.new("RGBA", (W + 16, 222 + 16), (24, 24, 28, 255))
    out_img.alpha_composite(screen_, (8, 8))
    out_img = out_img.resize((out_img.width * 4, out_img.height * 4), Image.NEAREST)
    for x, y, t, color in texts:
        draw0(out_img, x + 8, y + 8, t, color)
    Path(out).parent.mkdir(parents=True, exist_ok=True)
    out_img.save(out)


if __name__ == "__main__":
    write_pack(sys.argv[1])
    if len(sys.argv) > 2:
        mockup(sys.argv[1], sys.argv[2])
