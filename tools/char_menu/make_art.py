"""Pack art for the /char menu (SneakyCharacterManager), and a mock-up of the whole screen.

    python tools/char_menu/make_art.py <craftengine-resources root> [mockup.png]

Writes into resources/dev/resourcepack/assets/lom of the pack checkout:
  textures/item/charmenu/{top,panel,highlight}.png   screen art (container px, drawn 4x so the atlas keeps its mipmaps)
  textures/item/charmenu/icon/*.png                  16x16 stat / button icons
  models/item/charmenu/*.json, items/charmenu_*.json

Layout (container GUI px, 6-row chest = 176 x 222; must match CharacterSelectionMenu):
  top    y 0..125: title band, character slots rows 0-4, row 5 = prev (col 0) / page text / next (col 8)
  panel  y 125..222: name band, portrait box (cols 0-2, rows 6-8), stat rows (icon col 3, text x 81),
         hotbar: Play button (cols 0-2) and penny / silver / gold (cols 3, 5, 7)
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


def top():
    im = Image.new("RGBA", (W, 125))
    d = ImageDraw.Draw(im)
    frame(d, W, 125 + 4)  # the bottom border belongs to the panel
    rect(d, 4, 4, W - 5, 15, TITLE_BAND)
    rect(d, 4, 16, W - 5, 16, GOLD_DARK)
    for r in range(5):
        for c in range(9):
            if r or c:  # slot 0 holds this art itself: a crest instead of a well
                well(d, 7 + 18 * c, 17 + 18 * r)
    crest(d, 7, 17)
    # row 5: slot 45 holds the panel art; page buttons in slots 46 and 53, a strip for the page text
    well(d, 7 + 18, 107)
    well(d, 7 + 18 * 8, 107)
    rect(d, 46, 110, 135, 121, BG_DARK)
    return im


def panel():
    im = Image.new("RGBA", (W, 97))
    d = ImageDraw.Draw(im)
    frame(d, W, 97, top=False)
    rect(d, 4, 0, W - 5, 0, FRAME_LIGHT)      # seam with the chest
    rect(d, 4, 1, W - 5, 13, BAND)            # name band (y 126..138)
    rect(d, 4, 14, W - 5, 14, GOLD_DARK)
    # portrait box: container x 7..60, y 139..192
    rect(d, 6, 14, 61, 68, FRAME_DARK)
    rect(d, 7, 15, 60, 67, (120, 96, 66))
    rect(d, 8, 16, 59, 66, (156, 128, 90))
    rect(d, 8, 58, 59, 66, (138, 112, 78))    # floor
    # stat rows: icon wells (col 3) and text strips
    for i in range(3):
        y = 14 + 18 * i
        well(d, 61, y)
        rect(d, 80, y + 1, 168, y + 16, BG_DARK)
    rect(d, 5, 70, W - 6, 70, FRAME_LIGHT)    # divider above the hotbar
    # Play button: container x 7..60, y 197..214
    y = 72
    rect(d, 7, y, 60, y + 17, GREEN_DARK)
    rect(d, 8, y + 1, 59, y + 16, GREEN)
    rect(d, 8, y + 1, 59, y + 1, GREEN_LIGHT)
    rect(d, 8, y + 1, 8, y + 16, GREEN_LIGHT)
    # coins: wells at cols 3, 5, 7 and amount strips
    for c in (3, 5, 7):
        well(d, 7 + 18 * c, y)
        rect(d, 7 + 18 * c + 18, y + 1, 7 + 18 * c + 34, y + 16, BG_DARK)
    return im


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
    # the portrait: the player head special model, 3x in the GUI (placed in the centre slot of the 3x3 box)
    jdump(models / "portrait.json", {
        "parent": "minecraft:block/template_skull",
        "display": {"gui": {"rotation": [30, 45, 0], "translation": [0, 9, 0], "scale": [3, 3, 3]}},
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
    screen = Image.new("RGBA", (W, 222), (0, 0, 0, 0))
    screen.paste(top(), (0, 0))
    screen.paste(panel(), (0, 125))
    skins = sorted(Path(__file__).resolve().parents[4].joinpath("knowledge/world/reference/npc-skins").glob("*.png"))[:6]
    names = ["Darrius Barringster", "Grumm", "Mr Chapeau", "Rina Tarcial", "Lyra Vinisto", "Pip"]
    for i, sk in enumerate(skins):
        x, y = 8 + 18 * (i + 1), 18
        if i == 2:
            screen.alpha_composite(highlight(), (x - 1, y - 1))
        screen.alpha_composite(face(sk), (x, y))
    for i in range(len(skins) + 1, len(skins) + 3):
        screen.alpha_composite(icon(*ICONS["create"]), (8 + 18 * i, 18))
    screen.alpha_composite(icon(*ICONS["next"]), (8 + 18 * 8, 108))
    draw(screen, 8, 6, "Characters", GOLD)
    draw(screen, 88 - width("Page 1/2") // 2, 112, "Page 1/2", (59, 38, 20))
    # panel
    sel = skins[2]
    screen.alpha_composite(face(sel, 40), (14, 145))
    draw(screen, 64, 128, "Mr Chapeau", GOLD)
    draw(screen, 168 - width("he/him"), 128, "he/him", (200, 200, 200))
    rows = [("race", "Race", "Gnome", "the Dapper"), ("occupation", "Occupation", "Haberdasher", "Lv 312"),
            ("playtime", "Played", "12h 34m", "**")]
    for i, (ic, label, value, extra) in enumerate(rows):
        y = 140 + 18 * i
        screen.alpha_composite(icon(*ICONS[ic]), (62, y))
        draw(screen, 82, y + 1, label, (122, 90, 56))
        draw(screen, 167 - width(extra), y + 1, extra, (150, 60, 40) if extra == "**" else (122, 90, 56))
        draw(screen, 82, y + 9, value, (52, 35, 20))
    draw(screen, 34 - width("PLAY") // 2, 202, "PLAY", (255, 255, 255))
    coin = {"penny": (184, 115, 51), "silver": (200, 200, 210), "gold": (240, 190, 50)}
    for (c, (n, col)) in zip((3, 5, 7), coin.items()):
        x = 8 + 18 * c
        ImageDraw.Draw(screen).ellipse([x + 3, 201, x + 12, 210], fill=col, outline=(60, 40, 20))
        draw(screen, x + 18, 203, {"penny": "37", "silver": "4", "gold": "1"}[n], (52, 35, 20))
    out_img = Image.new("RGBA", (W + 16, 222 + 16), (24, 24, 28, 255))
    out_img.alpha_composite(screen, (8, 8))
    out_img = out_img.resize((out_img.width * 4, out_img.height * 4), Image.NEAREST)
    for x, y, t, color in texts:
        draw0(out_img, x + 8, y + 8, t, color)
    Path(out).parent.mkdir(parents=True, exist_ok=True)
    out_img.save(out)


if __name__ == "__main__":
    write_pack(sys.argv[1])
    if len(sys.argv) > 2:
        mockup(sys.argv[1], sys.argv[2])
