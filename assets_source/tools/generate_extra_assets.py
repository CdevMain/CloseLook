"""
Recursos adicionais do Close Look (carimbo, mesas e arquivos em todas as madeiras, quadros 1x2 e 2x4).
Reaproveita as funções de generate_assets.py: cada modelo sai como JSON de runtime e como .bbmodel
editável em assets_source/blockbench.

Uso: python assets_source/tools/generate_extra_assets.py [--only nome1,nome2]
"""
import argparse
import os
import random
import sys

sys.path.insert(0, os.path.dirname(__file__))
import generate_assets as G  # noqa: E402

from PIL import Image  # noqa: E402

DATA = os.path.join(G.ROOT, "src", "main", "resources", "data", "closelook")

WOODS = {
    "oak": (162, 130, 78), "spruce": (114, 84, 48), "birch": (196, 179, 123), "jungle": (160, 115, 80),
    "acacia": (168, 90, 50), "dark_oak": (66, 43, 20), "mangrove": (117, 54, 48), "cherry": (226, 178, 172),
    "bamboo": (194, 173, 80), "crimson": (101, 48, 70), "warped": (43, 104, 99),
}
PLANKS = {w: f"minecraft:{w}_planks" for w in WOODS}


def register_texture(key, fn):
    G.TEXTURES[key] = fn


def save_texture(key):
    path = os.path.join(G.ASSETS, "textures", key + ".png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    G.texture_png(key).save(path)


# ----------------------------------------------------------------------------- carimbo

def tex_stamp_handle(seed=71):
    return G.tex_wood((92, 58, 34), seed, plank_rows=(), grain=0.08)


def tex_stamp_rubber(seed=72):
    rnd = random.Random(seed)
    img = G.new()
    px = img.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = G.shade((150, 42, 36), 1 + rnd.uniform(-0.08, 0.08)) + (255,)
    return img


def tex_stamp_brass(seed=73):
    return G.tex_solid((196, 160, 78), seed, 0.06)


STAMP_DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "translation": [0, 1.5, 0], "scale": [1.1, 1.1, 1.1]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.5, 0.5, 0.5]},
    "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.5, 0.5, 0.5]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 2, 0], "scale": [0.6, 0.6, 0.6]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 2, 0], "scale": [0.6, 0.6, 0.6]},
}


def stamp():
    H, R, B = "item/stamp_handle", "item/stamp_rubber", "item/stamp_brass"
    return [
        G.cube("borracha", (4, 0, 4), (12, 1, 12), R),
        G.cube("base", (3.5, 1, 3.5), (12.5, 3, 12.5), H),
        G.cube("anel", (6.5, 3, 6.5), (9.5, 4, 9.5), B),
        G.cube("cabo", (7, 4, 7), (9, 10, 9), H),
        G.cube("pomo", (6, 10, 6), (10, 13, 10), H),
    ]


def write_stamp(only):
    for k, fn in (("item/stamp_handle", tex_stamp_handle), ("item/stamp_rubber", tex_stamp_rubber),
                  ("item/stamp_brass", tex_stamp_brass)):
        register_texture(k, fn)
        save_texture(k)
    G.emit("item", "stamp", stamp(), "item/stamp_handle", "items", STAMP_DISPLAY, only=only)
    G.write_json(os.path.join(DATA, "recipes", "stamp.json"), {
        "type": "minecraft:crafting_shaped",
        "pattern": ["S", "P", "I"],
        "key": {"S": {"item": "minecraft:stick"}, "P": {"tag": "minecraft:planks"}, "I": {"item": "minecraft:ink_sac"}},
        "result": {"item": "closelook:stamp", "count": 1},
    })


# ----------------------------------------------------------------------------- mesas por madeira

import json  # noqa: E402

ROT_Y = {"north": 0, "east": 90, "south": 180, "west": 270}


