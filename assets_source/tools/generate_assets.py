"""
Gerador inicial dos recursos visuais do Close Look.

Produz, a partir das mesmas definições de cubos:
  * texturas PNG próprias (src/main/resources/assets/closelook/textures/...)
  * modelos JSON de runtime (models/block, models/item) e blockstates
  * fontes editáveis Blockbench (.bbmodel) em assets_source/blockbench/...

Uso:  python assets_source/tools/generate_assets.py [--textures] [--models]
Sem argumentos gera tudo. ATENÇÃO: depois que um modelo for editado no Blockbench,
exporte-o pelo Blockbench (File > Export > Java Block/Item) e não rode este script
para aquele modelo de novo, ou as edições serão sobrescritas. Use --only nome1,nome2
para regenerar apenas modelos específicos.
"""
import argparse
import base64
import io
import json
import os
import random
import uuid

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "closelook")
BB = os.path.join(ROOT, "assets_source", "blockbench")
NS = "closelook"


# ----------------------------------------------------------------------------- texturas

def clamp(v):
    return max(0, min(255, int(v)))


def shade(rgb, f):
    return tuple(clamp(c * f) for c in rgb)


def new(size=16, color=(0, 0, 0, 0)):
    return Image.new("RGBA", (size, size), color)


def tex_wood(base, seed, plank_rows=(0, 4, 8, 12), grain=0.10):
    rnd = random.Random(seed)
    img = new()
    px = img.load()
    for y in range(16):
        row_f = 1.0 + rnd.uniform(-0.06, 0.06) if y in plank_rows else None
        for x in range(16):
            f = 1.0 + rnd.uniform(-grain, grain)
            if (x + y * 3) % 7 == 0:
                f -= 0.08
            c = shade(base, f)
            px[x, y] = c + (255,)
        if y in plank_rows:
            for x in range(16):
                px[x, y] = shade(base, 0.72) + (255,)
    return img


def tex_desk_side(base, seed):
    rnd = random.Random(seed)
    img = new()
    px = img.load()
    for y in range(16):
        for x in range(16):
            f = 0.88 + rnd.uniform(-0.06, 0.06)
            if x % 5 == 0:
                f -= 0.07
            px[x, y] = shade(base, f) + (255,)
    for x in range(16):
        px[x, 0] = shade(base, 1.08) + (255,)
        px[x, 15] = shade(base, 0.65) + (255,)
    return img


def tex_drawer(base, seed):
    img = tex_desk_side(base, seed)
    px = img.load()
    brass = (196, 160, 78)
    for y in (0, 7, 8, 15):
        for x in range(16):
            px[x, y] = shade(base, 0.6) + (255,)
    for x in (0, 15):
        for y in range(16):
            px[x, y] = shade(base, 0.6) + (255,)
    for cy in (3, 11):
        for x in range(6, 10):
            px[x, cy] = brass + (255,)
            px[x, cy + 1] = shade(brass, 0.75) + (255,)
    return img


def tex_leather(seed):
    rnd = random.Random(seed)
    base = (46, 84, 62)
    img = new()
    px = img.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = shade(base, 1 + rnd.uniform(-0.08, 0.08)) + (255,)
    gold = (170, 140, 70)
    for i in range(16):
        px[i, 1] = gold + (255,)
        px[i, 14] = gold + (255,)
    return img


def tex_cork(seed):
    rnd = random.Random(seed)
    img = new()
    px = img.load()
    base = (176, 132, 86)
    for y in range(16):
        for x in range(16):
            f = 1 + rnd.uniform(-0.12, 0.12)
            if rnd.random() < 0.18:
                f -= 0.22
            if rnd.random() < 0.07:
                f += 0.18
            px[x, y] = shade(base, f) + (255,)
    return img


def tex_paper(seed, base=(236, 229, 210), lines=True, ink=(70, 66, 60)):
    rnd = random.Random(seed)
    img = new()
    px = img.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = shade(base, 1 + rnd.uniform(-0.025, 0.025)) + (255,)
    if lines:
        for y in range(3, 15, 2):
            end = rnd.randint(8, 14)
            for x in range(2, end):
                if rnd.random() < 0.85:
                    px[x, y] = ink + (255,)
        for x in range(2, 9):
            px[x, 1] = shade(ink, 0.6) + (255,)
    for x in range(16):
        px[x, 15] = shade(base, 0.86) + (255,)
    for y in range(16):
        px[15, y] = shade(base, 0.9) + (255,)
    return img


