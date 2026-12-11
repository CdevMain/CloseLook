"""
Mobília e objetos de cena: molduras de fotos (parede e mesa), lâmpada vintage, cadeiras giratórias (3 estilos, base e
assento separados para o assento girar), lápis e a capa de fichário. Chamado por generate_extra_assets.py.
Os .bbmodel ficam em assets_source/blockbench (blocks/ e items/) para editar no Blockbench.
"""
import json
import os

from PIL import Image, ImageDraw

import generate_assets as G
from recorder_assets import tex, noise, DATA


def recipe(name, data):
    G.write_json(os.path.join(DATA, "recipes", name + ".json"), data)


def flat_item(name, key):
    G.write_json(os.path.join(G.ASSETS, "models", "item", name + ".json"),
                 {"parent": "minecraft:item/generated", "textures": {"layer0": "closelook:" + key}})


# ----------------------------------------------------------------------------- molduras

def write_frames():
    wood = noise((92, 58, 34), 301, 0.08)
    px = wood.load()
    for y in range(16):
        for x in range(16):
            if (x * 3 + y // 4) % 7 == 0:
                px[x, y] = G.shade((92, 58, 34), 0.78) + (255,)
    for x in range(16):
        px[x, 0] = G.shade((92, 58, 34), 1.25) + (255,)
    tex("entity/photo_frame_wood", wood)
    tex("entity/photo_frame_back", noise((46, 34, 30), 302, 0.05))
    wall = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(wall)
    d.rectangle([1, 1, 14, 14], fill=(92, 58, 34, 255), outline=(60, 36, 20, 255))
    for x0, y0 in ((3, 3), (8, 3), (3, 8), (8, 8)):
        d.rectangle([x0, y0, x0 + 4, y0 + 4], fill=(236, 232, 222, 255))
        d.rectangle([x0 + 1, y0 + 1, x0 + 3, y0 + 3], fill=(96, 112, 128, 255))
    tex("item/photo_frame_wall", wall)
    flat_item("photo_frame_wall", "item/photo_frame_wall")
    desk = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(desk)
    d.rectangle([4, 2, 11, 12], fill=(92, 58, 34, 255), outline=(60, 36, 20, 255))
    d.rectangle([5, 3, 10, 11], fill=(236, 232, 222, 255))
    d.rectangle([6, 4, 9, 9], fill=(110, 90, 70, 255))
    d.line([(7, 12), (5, 14)], fill=(60, 36, 20, 255))
    d.line([(8, 12), (10, 14)], fill=(60, 36, 20, 255))
    tex("item/photo_frame_desk", desk)
    flat_item("photo_frame_desk", "item/photo_frame_desk")
    recipe("photo_frame_wall", {"type": "minecraft:crafting_shaped", "pattern": ["SSS", "SPS", "SSS"],
                                "key": {"S": {"item": "minecraft:stick"}, "P": {"item": "minecraft:paper"}},
                                "result": {"item": "closelook:photo_frame_wall"}})
    recipe("photo_frame_desk", {"type": "minecraft:crafting_shaped", "pattern": ["S S", "SPS", " S "],
                                "key": {"S": {"item": "minecraft:stick"}, "P": {"item": "minecraft:paper"}},
                                "result": {"item": "closelook:photo_frame_desk", "count": 2}})


# ----------------------------------------------------------------------------- lâmpada vintage

def lamp_textures():
    glass = Image.new("RGBA", (16, 16), (255, 236, 170, 70))
    gp = glass.load()
    for y in range(16):
        gp[2, y] = (255, 250, 230, 120)
    tex("block/vintage_lamp_glass", glass)
    dark = Image.new("RGBA", (16, 16), (220, 210, 190, 60))
    tex("block/vintage_lamp_glass_off", dark)
    for name, col, bg in (("vintage_lamp_filament_on", (255, 196, 70), (255, 170, 40, 0)),
                          ("vintage_lamp_filament_off", (90, 70, 50), (0, 0, 0, 0))):
        img = Image.new("RGBA", (16, 16), bg)
        d = ImageDraw.Draw(img)
        # filamento em zigue-zague, como as lâmpadas de carbono antigas
        pts = [(3, 14), (5, 2), (7, 14), (9, 2), (11, 14), (13, 2)]
        d.line(pts, fill=col + (255,), width=1)
        tex("block/" + name, img)
    tex("block/vintage_lamp_brass", noise((176, 132, 64), 311, 0.08))
    tex("block/vintage_lamp_cord", noise((34, 28, 24), 312, 0.05))


def lamp_elements(hanging, lit):
    glass = "block/vintage_lamp_glass" if lit else "block/vintage_lamp_glass_off"
    fil = "block/vintage_lamp_filament_" + ("on" if lit else "off")
    brass, cord = "block/vintage_lamp_brass", "block/vintage_lamp_cord"
    if hanging:
        b0, b1 = 1.5, 8.5
        els = [G.cube("fio", (7.5, 11, 7.5), (8.5, 16, 8.5), cord),
               G.cube("soquete", (6.5, 8.5, 6.5), (9.5, 11, 9.5), brass)]
    else:
        b0, b1 = 2.5, 9
        els = [G.cube("base", (6, 0, 6), (10, 1, 10), brass), G.cube("soquete", (6.5, 1, 6.5), (9.5, 2.5, 9.5), brass)]
    els += [G.cube("vidro", (5, b0, 5), (11, b1, 11), glass, full_uv=G.FACES),
            G.cube("bico", (7, b0 - 0.6, 7) if hanging else (7, b1, 7), (9, b0, 9) if hanging else (9, b1 + 0.6, 9), glass),
            G.cube("filamento_a", (6, b0 + 1, 8), (10, b1 - 1, 8), fil, {"up": None, "down": None, "east": None, "west": None},
                   full_uv=["north", "south"]),
            G.cube("filamento_b", (8, b0 + 1, 6), (8, b1 - 1, 10), fil, {"up": None, "down": None, "north": None, "south": None},
                   full_uv=["east", "west"])]
    return els


def finish_lamp_json(name, lit):
    path = os.path.join(G.ASSETS, "models", "block", name + ".json")
    d = json.load(open(path, encoding="utf-8"))
    d["render_type"] = "minecraft:translucent"
    if lit:
        for e in d["elements"]:
            if e["name"].startswith("filamento") or e["name"] in ("vidro", "bico"):
                for f in e["faces"].values():
                    f["forge_data"] = {"block_light": 15, "sky_light": 15}
                e["shade"] = False
    G.write_json(path, d)


def write_lamp(only, loot):
    lamp_textures()
    for hanging in (False, True):
        for lit in (False, True):
            name = "vintage_lamp" + ("_hanging" if hanging else "") + ("_lit" if lit else "")
            G.emit("block", name, lamp_elements(hanging, lit), "block/vintage_lamp_brass", "blocks", only=only)
            if not only or name in only:
                finish_lamp_json(name, lit)
    G.write_json(os.path.join(G.ASSETS, "blockstates", "vintage_lamp.json"), {"variants": {
        f"hanging={h},lit={l},waterlogged={w}": {
            "model": "closelook:block/vintage_lamp" + ("_hanging" if h == "true" else "") + ("_lit" if l == "true" else "")}
        for h in ("false", "true") for l in ("false", "true") for w in ("false", "true")}})
    G.write_json(os.path.join(G.ASSETS, "models", "item", "vintage_lamp.json"), {"parent": "closelook:block/vintage_lamp_lit"})
    loot("vintage_lamp")
    recipe("vintage_lamp", {"type": "minecraft:crafting_shaped", "pattern": [" N ", "GTG", " G "],
                            "key": {"N": {"item": "minecraft:gold_nugget"}, "G": {"item": "minecraft:glass_pane"},
                                    "T": {"item": "minecraft:torch"}},
                            "result": {"item": "closelook:vintage_lamp"}})


# ----------------------------------------------------------------------------- cadeiras giratórias

def chair_textures():
    tex("block/chair_chrome", noise((176, 180, 186), 321, 0.06))
    tex("block/chair_black_plastic", noise((34, 34, 38), 322, 0.05))
    mesh = noise((40, 42, 46), 323, 0.04)
    mp = mesh.load()
    for y in range(16):
        for x in range(16):
            if (x + y) % 2 == 0:
                mp[x, y] = (28, 30, 34, 255)
    tex("block/chair_mesh", mesh)
    tex("block/chair_fabric", noise((58, 60, 66), 324, 0.05))
    wood = noise((128, 84, 46), 325, 0.07)
    wp = wood.load()
    for y in range(16):
        for x in range(16):
            if (y * 5 + x // 5) % 9 == 0:
                wp[x, y] = G.shade((128, 84, 46), 0.8) + (255,)
    tex("block/chair_wood", wood)
    tex("block/chair_iron", noise((52, 52, 56), 326, 0.06))
    leather = noise((104, 54, 32), 327, 0.06)
    lp = leather.load()
    for y in (3, 8, 13):
        for x in (3, 8, 13):
            lp[x, y] = G.shade((104, 54, 32), 0.6) + (255,)
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                lp[x + dx, y + dy] = G.shade((104, 54, 32), 0.82) + (255,)
    tex("block/chair_leather", leather)
    tex("block/chair_brass", noise((176, 132, 64), 328, 0.08))


def star_base(leg, hub, caster, column):
    """Base de 5 pontas aproximada por duas barras cruzadas giradas e rodízios nas pontas."""
    els = [G.cube("coluna", (7, 1.5, 7), (9, 7.5, 9), column),
           G.cube("cubo", (6.5, 1, 6.5), (9.5, 2.5, 9.5), hub)]
    for i, ang in enumerate((0, 45, -45, 22.5)):
        if i < 3:
            r = G.rot("y", ang, (8, 1.5, 8))
            els.append(G.cube(f"perna_{i}", (1.5, 1, 7.25), (14.5, 2, 8.75), leg, rot=r))
    for x, z in ((1.5, 7.5), (14, 7.5), (7.5, 1.5), (7.5, 14)):
        els.append(G.cube(f"rodizio_{x}_{z}", (x - 0.5, 0, z - 0.5), (x + 1, 1, z + 1), caster))
    return els


def chair_parts(style):
    if style == "office":
        base = star_base("block/chair_black_plastic", "block/chair_black_plastic", "block/chair_black_plastic", "block/chair_chrome")
        seat = [G.cube("assento", (2, 7.5, 2), (14, 9.5, 13), "block/chair_fabric"),
                G.cube("suporte_encosto", (7, 8, 12.5), (9, 12, 14), "block/chair_black_plastic"),
                G.cube("encosto", (2.5, 11, 13), (13.5, 22, 14.5), "block/chair_mesh",
                       {"down": "block/chair_black_plastic", "up": "block/chair_black_plastic"}),
                G.cube("braco_e_pe", (1, 9.5, 7), (2, 12.5, 8), "block/chair_black_plastic"),
                G.cube("braco_e", (0.5, 12.5, 4.5), (2.5, 13.5, 10.5), "block/chair_black_plastic"),
                G.cube("braco_d_pe", (14, 9.5, 7), (15, 12.5, 8), "block/chair_black_plastic"),
                G.cube("braco_d", (13.5, 12.5, 4.5), (15.5, 13.5, 10.5), "block/chair_black_plastic")]
    elif style == "wooden":
        base = star_base("block/chair_wood", "block/chair_iron", "block/chair_iron", "block/chair_iron")
        seat = [G.cube("assento", (2, 7.5, 2), (14, 9, 13.5), "block/chair_wood"),
                G.cube("trilho_topo", (2, 17.5, 12.5), (14, 19.5, 14.5), "block/chair_wood"),
                G.cube("trilho_baixo", (2.5, 10.5, 12.75), (13.5, 11.5, 14.25), "block/chair_wood"),
                G.cube("braco_e", (1, 13, 3.5), (2.5, 14, 14), "block/chair_wood"),
                G.cube("braco_e_pe", (1.25, 9, 4), (2.25, 13, 5), "block/chair_wood"),
                G.cube("braco_d", (13.5, 13, 3.5), (15, 14, 14), "block/chair_wood"),
                G.cube("braco_d_pe", (13.75, 9, 4), (14.75, 13, 5), "block/chair_wood"),
                G.cube("ferragem", (7, 6.5, 7), (9, 7.5, 9), "block/chair_iron")]
        for i, x in enumerate((3, 5.25, 7.5, 9.75, 12)):
            seat.append(G.cube(f"fuso_{i}", (x, 9, 13), (x + 1, 17.5, 14), "block/chair_wood"))
    else:  # leather (executiva)
        base = star_base("block/chair_chrome", "block/chair_chrome", "block/chair_black_plastic", "block/chair_chrome")
        seat = [G.cube("assento", (1.5, 7.5, 1.5), (14.5, 10.5, 13), "block/chair_leather"),
                G.cube("encosto", (2, 10, 12.5), (14, 24, 15), "block/chair_leather"),
                G.cube("cabeceira", (3, 24, 12.75), (13, 26, 14.75), "block/chair_leather"),
                G.cube("braco_e", (0, 11, 3), (2.5, 13.5, 13), "block/chair_leather"),
                G.cube("braco_e_pe", (0.75, 9, 6), (1.75, 11, 7.5), "block/chair_chrome"),
                G.cube("braco_d", (13.5, 11, 3), (16, 13.5, 13), "block/chair_leather"),
                G.cube("braco_d_pe", (14.25, 9, 6), (15.25, 11, 7.5), "block/chair_chrome"),
                G.cube("botoes", (5, 10.5, 4), (11, 10.6, 10), "block/chair_brass",
                       {"north": None, "south": None, "east": None, "west": None, "down": None})]
    return base, seat


CHAIR_DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "translation": [0, -2, 0], "scale": [0.5, 0.5, 0.5]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, -2, 0], "scale": [0.5, 0.5, 0.5]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1, 0], "scale": [0.3, 0.3, 0.3]},
    "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 1, 0], "scale": [0.3, 0.3, 0.3]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.35, 0.35, 0.35]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.35, 0.35, 0.35]},
}