def retexture(elements, mapping):
    out = json.loads(json.dumps(elements))
    for e in out:
        for fc in e["faces"].values():
            fc["tex"] = mapping.get(fc["tex"], fc["tex"])
    return out


def loot(block, prop=None):
    cond = [{"condition": "minecraft:survives_explosion"}]
    if prop:
        cond.append({"condition": "minecraft:block_state_property", "block": f"closelook:{block}", "properties": prop})
    G.write_json(os.path.join(DATA, "loot_tables", "blocks", block + ".json"), {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"closelook:{block}"}], "conditions": cond}],
    })


AXE_BLOCKS, PICKAXE_BLOCKS = [], []


def write_desks(only):
    for w, base in WOODS.items():
        seed = sum(map(ord, w))
        tex = {"block/desk_wood": f"block/desk_wood_{w}", "block/desk_wood_side": f"block/desk_wood_side_{w}",
               "block/desk_drawer": f"block/desk_drawer_{w}"}
        register_texture(tex["block/desk_wood"], lambda b=base, sd=seed: G.tex_wood(b, sd))
        register_texture(tex["block/desk_wood_side"], lambda b=base, sd=seed: G.tex_desk_side(b, sd + 1))
        register_texture(tex["block/desk_drawer"], lambda b=base, sd=seed: G.tex_drawer(b, sd + 2))
        for k in tex.values():
            save_texture(k)
        name = f"{w}_investigation_desk"
        main, side = retexture(G.desk_main(), tex), retexture(G.desk_side(), tex)
        G.emit("block", name + "_main", main, tex["block/desk_wood"], "blocks", only=only)
        G.emit("block", name + "_side", side, tex["block/desk_wood"], "blocks", only=only)
        G.emit("item", name, main + G.shift(side, dx=-16), tex["block/desk_wood"], "items", G.WIDE_DISPLAY, only=only)
        bs = {"variants": {}}
        for facing, y in ROT_Y.items():
            for part in ("main", "side"):
                v = {"model": f"closelook:block/{name}_{part}"}
                if y:
                    v["y"] = y
                bs["variants"][f"facing={facing},part={part}"] = v
        G.write_json(os.path.join(G.ASSETS, "blockstates", name + ".json"), bs)
        loot(name, {"part": "main"})
        G.write_json(os.path.join(DATA, "recipes", name + ".json"), {
            "type": "minecraft:crafting_shaped", "category": "misc", "group": "closelook_desk",
            "pattern": ["PBP", "WWW", "S S"],
            "key": {"P": {"item": "minecraft:paper"}, "B": {"item": "minecraft:book"}, "W": {"item": PLANKS[w]},
                    "S": {"item": "minecraft:stick"}},
            "result": {"item": f"closelook:{name}"},
        })
        AXE_BLOCKS.append(f"closelook:{name}")


# ----------------------------------------------------------------------------- arquivos empilháveis

STEEL = (112, 120, 118)


def tex_archive_drawer(base, seed, metal=False):
    """Frente de gaveta: moldura, porta-etiqueta com etiqueta clara e puxador."""
    img = G.tex_solid(G.shade(base, 1.08), seed, 0.04) if metal else G.tex_desk_side(G.shade(base, 1.08), seed)
    px = img.load()
    dark = G.shade(base, 0.55) + (255,)
    for i in range(16):
        px[i, 0] = px[i, 15] = px[0, i] = px[15, i] = dark
    brass = (180, 184, 180) if metal else (196, 160, 78)
    for x in range(4, 12):
        px[x, 3] = brass + (255,)
        px[x, 7] = G.shade(brass, 0.7) + (255,)
    for y in range(3, 8):
        px[4, y] = brass + (255,)
        px[11, y] = G.shade(brass, 0.7) + (255,)
    rnd = random.Random(seed)
    for x in range(5, 11):
        for y in range(4, 7):
            px[x, y] = G.shade((236, 229, 210), 1 + rnd.uniform(-0.03, 0.03)) + (255,)
    for x in range(6, 10):
        px[x, 5] = (90, 84, 76, 255)
        px[x, 11] = brass + (255,)
        px[x, 12] = G.shade(brass, 0.65) + (255,)
    return img