def tex_note(seed):
    return tex_paper(seed, base=(238, 214, 104), lines=True, ink=(92, 78, 40))


def tex_photo(seed):
    rnd = random.Random(seed)
    img = new()
    px = img.load()
    border = (240, 238, 232)
    for y in range(16):
        for x in range(16):
            px[x, y] = border + (255,)
    for y in range(2, 11):
        for x in range(2, 14):
            sky = y < 6
            base = (96, 118, 132) if sky else (62, 70, 58)
            px[x, y] = shade(base, 1 + rnd.uniform(-0.1, 0.1)) + (255,)
    for y in range(5, 10):
        for x in range(7, 10):
            px[x, y] = (34, 30, 30, 255)
    px[8, 4] = (34, 30, 30, 255)
    for x in range(16):
        px[x, 15] = shade(border, 0.85) + (255,)
    return img


def tex_solid(rgb, seed, var=0.05):
    rnd = random.Random(seed)
    img = new()
    px = img.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = shade(rgb, 1 + rnd.uniform(-var, var)) + (255,)
    return img


def tex_folder(seed):
    img = tex_solid((176, 140, 92), seed, 0.04)
    px = img.load()
    for x in range(16):
        px[x, 0] = (140, 108, 68, 255)
    for x in range(3, 9):
        px[x, 6] = (90, 70, 46, 255)
    for x in range(3, 12):
        px[x, 8] = (90, 70, 46, 255)
    return img


def tex_recorder_front(seed):
    rnd = random.Random(seed)
    img = new()
    px = img.load()
    body = (52, 54, 58)
    for y in range(16):
        for x in range(16):
            px[x, y] = shade(body, 1 + rnd.uniform(-0.05, 0.05)) + (255,)
    # janela da fita
    for y in range(3, 9):
        for x in range(2, 14):
            px[x, y] = (24, 24, 26, 255)
    for cx in (5, 10):
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                px[cx + dx, 6 + dy] = (210, 205, 190, 255)
        px[cx, 6] = (60, 60, 60, 255)
    for x in range(6, 10):
        px[x, 7] = (120, 84, 50, 255)
    # grade do microfone
    for y in range(11, 15):
        for x in range(3, 13):
            if (x + y) % 2 == 0:
                px[x, y] = (30, 30, 32, 255)
    px[13, 12] = (200, 40, 36, 255)
    return img


def tex_recorder_body(seed):
    img = tex_solid((58, 60, 64), seed, 0.05)
    px = img.load()
    for x in range(16):
        px[x, 0] = (80, 82, 88, 255)
        px[x, 15] = (36, 36, 40, 255)
    return img


def tex_recorder_buttons(seed):
    img = tex_solid((70, 72, 76), seed, 0.04)
    px = img.load()
    colors = [(190, 186, 176), (190, 186, 176), (200, 46, 40), (190, 186, 176)]
    for i, c in enumerate(colors):
        for y in range(2, 14):
            for x in range(i * 4, i * 4 + 3):
                px[x, y] = shade(c, 1.0 if y < 12 else 0.7) + (255,)
    return img


def tex_pin(seed):
    return tex_solid((196, 40, 34), seed, 0.08)


def tex_string(seed):
    return tex_solid((168, 30, 28), seed, 0.06)


WALNUT = (92, 62, 40)
OAK_LIGHT = (164, 124, 78)

TEXTURES = {
    "block/desk_wood": lambda: tex_wood(WALNUT, 11),
    "block/desk_wood_side": lambda: tex_desk_side(WALNUT, 12),
    "block/desk_drawer": lambda: tex_drawer(WALNUT, 13),
    "block/desk_leather": lambda: tex_leather(14),
    "block/board_cork": lambda: tex_cork(21),
    "block/board_frame": lambda: tex_desk_side(OAK_LIGHT, 22),
    "block/board_back": lambda: tex_solid((96, 74, 52), 23, 0.06),
    "block/paper_document": lambda: tex_paper(31),
    "block/paper_note": lambda: tex_note(32),
    "block/paper_photo": lambda: tex_photo(33),
    "block/folder_kraft": lambda: tex_folder(34),
    "block/board_pin": lambda: tex_pin(35),
    "block/board_string": lambda: tex_string(36),
    "item/recorder_front": lambda: tex_recorder_front(41),
    "item/recorder_body": lambda: tex_recorder_body(42),
    "item/recorder_buttons": lambda: tex_recorder_buttons(43),
}