def write_chairs(only, loot, axe, pickaxe):
    chair_textures()
    recipes = {
        "office": (["  W", "FFF", "IPI"], {"W": "minecraft:black_wool", "F": "minecraft:gray_wool", "I": "minecraft:iron_ingot",
                                           "P": "minecraft:piston"}),
        "wooden": (["  S", "PPP", "IPI"], {"S": "minecraft:stick", "P": "minecraft:dark_oak_planks", "I": "minecraft:iron_ingot"}),
        "leather": (["  L", "LLL", "IPI"], {"L": "minecraft:leather", "I": "minecraft:iron_ingot", "P": "minecraft:piston"}),
    }
    for style in ("office", "wooden", "leather"):
        name = style + "_swivel_chair"
        base, seat = chair_parts(style)
        main_tex = {"office": "block/chair_fabric", "wooden": "block/chair_wood", "leather": "block/chair_leather"}[style]
        G.emit("block", name + "_base", base, main_tex, "blocks", only=only)
        G.emit("block", name + "_seat", seat, main_tex, "blocks", only=only)
        G.emit("item", name, base + seat, main_tex, "items", CHAIR_DISPLAY, only=only)
        G.write_json(os.path.join(G.ASSETS, "blockstates", name + ".json"),
                     {"variants": {"": {"model": f"closelook:block/{name}_base"}}})
        loot(name)
        (axe if style == "wooden" else pickaxe).append("closelook:" + name)
        pattern, keys = recipes[style]
        recipe(name, {"type": "minecraft:crafting_shaped", "pattern": pattern,
                      "key": {k: {"item": v} for k, v in keys.items()}, "result": {"item": "closelook:" + name}})