def archive_segment(seg, B, T, D):
    """Arquivo (frente para o norte). single: completo; bottom: rodapé sem tampo; middle: só corpo; top: tampo."""
    has_foot, has_top = seg in ("single", "bottom"), seg in ("single", "top")
    y0, y1 = (1 if has_foot else 0), (15 if has_top else 16)
    els = [G.cube("corpo", (1, y0, 1.5), (15, y1, 15), B, {"up": T, "down": T})]
    if has_top:
        els.append(G.cube("tampo", (0.5, 15, 1), (15.5, 16, 15.5), B, {"up": T, "down": T}))
    if has_foot:
        els.append(G.cube("rodape", (1.5, 0, 2), (14.5, 1, 14.5), B))
    span = y1 - y0
    for i in range(3):
        a = y0 + span * i / 3 + 0.4
        b = y0 + span * (i + 1) / 3 - 0.2
        els.append(G.cube(f"gaveta_{i + 1}", (1.5, round(a, 2), 0.8), (14.5, round(b, 2), 1.5), B, {"north": D},
                          full_uv=["north"]))
    return els


def write_archive(name, tex, only):
    B, T, D = tex
    for seg in ("single", "bottom", "middle", "top"):
        model = name if seg == "single" else f"{name}_{seg}"
        G.emit("block", model, archive_segment(seg, B, T, D), B, "blocks", only=only)
    G.write_json(os.path.join(G.ASSETS, "models", "item", name + ".json"), {"parent": f"closelook:block/{name}"})
    bs = {"variants": {}}
    for facing, y in ROT_Y.items():
        for seg in ("single", "bottom", "middle", "top"):
            v = {"model": f"closelook:block/{name}" + ("" if seg == "single" else f"_{seg}")}
            if y:
                v["y"] = y
            bs["variants"][f"facing={facing},segment={seg}"] = v
    G.write_json(os.path.join(G.ASSETS, "blockstates", name + ".json"), bs)


def write_archives(only):
    # Original (nogueira): texturas já existentes em textures/block/archive_*.
    for k in ("block/archive_body", "block/archive_top", "block/archive_drawer"):
        G.TEXTURES.setdefault(k, lambda k=k: Image.open(os.path.join(G.ASSETS, "textures", k + ".png")).convert("RGBA"))
    write_archive("archive", ("block/archive_body", "block/archive_top", "block/archive_drawer"), only)
    variants = dict(WOODS)
    variants["metal"] = STEEL
    for w, base in variants.items():
        metal = w == "metal"
        seed = sum(map(ord, w)) + 500
        tex = (f"block/archive_body_{w}", f"block/archive_top_{w}", f"block/archive_drawer_{w}")
        register_texture(tex[0], lambda b=base, sd=seed, m=metal: G.tex_solid(b, sd, 0.04) if m else G.tex_desk_side(b, sd))
        register_texture(tex[1], lambda b=base, sd=seed, m=metal: G.tex_solid(G.shade(b, 1.1), sd + 1, 0.03) if m
                         else G.tex_wood(G.shade(b, 1.05), sd + 1))
        register_texture(tex[2], lambda b=base, sd=seed, m=metal: tex_archive_drawer(b, sd + 2, m))
        for k in tex:
            save_texture(k)
        name = f"{w}_archive"
        write_archive(name, tex, only)
        loot(name)
        if metal:
            key = {"I": {"item": "minecraft:iron_ingot"}, "F": {"item": "closelook:archive_folder"},
                   "C": {"item": "minecraft:chest"}}
            pattern = ["III", "FCF", "III"]
            PICKAXE_BLOCKS.append(f"closelook:{name}")
        else:
            key = {"I": {"item": PLANKS[w]}, "F": {"item": "closelook:archive_folder"}, "C": {"item": "minecraft:chest"}}
            pattern = ["III", "FCF", "III"]
            AXE_BLOCKS.append(f"closelook:{name}")
        G.write_json(os.path.join(DATA, "recipes", name + ".json"), {
            "type": "minecraft:crafting_shaped", "category": "misc", "group": "closelook_archive",
            "pattern": pattern, "key": key, "result": {"item": f"closelook:{name}"},
        })