_texture_cache = {}


def texture_png(key):
    if key not in _texture_cache:
        _texture_cache[key] = TEXTURES[key]()
    return _texture_cache[key]


def write_textures():
    for key in TEXTURES:
        path = os.path.join(ASSETS, "textures", key + ".png")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        texture_png(key).save(path)
        print("textura", key)


# ----------------------------------------------------------------------------- modelos

def auto_uv(face, f, t):
    c = lambda v: max(0.0, min(16.0, v))
    x1, y1, z1 = map(c, f)
    x2, y2, z2 = map(c, t)
    uv = {
        "north": [16 - x2, 16 - y2, 16 - x1, 16 - y1],
        "south": [x1, 16 - y2, x2, 16 - y1],
        "east": [16 - z2, 16 - y2, 16 - z1, 16 - y1],
        "west": [z1, 16 - y2, z2, 16 - y1],
        "up": [x1, z1, x2, z2],
        "down": [x1, 16 - z2, x2, 16 - z1],
    }[face]
    return [round(v, 3) for v in uv]


FACES = ["north", "east", "south", "west", "up", "down"]


def cube(name, f, t, tex, faces=None, rot=None, full_uv=None):
    """tex: textura padrão; faces: {face: textura}; full_uv: faces que usam a textura inteira (0..16)."""
    faces = faces or {}
    full_uv = full_uv or []
    out = {"name": name, "from": list(f), "to": list(t), "faces": {}}
    for face in FACES:
        tk = faces.get(face, tex)
        if tk is None:
            continue
        uv = [0, 0, 16, 16] if face in full_uv else auto_uv(face, f, t)
        out["faces"][face] = {"tex": tk, "uv": uv}
    if rot:
        out["rotation"] = rot
    return out


def shift(elements, dx=0, dy=0, dz=0):
    res = []
    for e in elements:
        e2 = json.loads(json.dumps(e))
        e2["from"] = [e["from"][0] + dx, e["from"][1] + dy, e["from"][2] + dz]
        e2["to"] = [e["to"][0] + dx, e["to"][1] + dy, e["to"][2] + dz]
        if "rotation" in e2:
            o = e2["rotation"]["origin"]
            e2["rotation"]["origin"] = [o[0] + dx, o[1] + dy, o[2] + dz]
        res.append(e2)
    return res


def rot(axis, angle, origin):
    return {"axis": axis, "angle": angle, "origin": list(origin)}


# --- mesa de investigação (frente para o norte; MAIN fica à esquerda de quem olha = lado x alto)

def desk_main():
    W, S, D = "block/desk_wood", "block/desk_wood_side", "block/desk_drawer"
    return [
        cube("tampo", (0, 13, 0), (16, 16, 16), S, {"up": W, "down": W}),
        cube("couro", (0, 16, 1.5), (15, 16.1, 14.5), "block/desk_leather", full_uv=["up"]),
        cube("gaveteiro", (2, 0, 1), (15, 13, 15), S, {"north": D}, full_uv=["north"]),
        cube("rodape", (1.5, 0, 0.5), (15.5, 1, 15.5), S),
        cube("pasta", (5, 16.1, 4), (12, 16.7, 11.5), "block/folder_kraft", full_uv=["up"],
             rot=rot("y", -22.5, (8.5, 16.4, 7.75))),
        cube("folha_pasta", (5.5, 16.7, 4.5), (11, 16.8, 10.5), "block/paper_document", full_uv=["up"],
             rot=rot("y", -22.5, (8.5, 16.4, 7.75))),
    ]


def desk_side():
    S, W = "block/desk_wood_side", "block/desk_wood"
    return [
        cube("tampo", (0, 13, 0), (16, 16, 16), S, {"up": W, "down": W}),
        cube("couro", (1, 16, 1.5), (16, 16.1, 14.5), "block/desk_leather", full_uv=["up"]),
        cube("perna_frente", (1, 0, 1), (3, 13, 3), S),
        cube("perna_tras", (1, 0, 13), (3, 13, 15), S),
        cube("painel_fundo", (3, 5, 13.5), (16, 12, 14.5), S),
        cube("documento", (3, 16.1, 3), (10, 16.2, 12), "block/paper_document", full_uv=["up"],
             rot=rot("y", 22.5, (6.5, 16.15, 7.5))),
        cube("nota", (9, 16.2, 8), (13, 16.3, 12), "block/paper_note", full_uv=["up"]),
        cube("foto", (10, 16.1, 2.5), (14, 16.2, 6.5), "block/paper_photo", full_uv=["up"],
             rot=rot("y", -22.5, (12, 16.15, 4.5))),
    ]


