"""Pack art for the card screens behind /char: the race picker and title & pronouns (CharacterOptionsMenu).

    python tools/char_menu/picker_art.py <craftengine-resources root> <SneakyNPCs root>

The window is the wallet's (SneakyNPCs, tools/npc3_art.py), drawn by that script's own functions. The font reads the
wallet's header row and lower half from SneakyNPCs' PNGs in the pack, so only these are drawn here: the plain middle, one
card (plain and current, used for every card) and the page arrows. A new race needs no new art, only its icon
(PICKER_RACES in make_art.py).

Writes font/charmenu/picker.json and textures/font/charmenu/picker/*.png in the plugin's pack folder. Codes and places
must match menu/MenuText.java; the glyph widths it relies on are checked here.
"""
import json
import sys
from pathlib import Path

from PIL import Image, ImageChops

PACK, NPCS = Path(sys.argv[1]), Path(sys.argv[2])
sys.path.insert(0, str(NPCS / "tools"))
import npc3_art as npc3  # noqa: E402

S, W, TOP_H, TILE = npc3.S, npc3.W, npc3.TOP_H, npc3.TILE
PAL = npc3.GOATTOWN
LOM = PACK / "plugins/sneakycharactermanager-paper/resourcepack/assets/lom"
NPC_TEX = PACK / "plugins/sneakynpcs/resourcepack/assets/lom/textures/font/npc3"
HEADER, LOWER = "wallet_coins_top", "bank_bottom"   # npc3_art.py's names for the tiles used as they are

TILE_BASE = 0xE200        # row * 6 + column, 32 px tiles
CARD_BASE = 0xE230        # plain card rows 0-1, then the current card's
ARROW_BASE = 0xE234       # previous, next
CARD_Y = (36, 72)         # the slot row a card's icon is in
CARD_SIZE = (56, 38)      # the glyph, from 2 px left of and above the card's first slot
ARROW_SIZE = 20           # the glyph, from 2 px left of and above its slot
ARROW_Y = 108


def middle():
    """The wallet's window without its rows: header, amount box, and the back button's socket."""
    im = npc3.window(PAL, 29)
    npc3.header(im, PAL)
    npc3.money_box(im, npc3.WALLET_BOX, PAL)
    x, y = npc3.slot_xy(0, 5)
    npc3.socket(im, x, y, PAL)
    npc3.chevron(im, x, y, True, PAL, shaft=True)
    solid = Image.new("RGBA", im.size, PAL["metal"] + (255,))
    solid.alpha_composite(im)
    return npc3.split(solid)[0]


def card(current):
    """A card over 3 x 2 slots: the wallet's button, the current one lit with the rim of its open tab."""
    im = Image.new("RGBA", (CARD_SIZE[0] * S, CARD_SIZE[1] * S))
    box = (1.5, 0.5, 54, 35.5)
    pal = dict(PAL, row_top=(52, 96, 66), row=(30, 62, 44), metal=PAL["metal_light"]) if current else PAL
    npc3.shadow(im, box, 2, blur=6, alpha=120, pal=pal)
    npc3.gradient_fill(im, box, 2, pal["row_top"], pal["row"])
    npc3.metal_ring(im, box, 2, 1.0 if current else 0.6, pal)
    return im


def arrow(left):
    im = Image.new("RGBA", (ARROW_SIZE * S, ARROW_SIZE * S))
    npc3.socket(im, 2, 2, PAL)
    npc3.chevron(im, 2, 2, left, PAL)
    return im


def main():
    tex = LOM / "textures/font/charmenu/picker"
    tex.mkdir(parents=True, exist_ok=True)
    for old in tex.glob("*.png"):
        old.unlink()
    providers = []

    def glyph(file, code, y, height):
        providers.append({"type": "bitmap", "file": f"lom:font/{file}.png", "height": height, "ascent": 13 - y, "chars": [chr(code)]})

    def own(name, im, codes_and_ys, advance):
        assert int(0.5 + im.getbbox()[2] / S) + 1 == advance, f"{name}: MenuText expects an advance of {advance}"
        im.save(tex / f"{name}.png", optimize=True)
        for code, y in codes_and_ys:
            glyph(f"charmenu/picker/{name}", code, y, im.height // S)

    top = middle()
    for col in range(6):
        for row in range(8):
            y, code = row * TILE // S, TILE_BASE + row * 6 + col
            if 1 <= row < 4:
                own(f"middle_{col}_{row}", top.crop((col * TILE, row * TILE, min((col + 1) * TILE, W * S), (row + 1) * TILE)),
                    [(code, y)], 17 if col == 5 else 33)
                continue
            name = f"{HEADER}_{col}_0" if row == 0 else f"{LOWER}_{col}_{row - 4}"
            theirs = Image.open(NPC_TEX / f"{name}.png").convert("RGBA")
            if row == 0:
                mine = top.crop((col * TILE, 0, min((col + 1) * TILE, W * S), TILE))
                assert ImageChops.difference(mine.convert("RGB"), theirs.convert("RGB")).getbbox() is None, f"{name} changed: the middle no longer joins it"
            glyph(f"npc3/{name}", code, y, theirs.height // S)
    for i, current in enumerate((False, True)):
        own("card_current" if current else "card", card(current),
            [(CARD_BASE + 2 * i + r, y - 2) for r, y in enumerate(CARD_Y)], CARD_SIZE[0] + 1)
    for i, name in enumerate(("previous", "next")):
        own(name, arrow(i == 0), [(ARROW_BASE + i, ARROW_Y - 2)], ARROW_SIZE + 1)
    (LOM / "font/charmenu/picker.json").write_text(json.dumps({"providers": providers}, ensure_ascii=True, indent=1) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
