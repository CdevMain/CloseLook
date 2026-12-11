"""
Garrafas de bebida alcoólica: vinho tinto e branco, whisky, vodka, rum, gin, cachaça, tequila e cerveja.
Gera o modelo 3D da garrafa em pé na mesa (models/block/<id>_bottle.json, e o .bbmodel para o Blockbench), os
ícones (cheia e vazia) e as receitas. As medidas do corpo (meia largura e altura) são as mesmas de
LiquorItem.Liquor: o líquido desenhado por dentro na mesa usa esses números.

Uso: python liquor_assets.py
"""
import json
import os

from PIL import Image, ImageDraw

import generate_assets as G
from recorder_assets import tex, noise, DATA

# id: (meia largura, altura do corpo, vidro RGBA, rótulo RGB, tampa RGB, cor da bebida, garrafa quadrada)
BOTTLES = {
    "red_wine": (1.6, 8.0, (40, 70, 40, 170), (236, 226, 200), (120, 30, 40), (90, 15, 30), False),
    "white_wine": (1.6, 8.0, (150, 190, 120, 120), (240, 236, 220), (210, 180, 90), (230, 210, 122), False),
    "whisky": (1.9, 6.5, (230, 236, 238, 90), (30, 30, 30), (40, 30, 20), (184, 102, 30), True),
    "vodka": (1.5, 8.5, (236, 244, 248, 80), (200, 40, 40), (200, 200, 210), (238, 244, 246), False),
    "rum": (1.8, 7.0, (90, 60, 40, 150), (220, 190, 120), (60, 40, 30), (126, 62, 22), False),
    "gin": (1.8, 7.0, (170, 220, 210, 100), (240, 240, 236), (60, 90, 120), (226, 242, 236), True),
    "cachaca": (1.5, 8.5, (236, 244, 240, 90), (60, 120, 60), (220, 190, 60), (241, 228, 188), False),
    "tequila": (1.7, 6.5, (236, 240, 236, 90), (40, 110, 70), (140, 90, 40), (239, 203, 106), True),
    "beer": (1.1, 6.0, (110, 60, 20, 190), (220, 200, 140), (196, 160, 60), (217, 154, 30), False),
}

NAMES = {"red_wine": "Vinho tinto", "white_wine": "Vinho branco", "whisky": "Whisky", "vodka": "Vodka", "rum": "Rum",
         "gin": "Gin", "cachaca": "Cachaça", "tequila": "Tequila", "beer": "Cerveja"}

RECIPES = {
    "red_wine": ["minecraft:glass_bottle", "minecraft:sweet_berries", "minecraft:sweet_berries", "minecraft:sugar"],
    "white_wine": ["minecraft:glass_bottle", "minecraft:glow_berries", "minecraft:glow_berries", "minecraft:sugar"],
    "whisky": ["minecraft:glass_bottle", "minecraft:wheat", "minecraft:wheat", "minecraft:charcoal"],
    "vodka": ["minecraft:glass_bottle", "minecraft:potato", "minecraft:potato", "minecraft:potato"],
    "rum": ["minecraft:glass_bottle", "minecraft:sugar_cane", "minecraft:sugar_cane", "minecraft:charcoal"],
    "gin": ["minecraft:glass_bottle", "minecraft:wheat", "minecraft:spruce_leaves"],
    "cachaca": ["minecraft:glass_bottle", "minecraft:sugar_cane", "minecraft:sugar_cane", "minecraft:sugar_cane"],
    "tequila": ["minecraft:glass_bottle", "minecraft:cactus", "minecraft:cactus"],
    "beer": ["minecraft:glass_bottle", "minecraft:wheat", "minecraft:wheat", "minecraft:wheat"],
}