# --- quadro investigativo (frente para o norte, preso na parede ao sul; col 0 = esquerda de quem olha = x alto)

PAPER_Z = (14.3, 14.45)


def paper(name, x, y, w, h, tex="block/paper_document", angle=0):
    f = (x, y, PAPER_Z[0])
    t = (x + w, y + h, PAPER_Z[1])
    r = rot("z", angle, (x + w / 2, y + h / 2, 14.4)) if angle else None
    return cube(name, f, t, tex, full_uv=["north"], rot=r)


def pin(name, x, y):
    return cube(name, (x, y, 13.6), (x + 1, y + 1, 14.3), "block/board_pin")


def thread(name, x, y, length, angle):
    return cube(name, (x, y, 14.0), (x + length, y + 0.5, 14.2), "block/board_string",
                rot=rot("z", angle, (x, y + 0.25, 14.1)))


BOARD_CONTENT = {
    # (col, row): (parcial, completo-extra)
    (0, 0): ([paper("doc_a", 4, 4, 7, 9), pin("pin_a", 7, 12)],
             [paper("foto_a", 10, 2, 4, 5, "block/paper_photo", 22.5), pin("pin_b", 11.5, 6),
              thread("fio_a", 7.5, 12.5, 8.5, 22.5)]),
    (1, 0): ([paper("nota_a", 6, 6, 5, 5, "block/paper_note", 22.5), pin("pin_a", 8, 10)],
             [paper("doc_b", 1.5, 2, 6, 7), pin("pin_b", 4, 8), thread("fio_a", 0, 9.5, 8, 22.5)]),
    (0, 1): ([paper("foto_a", 5, 4, 5, 6, "block/paper_photo"), pin("pin_a", 7, 9)],
             [paper("doc_b", 9, 2, 5, 7, angle=-22.5), pin("pin_b", 11, 8), paper("nota_b", 3, 0.5, 4, 3, "block/paper_note"),
              thread("fio_a", 7.5, 9.5, 4, -22.5)]),
    (1, 1): ([paper("doc_a", 3, 3, 7, 9, angle=22.5), pin("pin_a", 6, 11)],
             [paper("foto_b", 10, 6, 4, 5, "block/paper_photo"), pin("pin_b", 11.5, 10),
              thread("fio_a", 6.5, 11.5, 5.5, -22.5)]),
}


def board_part(col, row, fill):
    frame = "block/board_frame"
    els = [cube("painel", (0, 0, 14.5), (16, 16, 16), frame, {"north": "block/board_cork", "south": "block/board_back"},
                full_uv=["north", "south"])]
    if col == 0:
        els.append(cube("moldura_esq", (14.5, 0, 13.5), (16, 16, 14.5), frame))
    else:
        els.append(cube("moldura_dir", (0, 0, 13.5), (1.5, 16, 14.5), frame))
    if row == 0:
        els.append(cube("moldura_baixo", (0, 0, 13.5), (16, 1.5, 14.5), frame))
    else:
        els.append(cube("moldura_cima", (0, 14.5, 13.5), (16, 16, 14.5), frame))
    partial, extra = BOARD_CONTENT[(col, row)]
    if fill in ("partial", "full"):
        els += partial
    if fill == "full":
        els += extra
    return els


PART_NAMES = {(0, 0): "bottom_left", (1, 0): "bottom_right", (0, 1): "top_left", (1, 1): "top_right"}


# --- gravador portátil

def recorder():
    B, F, K = "item/recorder_body", "item/recorder_front", "item/recorder_buttons"
    return [
        cube("corpo", (3, 0, 6), (13, 10, 10), B, {"north": F}, full_uv=["north"]),
        cube("botoes", (4, 10, 6.5), (12, 11, 9.5), B, {"up": K}, full_uv=["up"]),
        cube("alca", (6, 11, 7.5), (10, 12, 8.5), B),
        cube("lateral_esq", (12.5, 2, 6.5), (13.5, 8, 9.5), B),
    ]