# ----------------------------------------------------------------------------- lápis

def write_pencil():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # corpo amarelo na diagonal, ponta de madeira e grafite, borracha rosa com anel de metal
    d.line([(4, 12), (11, 5)], fill=(232, 186, 46, 255), width=2)
    d.line([(4, 11), (10, 5)], fill=(250, 210, 80, 255), width=1)
    d.line([(11, 5), (12, 4)], fill=(222, 184, 130, 255), width=2)
    d.point((13, 3), fill=(50, 46, 44, 255))
    d.line([(3, 13), (4, 12)], fill=(170, 170, 176, 255), width=2)
    d.line([(2, 14), (2, 14)], fill=(226, 120, 130, 255), width=2)
    tex("item/pencil", img)
    flat_item("pencil", "item/pencil")
    recipe("pencil", {"type": "minecraft:crafting_shapeless",
                      "ingredients": [{"item": "minecraft:stick"}, {"item": "minecraft:charcoal"}, {"item": "minecraft:yellow_dye"}],
                      "result": {"item": "closelook:pencil"}})


# ----------------------------------------------------------------------------- copos, xícaras e taça; coletor de amostras

def cup_elements(kind):
    G_, C, S = "block/cup_glass", "block/cup_ceramic", "block/cup_ceramic_shade"
    if kind == "drinking_glass":
        return [G.cube("fundo", (6.5, 0, 6.5), (9.5, 0.6, 9.5), G_),
                G.cube("parede_n", (6.5, 0.6, 6.5), (9.5, 5, 6.75), G_), G.cube("parede_s", (6.5, 0.6, 9.25), (9.5, 5, 9.5), G_),
                G.cube("parede_o", (6.5, 0.6, 6.75), (6.75, 5, 9.25), G_), G.cube("parede_l", (9.25, 0.6, 6.75), (9.5, 5, 9.25), G_)]
    if kind == "mug":
        return [G.cube("fundo", (6.2, 0, 6.2), (9.8, 0.6, 9.8), C),
                G.cube("parede_n", (6.2, 0.6, 6.2), (9.8, 4.5, 6.5), C), G.cube("parede_s", (6.2, 0.6, 9.5), (9.8, 4.5, 9.8), C),
                G.cube("parede_o", (6.2, 0.6, 6.5), (6.5, 4.5, 9.5), C), G.cube("parede_l", (9.5, 0.6, 6.5), (9.8, 4.5, 9.5), C),
                G.cube("asa_topo", (9.8, 3.2, 7.6), (11, 3.7, 8.4), S), G.cube("asa_lado", (10.5, 1.2, 7.6), (11, 3.2, 8.4), S),
                G.cube("asa_base", (9.8, 1.0, 7.6), (11, 1.5, 8.4), S)]
    if kind == "wine_glass":
        return [G.cube("pe", (6.75, 0, 6.75), (9.25, 0.4, 9.25), G_), G.cube("haste", (7.75, 0.4, 7.75), (8.25, 3.8, 8.25), G_),
                G.cube("fundo", (6.6, 3.8, 6.6), (9.4, 4.2, 9.4), G_),
                G.cube("parede_n", (6.5, 4.2, 6.5), (9.5, 7.4, 6.75), G_), G.cube("parede_s", (6.5, 4.2, 9.25), (9.5, 7.4, 9.5), G_),
                G.cube("parede_o", (6.5, 4.2, 6.75), (6.75, 7.4, 9.25), G_), G.cube("parede_l", (9.25, 4.2, 6.75), (9.5, 7.4, 9.25), G_)]
    if kind == "whisky_glass":
        # copo baixo e largo, de fundo grosso
        return [G.cube("fundo", (5.8, 0, 5.8), (10.2, 1.2, 10.2), G_),
                G.cube("parede_n", (5.8, 1.2, 5.8), (10.2, 3.6, 6.1), G_), G.cube("parede_s", (5.8, 1.2, 9.9), (10.2, 3.6, 10.2), G_),
                G.cube("parede_o", (5.8, 1.2, 6.1), (6.1, 3.6, 9.9), G_), G.cube("parede_l", (9.9, 1.2, 6.1), (10.2, 3.6, 9.9), G_)]
    # espresso_cup: pires e xícara pequena
    return [G.cube("pires", (5.5, 0, 5.5), (10.5, 0.4, 10.5), S),
            G.cube("fundo", (6.8, 0.4, 6.8), (9.2, 1.0, 9.2), C),
            G.cube("parede_n", (6.8, 1.0, 6.8), (9.2, 3.0, 7.0), C), G.cube("parede_s", (6.8, 1.0, 9.0), (9.2, 3.0, 9.2), C),
            G.cube("parede_o", (6.8, 1.0, 7.0), (7.0, 3.0, 9.0), C), G.cube("parede_l", (9.0, 1.0, 7.0), (9.2, 3.0, 9.0), C),
            G.cube("asa", (9.2, 1.4, 7.8), (10.0, 2.6, 8.2), S)]


