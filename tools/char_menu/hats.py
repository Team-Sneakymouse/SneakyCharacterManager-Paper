"""Hats on the /char portrait (CharacterPanel.hat, CharacterSelectionMenu.fillPanel).

The portrait item lom:charmenu_portrait is a composite: the player head special model, plus a select on the portrait's
custom_model_data string (the worn hat's item_model id) that picks one small wrapper model per hat. A wrapper is
{"parent": <the hat's model>, "display": {"gui": T}}, where T is the hat's on-head transform folded into the portrait's
gui transform, so the hat sits on the head exactly as it does in the world. No hat (or an unknown one): nothing.

Hats found in the pack (craftengine-resources):
  * item definitions under assets/lom/items/hats/** with a plain model (id lom:hats/...), display from the model JSON
    (and its parents in the pack);
  * CraftEngine items equippable in the head slot (data.equippable.slot: head) whose model is a blueprint (display from
    the .bbmodel) or a model JSON in the pack.

The maths (Minecraft 1.21.4+ client):
  item rendering:  display.apply (translate t/16, rotate XYZ euler, scale), then translate(-0.5, -0.5, -0.5)
  head slot item:  head part, translate(0, -0.25, 0), rotY 180, scale(0.625, -0.625, -0.625)   (CustomHeadLayer)
  skull special:   the head part's own space, as measured in game (see SKULL)
Both are in the head part's space, so hat model space -> skull item space is X = SKULL * HeadSlot, and the
wrapper's gui transform is G = Portrait * T(-0.5) * X * T(0.5).
"""
import json
import math
import re
from pathlib import Path

import numpy as np

# must match make_art.py's portrait.json
PORTRAIT_GUI = {"rotation": [30, 225, 180], "translation": [0, -14, 0], "scale": [3, 3, 3]}


# ---------------------------------------------------------------- matrices
def T(x, y, z):
    m = np.eye(4)
    m[:3, 3] = (x, y, z)
    return m


def S(x, y, z):
    return np.diag([x, y, z, 1.0])