def textures(name, glass, label, cap):
    g = Image.new("RGBA", (16, 16), glass)
    gp = g.load()
    for i in range(16):  # brilho do vidro numa das bordas
        gp[1, i] = tuple(min(255, c + 40) for c in glass[:3]) + (min(255, glass[3] + 60),)
    tex(f"block/bottle_glass_{name}", g)
    lab = noise(label, 900 + len(name), 0.03)
    lp = lab.load()
    for x in range(16):
        lp[x, 3] = lp[x, 12] = tuple(max(0, c - 60) for c in label) + (255,)
    tex(f"block/bottle_label_{name}", lab)
    tex(f"block/bottle_cap_{name}", noise(cap, 950 + len(name), 0.06))


def model(name, half, body, square):
    gl, lb, cp = f"block/bottle_glass_{name}", f"block/bottle_label_{name}", f"block/bottle_cap_{name}"
    c0, c1 = 8 - half, 8 + half
    neck = 0.55 if name != "whisky" else 0.75
    shoulder = half * (0.85 if square else 0.65)
    neck_h = 2.2 if name == "beer" else 3.0
    els = [G.cube("vidro", (c0, 0, c0), (c1, body, c1), gl),
           G.cube("rotulo", (c0 - 0.05, body * 0.3, c0 - 0.05), (c1 + 0.05, body * 0.72, c1 + 0.05), lb),
           G.cube("ombro", (8 - shoulder, body, 8 - shoulder), (8 + shoulder, body + 0.8, 8 + shoulder), gl),
           G.cube("gargalo", (8 - neck, body + 0.8, 8 - neck), (8 + neck, body + 0.8 + neck_h, 8 + neck), gl),
           G.cube("tampa", (8 - neck - 0.1, body + 0.8 + neck_h, 8 - neck - 0.1), (8 + neck + 0.1, body + 1.6 + neck_h, 8 + neck + 0.1), cp)]
    G.emit("block", name + "_bottle", els, gl, "blocks")
    path = os.path.join(G.ASSETS, "models", "block", name + "_bottle.json")
    m = json.load(open(path, encoding="utf-8"))
    m["render_type"] = "minecraft:translucent"
    G.write_json(path, m)


def icon(name, half, body, glass, label, cap, liquid, square, full):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    w = max(2, round(half * 1.6))
    top = 15 - round(body * 1.05)
    x0, x1 = 8 - w, 7 + w
    g = glass[:3] + (max(150, glass[3] + 60),)
    edge = tuple(max(0, c - 50) for c in glass[:3]) + (255,)
    d.rectangle([x0, top, x1, 15], fill=g, outline=edge)
    if full:
        d.rectangle([x0 + 1, top + 2, x1 - 1, 14], fill=liquid + (235,))
    d.rectangle([x0, top + 3, x1, top + 3 + max(2, (15 - top) // 3)], fill=label + (255,))
    nx = 7 if not square else 7
    d.rectangle([nx, top - 4, nx + 1, top - 1], fill=g, outline=edge)
    d.rectangle([nx, top - 6, nx + 1, top - 5], fill=cap + (255,))
    tex(f"item/{name}" + ("" if full else "_empty"), img)


def main():
    for name, (half, body, glass, label, cap, liquid, square) in BOTTLES.items():
        textures(name, glass, label, cap)
        model(name, half, body, square)
        icon(name, half, body, glass, label, cap, liquid, square, True)
        icon(name, half, body, glass, label, cap, liquid, square, False)
        G.write_json(os.path.join(G.ASSETS, "models", "item", name + "_empty.json"),
                     {"parent": "minecraft:item/generated", "textures": {"layer0": f"closelook:item/{name}_empty"}})
        # cheia por padrão; sem doses (closelook:empty 1) vira a vazia
        G.write_json(os.path.join(G.ASSETS, "models", "item", name + ".json"),
                     {"parent": "minecraft:item/generated", "textures": {"layer0": f"closelook:item/{name}"},
                      "overrides": [{"predicate": {"closelook:empty": 1}, "model": f"closelook:item/{name}_empty"}]})
        G.write_json(os.path.join(DATA, "recipes", name + ".json"),
                     {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": i} for i in RECIPES[name]],
                      "result": {"item": "closelook:" + name}})
    print("ok")


if __name__ == "__main__":
    main()