BLOCK_DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.40, 0.40, 0.40]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.40, 0.40, 0.40]},
}

WIDE_DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "translation": [2, -1.5, 0], "scale": [0.36, 0.36, 0.36]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.18, 0.18, 0.18]},
    "fixed": {"rotation": [0, 180, 0], "translation": [-2, -1, 0], "scale": [0.35, 0.35, 0.35]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.25, 0.25, 0.25]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.25, 0.25, 0.25]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.25, 0.25, 0.25]},
}

BOARD_ITEM_DISPLAY = {
    "gui": {"rotation": [0, 180, 0], "translation": [-4, -4, 0], "scale": [0.45, 0.45, 0.45]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.18, 0.18, 0.18]},
    "fixed": {"rotation": [0, 180, 0], "translation": [-4, -4, 0], "scale": [0.45, 0.45, 0.45]},
    "thirdperson_righthand": {"rotation": [75, 180, 0], "translation": [0, 2.5, 0], "scale": [0.22, 0.22, 0.22]},
    "firstperson_righthand": {"rotation": [0, 160, 0], "translation": [0, 0, 0], "scale": [0.22, 0.22, 0.22]},
    "firstperson_lefthand": {"rotation": [0, 200, 0], "translation": [0, 0, 0], "scale": [0.22, 0.22, 0.22]},
}