CUP_ICONS = {
    # (contorno do recipiente, área do líquido, mancha do resto) em pixels do ícone 16x16
    "drinking_glass": ([(4, 3, 11, 14)], (5, 6, 10, 13), (5, 11, 10, 13)),
    "mug": ([(3, 5, 11, 14), (11, 7, 13, 11)], (4, 6, 10, 9), (4, 11, 10, 13)),
    "wine_glass": ([(4, 2, 11, 8), (7, 8, 8, 12), (5, 12, 10, 13)], (5, 4, 10, 7), (5, 6, 10, 7)),
    "espresso_cup": ([(5, 7, 11, 12), (11, 8, 12, 10), (2, 12, 14, 13)], (6, 8, 10, 10), (6, 10, 10, 11)),
    "whisky_glass": ([(3, 7, 12, 14)], (4, 9, 11, 12), (4, 11, 11, 12)),
}


def write_drinkware(only):
    glass = Image.new("RGBA", (16, 16), (225, 240, 245, 70))
    gp = glass.load()
    for i in range(16):
        gp[0, i] = gp[i, 0] = (250, 255, 255, 140)
    tex("block/cup_glass", glass)
    tex("block/cup_ceramic", noise((236, 232, 222), 331, 0.03))
    tex("block/cup_ceramic_shade", noise((210, 204, 192), 332, 0.03))
    liquid = noise((255, 255, 255), 333, 0.06)
    tex("entity/drink_liquid", liquid)
    for kind, (outline, area, stain) in CUP_ICONS.items():
        ceramic = kind in ("mug", "espresso_cup")
        base = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        d = ImageDraw.Draw(base)
        for r in outline:
            if ceramic:
                d.rectangle(r, fill=(236, 232, 222, 255), outline=(150, 146, 138, 255))
            else:
                d.rectangle(r, fill=(214, 232, 240, 110), outline=(170, 196, 208, 255))
        if ceramic:
            d.rectangle(area, fill=(70, 66, 60, 255))  # boca da xícara vista de cima (vazia)
        tex("item/" + kind, base)
        liq = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        ImageDraw.Draw(liq).rectangle(area, fill=(255, 255, 255, 235))
        tex("item/" + kind + "_liquid", liq)
        dirt = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        ImageDraw.Draw(dirt).rectangle(stain, fill=(255, 255, 255, 200))
        tex("item/" + kind + "_residue", dirt)
        G.write_json(os.path.join(G.ASSETS, "models", "item", kind + "_filled.json"), {
            "parent": "minecraft:item/generated", "textures": {"layer0": f"closelook:item/{kind}", "layer1": f"closelook:item/{kind}_liquid"}})
        G.write_json(os.path.join(G.ASSETS, "models", "item", kind + "_dirty.json"), {
            "parent": "minecraft:item/generated", "textures": {"layer0": f"closelook:item/{kind}", "layer1": f"closelook:item/{kind}_residue"}})
        G.write_json(os.path.join(G.ASSETS, "models", "item", kind + ".json"), {
            "parent": "minecraft:item/generated", "textures": {"layer0": f"closelook:item/{kind}"},
            "overrides": [{"predicate": {"closelook:liquid": 0.5}, "model": f"closelook:item/{kind}_dirty"},
                          {"predicate": {"closelook:liquid": 1}, "model": f"closelook:item/{kind}_filled"}]})
        G.emit("block", kind, cup_elements(kind), "block/cup_ceramic" if ceramic else "block/cup_glass", "blocks", only=only)
        path = os.path.join(G.ASSETS, "models", "block", kind + ".json")
        if os.path.exists(path):
            m = json.load(open(path, encoding="utf-8"))
            m["render_type"] = "minecraft:translucent"
            G.write_json(path, m)
    swab = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(swab)
    d.rectangle([4, 1, 11, 4], fill=(200, 60, 50, 255), outline=(140, 40, 34, 255))   # tampa do tubo
    d.rectangle([5, 4, 10, 14], fill=(220, 236, 242, 150), outline=(170, 196, 208, 255))
    d.line([(7, 5), (7, 11)], fill=(240, 236, 226, 255), width=2)                      # haste
    d.rectangle([6, 11, 8, 13], fill=(250, 250, 250, 255))                             # algodão
    tex("item/sample_collector", swab)
    flat_item("sample_collector", "item/sample_collector")
    recipe("drinking_glass", {"type": "minecraft:crafting_shaped", "pattern": ["P P", " P "],
                              "key": {"P": {"item": "minecraft:glass_pane"}}, "result": {"item": "closelook:drinking_glass", "count": 2}})
    recipe("wine_glass", {"type": "minecraft:crafting_shaped", "pattern": ["P P", " P ", " P "],
                          "key": {"P": {"item": "minecraft:glass_pane"}}, "result": {"item": "closelook:wine_glass", "count": 2}})
    recipe("whisky_glass", {"type": "minecraft:crafting_shaped", "pattern": ["P P", "PPP"],
                            "key": {"P": {"item": "minecraft:glass_pane"}}, "result": {"item": "closelook:whisky_glass", "count": 2}})
    recipe("mug", {"type": "minecraft:crafting_shaped", "pattern": ["T T", "TTT"],
                   "key": {"T": {"item": "minecraft:white_terracotta"}}, "result": {"item": "closelook:mug", "count": 2}})
    recipe("espresso_cup", {"type": "minecraft:crafting_shapeless",
                            "ingredients": [{"item": "minecraft:white_terracotta"}, {"item": "minecraft:bone_meal"}],
                            "result": {"item": "closelook:espresso_cup", "count": 2}})
    recipe("sample_collector", {"type": "minecraft:crafting_shapeless",
                                "ingredients": [{"item": "minecraft:stick"}, {"item": "minecraft:white_wool"}, {"item": "minecraft:glass_bottle"}],
                                "result": {"item": "closelook:sample_collector", "count": 4}})