# ----------------------------------------------------------------------------- quadros 1x2 e 2x4

BOARD_SIZES = {
    # nome: (largura, altura, {(col, linha real): nome da parte})
    "1x2": (2, 1, {(0, 0): "bottom_left", (1, 0): "bottom_right"}),
    "2x4": (4, 2, {(0, 0): "bottom_left", (1, 0): "bottom_right", (2, 0): "bottom_3", (3, 0): "bottom_4",
                   (0, 1): "top_left", (1, 1): "top_right", (2, 1): "top_3", (3, 1): "top_4"}),
}


def board_part(col, row, w, h, fill):
    frame = "block/board_frame"
    els = [G.cube("painel", (0, 0, 14.5), (16, 16, 16), frame, {"north": "block/board_cork", "south": "block/board_back"},
                  full_uv=["north", "south"])]
    if col == 0:
        els.append(G.cube("moldura_esq", (14.5, 0, 13.5), (16, 16, 14.5), frame))
    if col == w - 1:
        els.append(G.cube("moldura_dir", (0, 0, 13.5), (1.5, 16, 14.5), frame))
    if row == 0:
        els.append(G.cube("moldura_baixo", (0, 0, 13.5), (16, 1.5, 14.5), frame))
    if row == h - 1:
        els.append(G.cube("moldura_cima", (0, 14.5, 13.5), (16, 16, 14.5), frame))
    partial, extra = G.BOARD_CONTENT[(col % 2, row % 2)]
    if fill in ("partial", "full"):
        els += json.loads(json.dumps(partial))
    if fill == "full":
        els += json.loads(json.dumps(extra))
    return els


def scale_elements(elements, k, c=8.0):
    out = json.loads(json.dumps(elements))
    for e in out:
        e["from"] = [round(c + (v - c) * k, 4) for v in e["from"]]
        e["to"] = [round(c + (v - c) * k, 4) for v in e["to"]]
        if "rotation" in e:
            e["rotation"]["origin"] = [round(c + (v - c) * k, 4) for v in e["rotation"]["origin"]]
    return out