RECORDER_DISPLAY = {
    "gui": {"rotation": [25, 200, 0], "translation": [0, 1, 0], "scale": [1.0, 1.0, 1.0]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
    "thirdperson_righthand": {"rotation": [0, 180, 0], "translation": [0, 2, 1], "scale": [0.6, 0.6, 0.6]},
    "thirdperson_lefthand": {"rotation": [0, 180, 0], "translation": [0, 2, 1], "scale": [0.6, 0.6, 0.6]},
    "firstperson_righthand": {"rotation": [0, 160, 0], "translation": [1, 3, -1], "scale": [0.6, 0.6, 0.6]},
    "firstperson_lefthand": {"rotation": [0, 200, 0], "translation": [1, 3, -1], "scale": [0.6, 0.6, 0.6]},
}


def model_textures(elements, particle):
    keys = []
    for e in elements:
        for fc in e["faces"].values():
            if fc["tex"] not in keys:
                keys.append(fc["tex"])
    return keys, particle


def tex_var(key):
    return key.split("/")[-1]


def to_java(elements, particle, display=None):
    keys, particle = model_textures(elements, particle)
    textures = {tex_var(k): f"{NS}:{k}" for k in keys}
    textures["particle"] = f"{NS}:{particle}"
    out_el = []
    for e in elements:
        je = {"name": e["name"], "from": e["from"], "to": e["to"], "faces": {}}
        if "rotation" in e:
            je["rotation"] = e["rotation"]
        for face, fc in e["faces"].items():
            je["faces"][face] = {"uv": fc["uv"], "texture": "#" + tex_var(fc["tex"])}
        out_el.append(je)
    model = {"credit": "Close Look - fonte editavel em assets_source/blockbench", "parent": "block/block",
             "textures": textures, "elements": out_el}
    if display:
        model["display"] = display
    return model


def to_bbmodel(name, elements, particle, display=None, fmt="java_block"):
    keys, particle = model_textures(elements, particle)
    if particle not in keys:
        keys.append(particle)
    textures = []
    for k in keys:
        buf = io.BytesIO()
        texture_png(k).save(buf, format="PNG")
        folder, file = k.split("/")
        textures.append({
            "path": "", "name": file + ".png", "folder": folder, "namespace": NS, "id": tex_var(k),
            "width": 16, "height": 16, "uv_width": 16, "uv_height": 16, "particle": k == particle,
            "render_mode": "default", "render_sides": "auto", "frame_time": 1, "frame_order_type": "loop",
            "frame_order": "", "frame_interpolate": False, "visible": True, "internal": True, "saved": True,
            "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, NS + k)),
            "relative_path": f"../../../src/main/resources/assets/{NS}/textures/{k}.png",
            "source": "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode(),
        })
    bb_elements, outliner = [], []
    for i, e in enumerate(elements):
        uid = str(uuid.uuid5(uuid.NAMESPACE_URL, f"{NS}:{name}:{i}:{e['name']}"))
        rotation, origin = [0, 0, 0], [8, 8, 8]
        if "rotation" in e:
            r = e["rotation"]
            idx = {"x": 0, "y": 1, "z": 2}[r["axis"]]
            rotation[idx] = r["angle"]
            origin = r["origin"]
        faces = {}
        for face in FACES:
            if face in e["faces"]:
                fc = e["faces"][face]
                faces[face] = {"uv": fc["uv"], "texture": keys.index(fc["tex"])}
            else:
                faces[face] = {"uv": [0, 0, 0, 0], "texture": None}
        bb_elements.append({
            "name": e["name"], "box_uv": False, "rescale": False, "locked": False, "render_order": "default",
            "allow_mirror_modeling": True, "from": e["from"], "to": e["to"], "autouv": 0, "color": i % 8,
            "origin": origin, "rotation": rotation, "faces": faces, "type": "cube", "uuid": uid,
        })
        outliner.append(uid)
    bb = {
        "meta": {"format_version": "4.5", "model_format": fmt, "box_uv": False},
        "name": name, "model_identifier": "", "visible_box": [1, 1, 0], "variable_placeholders": "",
        "variable_placeholder_buttons": [], "timeline_setups": [], "unhandled_root_fields": {},
        "resolution": {"width": 16, "height": 16}, "elements": bb_elements, "outliner": outliner,
        "textures": textures,
    }
    if display:
        bb["display"] = display
    return bb


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        json.dump(data, fh, indent=2, ensure_ascii=False)
        fh.write("\n")


def emit(kind, name, elements, particle, bb_folder, display=None, only=None):
    if only and name not in only:
        return
    write_json(os.path.join(ASSETS, "models", kind, name + ".json"), to_java(elements, particle, display))
    write_json(os.path.join(BB, bb_folder, name + ".bbmodel"), to_bbmodel(name, elements, particle, display,
                                                                         "java_block"))
    print("modelo", kind, name)


def write_models(only=None):
    # mesa
    emit("block", "investigation_desk_main", desk_main(), "block/desk_wood", "blocks", only=only)
    emit("block", "investigation_desk_side", desk_side(), "block/desk_wood", "blocks", only=only)
    emit("item", "investigation_desk", desk_main() + shift(desk_side(), dx=-16), "block/desk_wood", "items",
         WIDE_DISPLAY, only=only)
    # quadro
    for (col, row), pname in PART_NAMES.items():
        for fill in ("empty", "partial", "full"):
            emit("block", f"investigation_board_{pname}_{fill}", board_part(col, row, fill), "block/board_cork",
                 "blocks", only=only)
    item_els = []
    for (col, row) in PART_NAMES:
        item_els += shift(board_part(col, row, "partial"), dx=-16 * col, dy=16 * row)
    emit("item", "investigation_board", item_els, "block/board_cork", "items", BOARD_ITEM_DISPLAY, only=only)
    # gravador
    # gravador: agora é bloco tingível com botões, gerado em generate_extra_assets.py (write_recorder)


def write_blockstates():
    rot_y = {"north": 0, "east": 90, "south": 180, "west": 270}
    desk = {"variants": {}}
    for facing, y in rot_y.items():
        for part in ("main", "side"):
            v = {"model": f"{NS}:block/investigation_desk_{part}"}
            if y:
                v["y"] = y
            desk["variants"][f"facing={facing},part={part}"] = v
    write_json(os.path.join(ASSETS, "blockstates", "investigation_desk.json"), desk)
    board = {"variants": {}}
    for facing, y in rot_y.items():
        for pname in PART_NAMES.values():
            for fill in ("empty", "partial", "full"):
                v = {"model": f"{NS}:block/investigation_board_{pname}_{fill}"}
                if y:
                    v["y"] = y
                board["variants"][f"facing={facing},fill={fill},part={pname}"] = v
    write_json(os.path.join(ASSETS, "blockstates", "investigation_board.json"), board)
    print("blockstates")


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--textures", action="store_true")
    ap.add_argument("--models", action="store_true")
    ap.add_argument("--only", default="")
    a = ap.parse_args()
    only = set(filter(None, a.only.split(",")))
    everything = not a.textures and not a.models
    if a.textures or everything:
        write_textures()
    if a.models or everything:
        write_models(only or None)
        write_blockstates()