# ----------------------------------------------------------------------------- laboratório

def lab_elements(working):
    M, D, Gl = "block/lab_metal", "block/lab_metal_dark", "block/lab_glass"
    S = "block/lab_screen_on" if working else "block/lab_screen_off"
    return [G.cube("base", (1, 0, 2), (15, 3, 14), D),
            G.cube("corpo", (2, 3, 3), (14, 9, 13), M),
            G.cube("tela", (3, 4.5, 2.6), (9, 8, 3), S),
            G.cube("porta_amostra", (10, 4.5, 2.6), (13, 6, 3), D),
            G.cube("tampa", (2, 9, 3), (14, 10, 13), D),
            G.cube("cupula", (5, 10, 5), (11, 13, 11), Gl),
            G.cube("tubo", (7.5, 10, 7.5), (8.5, 12.5, 8.5), "block/lab_liquid")]


def write_lab(only, loot):
    tex("block/lab_metal", noise((206, 210, 214), 341, 0.04))
    tex("block/lab_metal_dark", noise((70, 76, 84), 342, 0.05))
    glass = Image.new("RGBA", (16, 16), (200, 230, 240, 80))
    gp = glass.load()
    for i in range(16):
        gp[0, i] = gp[i, 0] = gp[15, i] = gp[i, 15] = (235, 250, 255, 170)
    tex("block/lab_glass", glass)
    tex("block/lab_liquid", noise((90, 200, 120), 343, 0.08))
    for on in (False, True):
        img = Image.new("RGBA", (16, 16), (20, 26, 30, 255))
        d = ImageDraw.Draw(img)
        d.rectangle([0, 0, 15, 15], outline=(110, 116, 124, 255))
        if on:
            for x in range(2, 14):
                y = 8 + int(3 * __import__("math").sin(x * 0.9))
                img.putpixel((x, y), (80, 240, 140, 255))
            d.rectangle([2, 12, 9, 13], fill=(60, 180, 240, 255))
        tex("block/lab_screen_" + ("on" if on else "off"), img)
    for on in (False, True):
        name = "lab_analyzer" + ("_working" if on else "")
        G.emit("block", name, lab_elements(on), "block/lab_metal", "blocks", only=only)
        path = os.path.join(G.ASSETS, "models", "block", name + ".json")
        if os.path.exists(path):
            m = json.load(open(path, encoding="utf-8"))
            m["render_type"] = "minecraft:translucent"
            G.write_json(path, m)
    rot = {"north": 0, "east": 90, "south": 180, "west": 270}
    G.write_json(os.path.join(G.ASSETS, "blockstates", "lab_analyzer.json"), {"variants": {
        f"facing={f},working={w}": dict({"model": "closelook:block/lab_analyzer" + ("_working" if w == "true" else "")},
                                       **({"y": r} if r else {}))
        for f, r in rot.items() for w in ("false", "true")}})
    G.write_json(os.path.join(G.ASSETS, "models", "item", "lab_analyzer.json"), {"parent": "closelook:block/lab_analyzer_working"})
    loot("lab_analyzer")
    # Recipientes de líquido do laboratório (tubo e frasco pequeno)
    vessels = {"test_tube": ([(6, 1, 9, 14)], (7, 6, 8, 13), (220, 236, 242, 130)),
               "seasoning_vial": ([(6, 3, 9, 4), (5, 5, 10, 13)], (6, 8, 9, 12), (200, 222, 232, 140))}
    for name, (outline, area, glass_col) in vessels.items():
        base = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        d = ImageDraw.Draw(base)
        for r in outline:
            d.rectangle(r, fill=glass_col, outline=(160, 190, 204, 255))
        if name == "seasoning_vial":
            d.rectangle([6, 1, 9, 2], fill=(120, 80, 50, 255))   # rolha
        else:
            d.rectangle([5, 1, 10, 1], fill=(170, 196, 208, 255))  # borda
        tex("item/" + name, base)
        liq = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        ImageDraw.Draw(liq).rectangle(area, fill=(255, 255, 255, 235))
        tex("item/" + name + "_liquid", liq)
        G.write_json(os.path.join(G.ASSETS, "models", "item", name + "_filled.json"), {
            "parent": "minecraft:item/generated", "textures": {"layer0": f"closelook:item/{name}", "layer1": f"closelook:item/{name}_liquid"}})
        G.write_json(os.path.join(G.ASSETS, "models", "item", name + ".json"), {
            "parent": "minecraft:item/generated", "textures": {"layer0": f"closelook:item/{name}"},
            "overrides": [{"predicate": {"closelook:liquid": 1}, "model": f"closelook:item/{name}_filled"}]})
    recipe("test_tube", {"type": "minecraft:crafting_shaped", "pattern": ["G", "G"],
                         "key": {"G": {"item": "minecraft:glass_pane"}}, "result": {"item": "closelook:test_tube", "count": 3}})
    recipe("seasoning_vial", {"type": "minecraft:crafting_shapeless",
                              "ingredients": [{"item": "minecraft:glass_bottle"}, {"tag": "minecraft:planks"}],
                              "result": {"item": "closelook:seasoning_vial", "count": 2}})
    # Amostra (saquinho lacrado com etiqueta) e laudo
    s = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(s)
    d.rectangle([3, 2, 12, 14], fill=(226, 236, 240, 170), outline=(150, 170, 180, 255))
    d.rectangle([3, 2, 12, 3], fill=(200, 60, 50, 255))
    d.rectangle([5, 8, 10, 11], fill=(250, 246, 230, 255), outline=(120, 110, 90, 255))
    d.line([(6, 9), (9, 9)], fill=(60, 60, 60, 255))
    tex("item/sample", s)
    flat_item("sample", "item/sample")
    r = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(r)
    d.rectangle([3, 1, 12, 14], fill=(244, 238, 222, 255), outline=(150, 140, 120, 255))
    cols = [(216, 58, 52), (76, 175, 80), (58, 100, 216), (235, 203, 58)]
    for i, c in enumerate(cols):
        d.rectangle([5 + i * 2, 3, 5 + i * 2, 4], fill=c + (255,))
    for y in (7, 9, 11):
        d.line([(5, y), (10, y)], fill=(90, 84, 74, 255))
    tex("item/lab_report", r)
    flat_item("lab_report", "item/lab_report")
    # Modelo editável do visualizador (datapack): bolinha 7x7 em (0,0), nó 11x11 em (0,8), cores em (12..15,0)
    t = Image.new("RGBA", (16, 19), (0, 0, 0, 0))

    def circle(ox, oy, size):
        c, rad = (size - 1) / 2.0, size / 2.0
        for y in range(size):
            for x in range(size):
                dd = ((x - c) ** 2 + (y - c) ** 2) ** 0.5
                if dd > rad - 0.2:
                    continue
                edge = dd > rad - 1.3
                light = x + y < size - 2 and dd < rad - 1.8
                v = 0x90 if edge else 0xFF if light else 0xD8
                t.putpixel((ox + x, oy + y), (v, v, v, 255))
    circle(0, 0, 7)
    circle(0, 8, 11)
    t.putpixel((12, 0), (0x5A, 0x4E, 0x3C, 255))
    t.putpixel((13, 0), (0xF4, 0xEE, 0xDF, 255))
    t.putpixel((14, 0), (0x2A, 0x26, 0x22, 255))
    t.putpixel((15, 0), (0xB8, 0xAC, 0x94, 255))
    out = os.path.join(DATA, "lab")
    os.makedirs(out, exist_ok=True)
    t.save(os.path.join(out, "visualizer.png"))
    src = os.path.join(os.path.dirname(__file__), "..", "textures_src")
    os.makedirs(src, exist_ok=True)
    t.save(os.path.join(src, "lab_visualizer_template.png"))


def write_all(only, loot, axe, pickaxe):
    write_frames()
    write_lamp(only, loot)
    write_chairs(only, loot, axe, pickaxe)
    write_pencil()
    write_drinkware(only)
    pickaxe.append("lab_analyzer")
    write_lab(only, loot)