def write_boards(only):
    for size, (w, h, parts) in BOARD_SIZES.items():
        name = f"investigation_board_{size}"
        for (col, row), pname in parts.items():
            for fill in ("empty", "partial", "full"):
                G.emit("block", f"{name}_{pname}_{fill}", board_part(col, row, w, h, fill), "block/board_cork", "blocks",
                       only=only)
        item = []
        for (col, row) in parts:
            item += G.shift(board_part(col, row, w, h, "partial"), dx=-16 * col, dy=16 * row)
        sc = 0.45
        if w > 2:
            # O Minecraft só aceita elementos entre -16 e 32: o 2x4 entra no item em meia escala.
            item = scale_elements(G.shift(item, dx=8 * (w - 1)), 0.5)
            sc = 0.48
        xs = [v for e in item for v in (e["from"][0], e["to"][0])]
        ys = [v for e in item for v in (e["from"][1], e["to"][1])]
        ox, oy = (min(xs) + max(xs)) / 2 - 8, (min(ys) + max(ys)) / 2 - 8  # centro do conjunto
        disp = json.loads(json.dumps(G.BOARD_ITEM_DISPLAY))
        for k in ("gui", "fixed"):
            disp[k]["scale"] = [sc, sc, sc]
            disp[k]["translation"] = [round(ox * sc, 2), round(-oy * sc, 2), 0]
        G.emit("item", name, item, "block/board_cork", "items", disp, only=only)
        bs = {"variants": {}}
        for facing, y in ROT_Y.items():
            for pname in parts.values():
                for fill in ("empty", "partial", "full"):
                    v = {"model": f"closelook:block/{name}_{pname}_{fill}"}
                    if y:
                        v["y"] = y
                    bs["variants"][f"facing={facing},fill={fill},part={pname}"] = v
        G.write_json(os.path.join(G.ASSETS, "blockstates", name + ".json"), bs)
        loot(name, {"part": "bottom_left"})
        AXE_BLOCKS.append(f"closelook:{name}")
    common = {"S": {"item": "minecraft:stick"}, "W": {"tag": "minecraft:planks"}, "P": {"item": "minecraft:paper"},
              "R": {"item": "minecraft:string"}}
    G.write_json(os.path.join(DATA, "recipes", "investigation_board_1x2.json"), {
        "type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["SWS", "PRP"], "key": common,
        "result": {"item": "closelook:investigation_board_1x2"}})
    G.write_json(os.path.join(DATA, "recipes", "investigation_board_2x4.json"), {
        "type": "minecraft:crafting_shapeless", "category": "misc",
        "ingredients": [{"item": "closelook:investigation_board"}, {"item": "closelook:investigation_board"}],
        "result": {"item": "closelook:investigation_board_2x4"}})


# ----------------------------------------------------------------------------- itens planos no Blockbench

def write_flat_item_sources():
    """
    Itens planos (item/generated) também ganham um .bbmodel: uma placa 16x16 com a textura na frente e no verso.
    O JSON de runtime continua sendo item/generated (não é sobrescrito); a fonte serve para editar a textura no
    Blockbench ou transformar o item em 3D e exportar por cima do JSON.
    """
    folder = os.path.join(G.ASSETS, "models", "item")
    for f in sorted(os.listdir(folder)):
        d = json.load(open(os.path.join(folder, f), encoding="utf-8"))
        if d.get("parent") != "minecraft:item/generated":
            continue
        name = f[:-5]
        layer = d.get("textures", {}).get("layer0", "")
        if not layer.startswith("closelook:"):
            continue
        key = layer.split(":", 1)[1]
        G.TEXTURES.setdefault(key, lambda k=key: Image.open(os.path.join(G.ASSETS, "textures", k + ".png")).convert("RGBA"))
        el = G.cube("placa", (0, 0, 7.5), (16, 16, 8.5), key, {"east": None, "west": None, "up": None, "down": None},
                    full_uv=["north", "south"])
        G.write_json(os.path.join(G.BB, "items", name + ".bbmodel"), G.to_bbmodel(name, [el], key, None, "java_block"))
        print("fonte plana", name)


def write_tags():
    G.write_json(os.path.join(G.ROOT, "src", "main", "resources", "data", "minecraft", "tags", "blocks", "mineable",
                              "axe.json"),
                 {"replace": False, "values": ["closelook:investigation_desk", "closelook:investigation_board",
                                               "closelook:archive"] + AXE_BLOCKS})
    if PICKAXE_BLOCKS:
        G.write_json(os.path.join(G.ROOT, "src", "main", "resources", "data", "minecraft", "tags", "blocks", "mineable",
                                  "pickaxe.json"), {"replace": False, "values": PICKAXE_BLOCKS})


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--only", default="")
    only = set(filter(None, ap.parse_args().only.split(","))) or None
    write_stamp(only)
    write_desks(only)
    write_archives(only)
    write_boards(only)
    import recorder_assets
    recorder_assets.write_all(only, loot, PICKAXE_BLOCKS)
    import furniture_assets
    furniture_assets.write_all(only, loot, AXE_BLOCKS, PICKAXE_BLOCKS)
    write_flat_item_sources()
    write_tags()


if __name__ == "__main__":
    main()