def RX(deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    m = np.eye(4)
    m[1:3, 1:3] = [[c, -s], [s, c]]
    return m


def RY(deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    m = np.eye(4)
    m[0, 0], m[0, 2], m[2, 0], m[2, 2] = c, s, -s, c
    return m


def RZ(deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    m = np.eye(4)
    m[0:2, 0:2] = [[c, -s], [s, c]]
    return m


def display_matrix(d):
    """A model's display transform for one context (JOML rotationXYZ: R = Rx Ry Rz)."""
    d = d or {}
    t = [v / 16 for v in d.get("translation", [0, 0, 0])]
    r = d.get("rotation", [0, 0, 0])
    s = d.get("scale", [1, 1, 1])
    return T(*t) @ RX(r[0]) @ RY(r[1]) @ RZ(r[2]) @ S(*s)


HEAD_SLOT = T(0, -0.25, 0) @ RY(180) @ S(0.625, -0.625, -0.625)      # head part space <- head-slot item space
# skull item space <- head part space. Not SkullBlockRenderer's translate(0.5, 0, 0.5) / scale(-1, -1, 1): in game
# (2026-11-30 .. 12-03, make_art.py portrait notes) the portrait's head centre sat at model (-0.5, -0.75, -0.5) from the
# pivot, upside down at [30, 225, 0] and face first at 225 (back first at 45). That is the head part's own space: head
# cube x/z -4..4 px, y -8..0 px (y down), face on -z.
SKULL = np.eye(4)
CENTRE = T(-0.5, -0.5, -0.5)


def hat_matrix(head_display):
    """Skull item space <- hat model space (block units, 0..1 = 0..16 px)."""
    return SKULL @ HEAD_SLOT @ display_matrix(head_display) @ CENTRE


def wrapper_gui(head_display):
    """The wrapper's gui display {rotation, translation, scale} (or None if Minecraft couldn't represent it)."""
    g = display_matrix(PORTRAIT_GUI) @ CENTRE @ hat_matrix(head_display) @ np.linalg.inv(CENTRE)
    m3 = g[:3, :3]
    hs = np.array((head_display or {}).get("scale", [1, 1, 1]), dtype=float)
    if np.any(hs == 0):
        return None
    k = abs(np.linalg.det(m3) / np.prod(hs)) ** (1 / 3)      # the uniform part (portrait 3 x head slot 0.625)
    scale = hs * k
    r = m3 @ np.diag(1 / scale)
    if abs(np.linalg.det(r) - 1) > 1e-6 or not np.allclose(r @ r.T, np.eye(3), atol=1e-6):
        return None                                            # rotated non-uniform scale: not a T R S
    sb = max(-1.0, min(1.0, r[0, 2]))
    by = math.degrees(math.asin(sb))
    if abs(sb) > 1 - 1e-9:      # gimbal lock (y +-90): put it all in x
        bz = 0.0
        bx = math.degrees(math.atan2(r[1, 0] / sb, r[1, 1]))
    else:
        bx = math.degrees(math.atan2(-r[1, 2], r[2, 2]))
        bz = math.degrees(math.atan2(-r[0, 1], r[0, 0]))
    t = g[:3, 3] * 16
    out = {"rotation": [float(round(v, 4)) for v in (bx, by, bz)], "translation": [float(round(v, 4)) for v in t],
           "scale": [float(round(v, 5)) for v in scale]}
    # Minecraft clamps translation to +-80 and scale to +-4
    if any(abs(v) > 80 for v in out["translation"]) or any(abs(v) > 4 for v in out["scale"]):
        return None
    check = display_matrix(out)
    if not np.allclose(check, g, atol=1e-3):
        return None
    return out


# ---------------------------------------------------------------- finding hats
def _modules(root):
    return sorted(p for p in (Path(root) / "resources").iterdir() if p.is_dir())


def _model_file(root, ref):
    ns, _, path = ref.partition(":") if ":" in ref else ("minecraft", "", ref)
    for m in _modules(root):
        f = m / "resourcepack/assets" / ns / "models" / (path + ".json")
        if f.exists():
            return f
    return None


def _model_display(root, ref, depth=0):
    """display.head of a model JSON in the pack, following parents; (found, display, json)."""
    f = _model_file(root, ref)
    if f is None or depth > 8:
        return False, None, None
    d = json.loads(f.read_text(encoding="utf-8"))
    head = (d.get("display") or {}).get("head")
    if head is not None:
        return True, head, d
    if d.get("parent"):
        found, head, _ = _model_display(root, d["parent"], depth + 1)
        return True, head, d
    return True, None, d


def _blueprints(root):
    out = {}
    for m in _modules(root):
        for f in (m / "blueprint").rglob("*.bbmodel") if (m / "blueprint").exists() else []:
            rel = f.relative_to(m / "blueprint").with_suffix("").as_posix()
            out.setdefault(rel, f)
            out.setdefault(f.stem, f)
    return out


def find(root):
    """[(item_model id, model ref, head display, source file)] for every hat found, one per id."""
    import yaml
    hats = {}
    skipped = []
    for m in _modules(root):
        items = m / "resourcepack/assets/lom/items/hats"
        if not items.exists():
            continue
        for f in sorted(items.rglob("*.json")):
            d = json.loads(f.read_text(encoding="utf-8"))
            model = d.get("model") or {}
            hid = "lom:hats/" + f.relative_to(items).with_suffix("").as_posix()
            if model.get("type", "").replace("minecraft:", "") != "model":
                skipped.append((hid, "not a plain model"))
                continue
            found, head, _ = _model_display(root, model["model"])
            if not found:
                skipped.append((hid, "model not in the pack"))
                continue
            hats.setdefault(hid, (hid, model["model"], head, _model_file(root, model["model"])))
    blueprints = _blueprints(root)
    for m in _modules(root):
        conf = m / "configuration"
        if not conf.exists():
            continue
        for f in sorted(conf.rglob("*.yml")):
            try:
                d = yaml.safe_load(f.read_text(encoding="utf-8"))
            except Exception:
                continue
            if not isinstance(d, dict) or not isinstance(d.get("items"), dict):
                continue
            for hid, item in d["items"].items():
                if not isinstance(item, dict):
                    continue
                eq = (item.get("data") or {}).get("equippable")
                if not isinstance(eq, dict) or eq.get("slot") != "head":
                    continue
                model = item.get("model")
                if not isinstance(model, dict) or not model.get("path"):
                    skipped.append((hid, "no model path"))
                    continue
                if model.get("blueprint"):
                    bb = blueprints.get(str(model["blueprint"]))
                    if bb is None:
                        skipped.append((hid, "blueprint not found"))
                        continue
                    head = (json.loads(bb.read_text(encoding="utf-8")).get("display") or {}).get("head")
                    hats.setdefault(hid, (hid, model["path"], head, bb))
                else:
                    found, head, _ = _model_display(root, model["path"])
                    if not found:
                        skipped.append((hid, "model not in the pack"))
                        continue
                    hats.setdefault(hid, (hid, model["path"], head, _model_file(root, model["path"])))
    return list(hats.values()), skipped


def wrapper_name(hid):
    return re.sub(r"[^a-z0-9_]", "_", hid.lower().replace(":", "__").replace("/", "__"))


def write(root, lom, jdump, portrait_base):
    """Writes the wrappers and the composite portrait item definition. Returns (covered, skipped)."""
    hats, skipped = find(root)
    models = lom / "models/item/charmenu/hat"
    if models.exists():
        for old in models.glob("*.json"):
            old.unlink()
    cases = []
    for hid, ref, head, _ in sorted(hats):
        gui = wrapper_gui(head)
        if gui is None:
            skipped.append((hid, "transform not representable"))
            continue
        name = wrapper_name(hid)
        jdump(models / f"{name}.json", {"parent": ref, "display": {"gui": gui}})
        cases.append({"when": hid, "model": {"type": "minecraft:model", "model": f"lom:item/charmenu/hat/{name}"}})
    jdump(lom / "items/charmenu_portrait.json", {"oversized_in_gui": True, "model": {"type": "minecraft:composite", "models": [
        {"type": "minecraft:special", "base": portrait_base, "model": {"type": "minecraft:player_head"}},
        {"type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0, "cases": cases,
         "fallback": {"type": "minecraft:empty"}},
    ]}})
    return len(cases), skipped
