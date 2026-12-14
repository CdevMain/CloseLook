"""
Fichas de cassino, maço de notas, máquina de troca e as marcas (rasgada, remendada, suja, sangue).

Uso: python money_assets.py
"""
import json
import math
import os
import random

from PIL import Image, ImageDraw

import generate_assets as G
from recorder_assets import tex, noise, DATA
from tableware_assets import recipe, item_model, emit

CHIPS = {1: (150, 106, 74), 5: (168, 170, 176), 10: (96, 108, 124), 25: (222, 190, 70), 100: (232, 230, 222), 500: (190, 44, 40), 1000: (44, 92, 176),
         2000: (48, 140, 72), 5000: (222, 120, 36), 10000: (36, 34, 38), 100000: (124, 56, 160)}


def chip(cents, rgb):
    s = 4
    img = Image.new("RGBA", (16 * s, 16 * s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    light = cents in (100, 5, 25)
    mark = (40, 60, 120, 255) if light else (244, 240, 228, 255)
    dark = tuple(int(c * 0.6) for c in rgb) + (255,)
    d.ellipse((s, s, 15 * s, 15 * s), fill=dark)
    d.ellipse((1.3 * s, 1.3 * s, 14.7 * s, 14.7 * s), fill=rgb + (255,))
    for k in range(6):
        d.pieslice((1.3 * s, 1.3 * s, 14.7 * s, 14.7 * s), k * 60 - 12, k * 60 + 12, fill=mark)
    d.ellipse((3.6 * s, 3.6 * s, 12.4 * s, 12.4 * s), fill=rgb + (255,), outline=mark)
    n = {1: 1, 5: 2, 10: 3, 25: 4}.get(cents, 0)
    if n:      # moedas: pontinhos
        for k in range(n):
            a = k * 2 * math.pi / n - math.pi / 2
            r = 0 if n == 1 else 2.1 * s
            x, y = 8 * s + r * math.cos(a), 8 * s + r * math.sin(a)
            d.ellipse((x - 0.8 * s, y - 0.8 * s, x + 0.8 * s, y + 0.8 * s), fill=mark)
    else:      # inteiras: losango
        d.polygon([(8 * s, 5 * s), (10.6 * s, 8 * s), (8 * s, 11 * s), (5.4 * s, 8 * s)], fill=mark)
        d.polygon([(8 * s, 6.6 * s), (9.2 * s, 8 * s), (8 * s, 9.4 * s), (6.8 * s, 8 * s)], fill=rgb + (255,))
    small = img.resize((16, 16), Image.BOX)
    p = small.load()
    for x in range(16):
        for y in range(16):
            p[x, y] = p[x, y][:3] + (255 if p[x, y][3] > 110 else 0,)
    tex(f"item/chip_{cents}", small)
    item_model(f"chip_{cents}", [f"item/chip_{cents}"])


def marks():
    def save(name, img):
        path = os.path.join(G.ASSETS, "textures", "entity", "money", name + ".png")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        img.save(path)
    torn = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    p = torn.load()
    xs = [9, 8, 8, 9, 10, 9, 8, 7, 8]
    for i, x in enumerate(xs):
        p[x, 4 + i] = (34, 30, 28, 255)
        p[x + 1, 4 + i] = (250, 248, 238, 255)
    save("torn", torn)
    tape = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    ImageDraw.Draw(tape).rectangle((7, 4, 10, 11), fill=(238, 232, 196, 190))
    save("taped", tape)
    for name, rgb, seed, n in (("dirty", (74, 56, 34), 5, 46), ("blood", (126, 14, 16), 11, 0)):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        p = img.load()
        rnd = random.Random(seed)
        if n:
            for _ in range(n):
                p[rnd.randrange(2, 14), rnd.randrange(5, 12)] = rgb + (rnd.randrange(110, 210),)
        else:
            for cx, cy, r in ((6, 8, 2.4), (9, 7, 1.5), (11, 10, 1.1), (4, 6, 0.8), (12, 6, 0.6)):
                for x in range(16):
                    for y in range(5, 12):
                        if math.hypot(x - cx, y - cy) <= r:
                            p[x, y] = rgb + (235,)
        save(name, img)


def models():
    notes = noise((236, 236, 232), 1300, 0.04)
    d = ImageDraw.Draw(notes)
    for y in range(0, 16, 2):
        d.line([(0, y), (15, y)], fill=(186, 186, 182, 255))
    tex("block/mn_edge", notes)
    face = noise((232, 232, 228), 1301, 0.03)
    d = ImageDraw.Draw(face)
    d.rectangle((1, 2, 14, 13), outline=(150, 150, 146, 255))
    d.ellipse((5, 4, 10, 11), outline=(140, 140, 136, 255), fill=(206, 206, 202, 255))
    tex("block/mn_face", face)
    tex("block/mn_strap", noise((240, 234, 214), 1302, 0.03))
    c = G.cube
    emit("money_bundle_model", [c("notas", (3, 0, 5), (13, 2.6, 10.4), "block/mn_edge", faces={"up": "block/mn_face", "down": "block/mn_face"}, full_uv=["up", "down"]),
                          c("cinta", (6.9, -0.05, 4.95), (9.1, 2.68, 10.45), "block/mn_strap")], "block/mn_face")
    path = os.path.join(G.ASSETS, "models", "block", "money_bundle_model.json")
    m = json.load(open(path, encoding="utf-8"))
    keys = {"#" + k for k, v in m["textures"].items() if "mn_strap" not in v}
    for e in m["elements"]:
        for f in e["faces"].values():
            if f["texture"] in keys:
                f["tintindex"] = 0
    G.write_json(path, m)
    G.write_json(os.path.join(G.ASSETS, "models", "item", "money_bundle.json"), {"parent": "closelook:block/money_bundle_model", "display": {
        "gui": {"rotation": [35, 205, 0], "translation": [0, 5, 0], "scale": [1.25] * 3}, "ground": {"translation": [0, 4, 0], "scale": [0.6] * 3},
        "fixed": {"scale": [1] * 3}, "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 4, 1], "scale": [0.6] * 3},
        "firstperson_righthand": {"rotation": [10, 30, 0], "translation": [0, 5, 0], "scale": [0.7] * 3},
        "firstperson_lefthand": {"rotation": [10, 30, 0], "translation": [0, 5, 0], "scale": [0.7] * 3}}})

    tex("block/ex_body", noise((70, 34, 40), 1310, 0.04))
    tex("block/ex_metal", noise((170, 174, 182), 1311, 0.03))
    tex("block/ex_gold", noise((206, 168, 78), 1312, 0.05))
    tex("block/ex_dark", noise((26, 24, 28), 1313, 0.05))
    screen = noise((18, 26, 22), 1314, 0.04)
    tex("block/ex_screen", screen)
    B, M, A, K, V = "block/ex_body", "block/ex_metal", "block/ex_gold", "block/ex_dark", "block/ex_screen"
    emit("chip_exchanger", [
        c("base", (1, 0, 1), (15, 2, 15), M), c("corpo", (1.5, 2, 1.5), (14.5, 12, 14.5), B),
        c("moldura", (2.5, 7.2, 1.1), (13.5, 11.5, 1.5), A), c("visor", (3.2, 7.8, 1), (12.8, 10.9, 1.1), V),
        c("bandeja", (4, 2.6, 0.2), (12, 3.2, 1.5), M), c("bandeja_f", (4, 3.2, 0.2), (12, 4.2, 0.6), M), c("saida", (5, 3.2, 1.4), (11, 5.6, 1.5), K),
        c("botao", (2.4, 4.4, 1.2), (3.4, 5.4, 1.5), A), c("tampo", (1, 12, 1), (15, 13, 15), M),
        c("funil_n", (3, 13, 3), (13, 16, 4), M), c("funil_s", (3, 13, 12), (13, 16, 13), M), c("funil_o", (3, 13, 4), (4, 16, 12), M), c("funil_l", (12, 13, 4), (13, 16, 12), M),
        c("boca", (4, 13, 4), (12, 13.2, 12), K), c("lado_o", (1.2, 4, 4), (1.5, 10, 12), A), c("lado_l", (14.5, 4, 4), (14.8, 10, 12), A)], B)
    G.write_json(os.path.join(G.ASSETS, "models", "item", "chip_exchanger.json"), {"parent": "closelook:block/chip_exchanger", "display": {
        "gui": {"rotation": [30, 225, 0], "scale": [0.62] * 3}, "ground": {"translation": [0, 3, 0], "scale": [0.3] * 3}, "fixed": {"rotation": [0, 180, 0], "scale": [0.5] * 3},
        "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4] * 3}, "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.4] * 3},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375] * 3}}})
    G.write_json(os.path.join(G.ASSETS, "blockstates", "chip_exchanger.json"), {"variants": {
        "facing=" + f: {"model": "closelook:block/chip_exchanger", **({"y": y} if y else {})} for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    G.write_json(os.path.join(DATA, "loot_tables", "blocks", "chip_exchanger.json"), {
        "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "closelook:chip_exchanger"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    i = lambda x: {"item": "minecraft:" + x}
    recipe("chip_exchanger", {"type": "minecraft:crafting_shaped", "pattern": ["IHI", "GRG", "ICI"],
                              "key": {"I": i("iron_ingot"), "H": i("hopper"), "G": i("gold_ingot"), "R": i("redstone"), "C": i("comparator")}, "result": {"item": "closelook:chip_exchanger"}})
    p = os.path.join(os.path.dirname(DATA), "minecraft", "tags", "blocks", "mineable", "pickaxe.json")
    t = json.load(open(p, encoding="utf-8"))
    if "closelook:chip_exchanger" not in t["values"]:
        t["values"].append("closelook:chip_exchanger")
    G.write_json(p, t)


def paper_icon():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle((1, 1, 14, 14), fill=(244, 238, 222, 255), outline=(176, 164, 138, 255))
    d.polygon([(12, 14), (14, 14), (14, 12)], fill=(206, 194, 166, 255))
    tex("item/paper_icon", img)
    item_model("paper_icon", ["item/paper_icon"])
    recipe("paper_icon", {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": "minecraft:paper"}] + [{"item": "minecraft:%s_dye" % c} for c in ("red", "yellow", "blue")],
                          "result": {"item": "closelook:paper_icon", "count": 4}})


if __name__ == "__main__":
    paper_icon()
    for c, rgb in CHIPS.items():
        chip(c, rgb)
    marks()
    models()
    print("ok")
