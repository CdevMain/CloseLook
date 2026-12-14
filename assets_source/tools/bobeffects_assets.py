"""Bob Effects: óculos (modelo, texturas, ícones), ícones dos sintomas, textos, receitas e o programa do shader.

Rode nesta pasta: python bobeffects_assets.py
Escreve em bobeffects/resources e o .bbmodel editável em assets_source/blockbench/items. O desenho dos efeitos de tela é o
arquivo bobeffects/resources/assets/bobeffects/shaders/program/vision.fsh, editado à mão.
"""
import json
import os

from PIL import Image, ImageDraw

import generate_assets as G
import tableware_assets as TW

OUT = os.path.join(G.ROOT, "bobeffects", "resources")
A = os.path.join(OUT, "assets", "bobeffects")
CLEAR = (0, 0, 0, 0)


def write(path, data):
    p = os.path.join(OUT, path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)


def png(img, path):
    p = os.path.join(A, "textures", path + ".png")
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)


# ------------------------------------------------------------------ óculos
def glasses():
    frame = Image.new("RGBA", (16, 16), (236, 236, 236, 255))
    d = ImageDraw.Draw(frame)
    for i in range(16):
        d.point((i, 0), fill=(255, 255, 255, 255))
        d.point((i, 15), fill=(206, 206, 206, 255))
    png(frame, "item/glasses_frame")
    lens = Image.new("RGBA", (16, 16), (206, 230, 240, 58))
    d = ImageDraw.Draw(lens)
    d.line([(3, 9), (8, 4)], fill=(255, 255, 255, 170))
    d.line([(4, 9), (8, 5)], fill=(255, 255, 255, 120))
    png(lens, "item/glasses_lens")
    cord = Image.new("RGBA", (16, 16), (222, 214, 196, 255))
    for i in range(0, 16, 2):
        ImageDraw.Draw(cord).line([(i, 0), (i, 15)], fill=(190, 180, 158, 255))
    png(cord, "item/glasses_cord")
    # ícone: armação (tingida) por baixo, lentes e cordão por cima
    rim = Image.new("RGBA", (16, 16), CLEAR)
    d = ImageDraw.Draw(rim)
    W, M, L = (255, 255, 255, 255), (214, 214, 214, 255), (176, 176, 176, 255)
    for x in (1, 9):
        d.rectangle([x, 6, x + 5, 11], outline=W)
        d.line([(x, 11), (x + 5, 11)], fill=M)
        for q in ((x, 6), (x + 5, 6), (x, 11), (x + 5, 11)):
            d.point(q, fill=CLEAR)
    d.line([(7, 7), (8, 7)], fill=W)
    d.line([(0, 7), (0, 8)], fill=L)
    d.line([(15, 7), (15, 8)], fill=L)
    d.point((1, 5), fill=L)
    d.point((14, 5), fill=L)
    d.point((2, 4), fill=L)
    d.point((13, 4), fill=L)
    png(rim, "item/glasses")
    glass = Image.new("RGBA", (16, 16), CLEAR)
    d = ImageDraw.Draw(glass)
    for x in (2, 10):
        d.rectangle([x, 7, x + 3, 10], fill=(178, 218, 236, 150))
        d.point((x + 1, 8), fill=(255, 255, 255, 230))
        d.point((x + 2, 7), fill=(255, 255, 255, 230))
    png(glass, "item/glasses_glass")
    strap = glass.copy()
    d = ImageDraw.Draw(strap)
    for q in ((3, 3), (4, 2), (5, 2), (6, 1), (7, 1), (8, 1), (9, 1), (10, 2), (11, 2), (12, 3)):
        d.point(q, fill=(226, 218, 198, 255))
    for q in ((4, 3), (6, 2), (8, 2), (9, 2), (11, 3)):
        d.point(q, fill=(176, 166, 142, 255))
    png(strap, "item/glasses_glass_strap")

    # na cabeça: 16 unidades valem 10 pixels da pele; o rosto vai de 1,6 a 14,4 e os olhos ficam na altura 7,2
    F, V, C = "item/glasses_frame", "item/glasses_lens", "item/glasses_cord"
    cube = G.cube
    parts = []
    for side, x0 in (("e", 2.2), ("d", 8.9)):
        x1 = x0 + 4.9
        parts += [cube("aro_cima_" + side, (x0, 9.2, 0), (x1, 9.8, 0.7), F), cube("aro_baixo_" + side, (x0, 5, 0), (x1, 5.6, 0.7), F),
                  cube("aro_o_" + side, (x0, 5.6, 0), (x0 + 0.6, 9.2, 0.7), F), cube("aro_l_" + side, (x1 - 0.6, 5.6, 0), (x1, 9.2, 0.7), F),
                  cube("lente_" + side, (x0 + 0.6, 5.6, 0.25), (x1 - 0.6, 9.2, 0.45), V, full_uv=["north", "south"])]
    parts += [cube("ponte", (7.1, 8, 0), (8.9, 8.7, 0.6), F), cube("canto_e", (0.1, 8.4, 0), (2.2, 9.2, 0.7), F), cube("canto_d", (13.8, 8.4, 0), (15.9, 9.2, 0.7), F),
              cube("haste_e", (0.1, 8.4, 0.7), (0.7, 9.1, 9.6), F), cube("haste_d", (15.3, 8.4, 0.7), (15.9, 9.1, 9.6), F),
              cube("ponta_e", (0.1, 7.1, 9), (0.7, 8.4, 9.6), F), cube("ponta_d", (15.3, 7.1, 9), (15.9, 8.4, 9.6), F)]
    cord_parts = [cube("cordao_e", (0.2, 6.9, 9.4), (0.6, 7.3, 15.8), C), cube("cordao_d", (15.4, 6.9, 9.4), (15.8, 7.3, 15.8), C),
                  cube("cordao_t", (0.2, 6.9, 15.4), (15.8, 7.3, 15.8), C)]
    G.TEXTURES[F] = lambda: frame
    G.TEXTURES[V] = lambda: lens
    G.TEXTURES[C] = lambda: cord
    hand = {"thirdperson_righthand": {"rotation": [0, 180, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
            "thirdperson_lefthand": {"rotation": [0, 180, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
            "firstperson_righthand": {"rotation": [0, 150, 0], "translation": [0, 3, 0], "scale": [0.6, 0.6, 0.6]},
            "firstperson_lefthand": {"rotation": [0, 150, 0], "translation": [0, 3, 0], "scale": [0.6, 0.6, 0.6]},
            "ground": {"translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]}, "fixed": {"scale": [0.8, 0.8, 0.8]},
            "head": {"scale": [1, 1, 1]}}
    for name, els, flat in (("glasses", parts, "glasses_glass"), ("glasses_strap", parts + cord_parts, "glasses_glass_strap")):
        G.emit("item", name + "_worn", els, F, "items", hand)
        worn = os.path.join(A, "models", "item", name + "_worn.json")
        m = json.load(open(worn, encoding="utf-8"))
        m["render_type"] = "minecraft:translucent"
        keys = {k for k, v in m["textures"].items() if v.endswith("glasses_frame") and k != "particle"}
        for e in m["elements"]:
            for f in e["faces"].values():
                if f["texture"].lstrip("#") in keys:
                    f["tintindex"] = 0
        json.dump(m, open(worn, "w", encoding="utf-8", newline="\n"), indent=2)
        icon = {"parent": "item/generated", "textures": {"layer0": "bobeffects:item/glasses", "layer1": "bobeffects:item/" + flat}}
        sep = {"loader": "forge:separate_transforms", "gui_light": "front", "base": {"parent": f"bobeffects:item/{name}_worn"}, "perspectives": {"gui": icon}}
        if name == "glasses":
            sep["overrides"] = [{"predicate": {"bobeffects:strap": 1}, "model": "bobeffects:item/glasses_strap"}]
        write(f"assets/bobeffects/models/item/{name}.json", sep)


# ------------------------------------------------------------------ ícones dos sintomas (18 x 18)
def symptoms():
    def new():
        i = Image.new("RGBA", (18, 18), CLEAR)
        return i, ImageDraw.Draw(i)

    O = (30, 26, 30, 255)
    # miopia: olho com o contorno borrado
    i, d = new()
    for y, (a, b) in {6: (6, 11), 7: (4, 13), 8: (2, 15), 9: (2, 15), 10: (4, 13), 11: (6, 11)}.items():
        d.line([(a, y), (b, y)], fill=(238, 242, 246, 255))
    for q in ((5, 6), (12, 6), (3, 7), (14, 7), (1, 8), (16, 8), (1, 9), (16, 9), (3, 10), (14, 10), (5, 11), (12, 11)):
        d.point(q, fill=(157, 180, 200, 150))
    d.line([(6, 5), (11, 5)], fill=(157, 180, 200, 200))
    d.line([(6, 12), (11, 12)], fill=(157, 180, 200, 200))
    d.rectangle([7, 7, 10, 10], fill=(84, 132, 176, 255))
    d.rectangle([8, 8, 9, 9], fill=O)
    d.point((10, 7), fill=(255, 255, 255, 255))
    png(i, "mob_effect/myopia")
    # febre: termômetro
    i, d = new()
    d.rectangle([7, 1, 10, 11], fill=(236, 240, 244, 255), outline=O)
    d.rectangle([5, 11, 12, 16], fill=(214, 62, 44, 255), outline=O)
    d.rectangle([8, 4, 9, 12], fill=(224, 74, 50, 255))
    d.point((7, 13), fill=(255, 170, 140, 255))
    for y in (4, 6, 8):
        d.line([(12, y), (13, y)], fill=(238, 150, 80, 255))
    png(i, "mob_effect/fever")
    # tontura: espiral
    i, d = new()
    c = (182, 150, 232, 255)
    for a in ([(3, 3), (14, 3)], [(14, 3), (14, 14)], [(14, 14), (4, 14)], [(4, 14), (4, 6)], [(4, 6), (11, 6)], [(11, 6), (11, 11)], [(11, 11), (7, 11)], [(7, 11), (7, 9)], [(7, 9), (8, 9)]):
        d.line(a, fill=c)
    for q in ((3, 3), (14, 3), (14, 14), (4, 14), (4, 6), (11, 6), (11, 11), (7, 11)):
        d.point(q, fill=(126, 98, 180, 255))
    png(i, "mob_effect/dizziness")
    # dor: raio sobre o coração
    i, d = new()
    for y, rows in {4: [(3, 6), (11, 14)], 5: [(2, 7), (10, 15)], 6: [(2, 15)], 7: [(2, 15)], 8: [(2, 15)], 9: [(3, 14)], 10: [(4, 13)], 11: [(5, 12)], 12: [(6, 11)], 13: [(7, 10)], 14: [(8, 9)]}.items():
        for a, b in rows:
            d.line([(a, y), (b, y)], fill=(176, 36, 40, 255))
    d.point((4, 5), fill=(236, 120, 116, 255))
    d.point((3, 6), fill=(236, 120, 116, 255))
    d.line([(10, 3), (7, 8), (10, 8), (7, 13)], fill=(252, 226, 120, 255))
    png(i, "mob_effect/pain")
    # quase desmaio: olho fechado e zzz apagado
    i, d = new()
    for q in ((3, 8), (4, 9), (5, 10), (6, 10), (7, 11), (8, 11), (9, 11), (10, 11), (11, 10), (12, 10), (13, 9), (14, 8)):
        d.point(q, fill=(206, 202, 214, 255))
    for a in ([(5, 12), (4, 13)], [(8, 13), (8, 14)], [(12, 12), (13, 13)]):
        d.line(a, fill=(150, 146, 160, 255))
    d.line([(4, 5), (13, 5)], fill=(92, 88, 102, 255))
    d.line([(6, 3), (11, 3)], fill=(92, 88, 102, 160))
    png(i, "mob_effect/faintness")
    # calafrio: floco
    i, d = new()
    c, e = (170, 222, 246, 255), (232, 248, 255, 255)
    d.line([(8, 1), (8, 16)], fill=c)
    d.line([(1, 8), (16, 8)], fill=c)
    d.line([(3, 3), (13, 13)], fill=c)
    d.line([(13, 3), (3, 13)], fill=c)
    for q in ((7, 3), (9, 3), (7, 14), (9, 14), (3, 7), (3, 9), (14, 7), (14, 9), (8, 8)):
        d.point(q, fill=e)
    png(i, "mob_effect/chills")
    # bebedeira: caneca com espuma e bolhas
    i, d = new()
    d.rectangle([3, 6, 11, 16], fill=(224, 160, 48, 255), outline=O)
    d.rectangle([12, 8, 14, 13], outline=O)
    d.rectangle([12, 9, 13, 12], fill=CLEAR)
    d.rectangle([3, 4, 11, 7], fill=(250, 246, 232, 255), outline=O)
    d.line([(4, 7), (10, 7)], fill=(250, 246, 232, 255))
    d.line([(5, 9), (5, 14)], fill=(250, 206, 110, 255))
    d.point((8, 10), fill=(255, 232, 170, 255))
    d.point((9, 13), fill=(255, 232, 170, 255))
    for q in ((6, 1), (9, 2), (13, 4)):
        d.point(q, fill=(250, 226, 150, 255))
    png(i, "mob_effect/drunk")
    # pânico: coração apertado com raios em volta
    i, d = new()
    for y, rows in {6: [(5, 7), (10, 12)], 7: [(4, 13)], 8: [(4, 13)], 9: [(5, 12)], 10: [(6, 11)], 11: [(7, 10)], 12: [(8, 9)]}.items():
        for a, b in rows:
            d.line([(a, y), (b, y)], fill=(206, 50, 58, 255))
    d.point((6, 7), fill=(255, 168, 168, 255))
    for a in ([(1, 2), (3, 4)], [(16, 2), (14, 4)], [(8, 1), (8, 3)], [(1, 14), (3, 12)], [(16, 14), (14, 12)], [(8, 15), (8, 16)]):
        d.line(a, fill=(226, 226, 238, 255))
    png(i, "mob_effect/panic")
    # calmaria: folha
    i, d = new()
    leaf_shape(d, 1, 1)
    png(i, "mob_effect/calm")
    # euforia: balinha sorrindo
    i, d = new()
    d.ellipse([3, 3, 14, 14], fill=(236, 110, 182, 255), outline=(150, 48, 108, 255))
    d.line([(5, 5), (7, 4)], fill=(255, 206, 232, 255))
    for q in ((6, 7), (11, 7)):
        d.rectangle([q[0], q[1], q[0], q[1] + 1], fill=(90, 24, 62, 255))
    d.line([(6, 10), (7, 11), (10, 11), (11, 10)], fill=(90, 24, 62, 255))
    png(i, "mob_effect/euphoria")
    # alucinação: olho com anéis de cores
    i, d = new()
    for r, c in ((7, (232, 70, 90)), (6, (240, 168, 60)), (5, (96, 206, 120)), (4, (70, 160, 232)), (3, (150, 92, 226))):
        d.ellipse([8.5 - r, 8.5 - r, 8.5 + r, 8.5 + r], fill=c + (255,))
    d.ellipse([7, 7, 10, 10], fill=(250, 250, 255, 255))
    d.rectangle([8, 8, 9, 9], fill=O)
    png(i, "mob_effect/hallucination")
    # dependência: um elo de corrente fechado em volta da cor da substância
    for name, c in (("leaf", (127, 181, 154)), ("candy", (232, 106, 176)), ("crystal", (150, 108, 232)), ("alcohol", (216, 162, 60)), ("medicine", (236, 240, 246))):
        i, d = new()
        M, L = (150, 156, 170, 255), (214, 220, 232, 255)
        d.ellipse([2, 2, 15, 15], outline=O)
        d.ellipse([3, 3, 14, 14], outline=M, width=2)
        d.arc([3, 3, 14, 14], 180, 300, fill=L)
        d.rectangle([7, 6, 10, 11], fill=c + (255,))
        d.rectangle([6, 7, 11, 10], fill=c + (255,))
        d.point((7, 7), fill=(255, 255, 255, 255))
        png(i, f"mob_effect/{name}_dependence")


# ------------------------------------------------------------------ a planta e o que se faz com ela
G1, G2, G3, G4 = (46, 84, 66, 255), (78, 132, 100, 255), (122, 176, 142, 255), (196, 228, 208, 255)


def leaf_shape(d, x, y, dark=G1, mid=G2, light=G3, pale=G4):
    """Folha de cinco pontas, 15 x 15, com a ponta para cima."""
    blades = [((7, 14), (7, 0)), ((7, 12), (1, 5)), ((7, 12), (13, 5)), ((7, 13), (2, 11)), ((7, 13), (12, 11))]
    for a, b in blades:
        d.line([(x + a[0], y + a[1]), (x + b[0], y + b[1])], fill=dark, width=3)
    for a, b in blades:
        d.line([(x + a[0], y + a[1]), (x + b[0], y + b[1])], fill=mid, width=2)
    for a, b in blades[:3]:
        d.line([(x + a[0], y + a[1] - 2), (x + b[0], y + b[1] + 1)], fill=light)
    for q in ((7, 2), (2, 6), (12, 6)):
        d.point((x + q[0], y + q[1]), fill=pale)


def small_leaf(d, x, y, flip=False, size=3):
    """Raminho de três pontas, para o arbusto."""
    s = -1 if flip else 1
    for k in range(size):
        d.point((x + s * k, y - k), fill=G2)
        d.point((x + s * (k + 1), y - k), fill=G3)
        d.point((x + s * k, y - k + 1), fill=G1)
    d.point((x + s * size, y - size), fill=G4)


def plant():
    def new():
        i = Image.new("RGBA", (16, 16), CLEAR)
        return i, ImageDraw.Draw(i)

    stages = [(6, [(7, 13, 0), (8, 13, 1), (7, 11, 1)]),
              (10, [(7, 13, 0), (8, 13, 1), (7, 11, 0), (8, 10, 1), (8, 8, 0)]),
              (14, [(7, 14, 0), (8, 14, 1), (7, 12, 0), (8, 11, 1), (7, 9, 0), (8, 8, 1), (7, 6, 0), (8, 5, 1), (4, 10, 1), (11, 10, 0)]),
              (15, [(7, 14, 0), (8, 14, 1), (7, 12, 0), (8, 12, 1), (7, 10, 0), (8, 9, 1), (7, 7, 0), (8, 7, 1), (7, 5, 0), (8, 4, 1),
                    (4, 12, 1), (11, 12, 0), (4, 8, 1), (11, 8, 0), (5, 4, 1), (10, 4, 0)])]
    for n, (h, leaves) in enumerate(stages):
        i, d = new()
        for y in range(16 - h, 16):
            d.point((7 + (y // 4) % 2, y), fill=(92, 104, 62, 255))
        for x, y, f in leaves:
            small_leaf(d, x, y, bool(f), 4 if n > 1 else 3)
        if n == 3:
            # madura: pontas com a "névoa" clara
            for q in ((7, 0), (8, 1), (2, 5), (13, 5), (3, 9), (12, 9), (11, 2), (4, 2)):
                d.point(q, fill=(226, 240, 250, 255))
                d.point((q[0], min(15, q[1] + 1)), fill=(176, 206, 222, 255))
        png(i, f"block/mist_bush_stage{n}")
        write(f"assets/bobeffects/models/block/mist_bush_stage{n}.json", {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout",
                                                                         "textures": {"cross": f"bobeffects:block/mist_bush_stage{n}"}})
    write("assets/bobeffects/blockstates/mist_bush.json", {"variants": {f"age={n}": {"model": f"bobeffects:block/mist_bush_stage{n}"} for n in range(4)}})

    i, d = new()
    leaf_shape(d, 0, 0)
    png(i, "item/mistleaf")
    # fumo: folhas secas, picadas, num montinho
    i, d = new()
    B1, B2, B3, B4 = (84, 62, 34, 255), (122, 94, 50, 255), (160, 130, 72, 255), (198, 174, 112, 255)
    for y, (a, b) in {6: (6, 9), 7: (5, 11), 8: (4, 12), 9: (3, 12), 10: (2, 13), 11: (2, 14), 12: (1, 14), 13: (2, 13)}.items():
        for x in range(a, b + 1):
            d.point((x, y), fill=(B1, B2, B3, B2, B4)[(x * 7 + y * 5) % 5])
        d.point((a, y), fill=B1)
        d.point((b, y), fill=B1)
    for a in ([(4, 5), (6, 6)], [(11, 5), (9, 7)], [(7, 4), (8, 6)]):
        d.line(a, fill=B3)
    png(i, "item/dried_mistleaf")
    i, d = new()
    for k in range(9):
        x, y = 3 + k, 12 - k
        d.point((x - 1, y), fill=(196, 190, 176, 255))
        d.point((x, y), fill=(250, 248, 240, 255))
        d.point((x, y + 1), fill=(226, 222, 210, 255))
        d.point((x + 1, y + 1), fill=(170, 164, 150, 255))
    for q, c in (((2, 13), B2), ((3, 13), B3), ((2, 12), B2), ((12, 3), (236, 110, 48, 255)), ((11, 3), (206, 84, 36, 255)), ((12, 4), (120, 112, 104, 255)), ((13, 3), (150, 142, 132, 255))):
        d.point(q, fill=c)
    png(i, "item/cigarette")
    # bolinho de chocolate com a folha por cima
    i, d = new()
    d.polygon([(1, 8), (8, 5), (14, 8), (7, 11)], fill=(112, 70, 44, 255))
    d.polygon([(1, 8), (7, 11), (7, 14), (1, 11)], fill=(74, 44, 28, 255))
    d.polygon([(7, 11), (14, 8), (14, 11), (7, 14)], fill=(92, 56, 36, 255))
    for q in ((4, 8), (10, 7), (11, 9), (6, 9)):
        d.point(q, fill=(146, 96, 62, 255))
    for q in ((3, 11), (9, 12), (12, 10)):
        d.point(q, fill=(56, 32, 20, 255))
    for a in ([(8, 8), (8, 4)], [(8, 8), (5, 6)], [(8, 8), (11, 5)]):
        d.line(a, fill=G2)
    for q in ((8, 4), (5, 6), (11, 5)):
        d.point(q, fill=G4)
    png(i, "item/mist_brownie")
    # crepe dobrado em triângulo, com o recheio aparecendo
    i, d = new()
    d.polygon([(1, 5), (14, 3), (8, 14)], fill=(232, 190, 112, 255), outline=(168, 118, 56, 255))
    d.line([(3, 5), (13, 4)], fill=(250, 226, 164, 255))
    d.line([(2, 4), (13, 2)], fill=G2)
    for x in (3, 6, 9, 12):
        d.point((x, 3), fill=G4)
    for q in ((5, 7), (9, 6), (8, 9), (10, 8), (7, 11)):
        d.point(q, fill=(196, 142, 70, 255))
    png(i, "item/mist_crepe")
    # balinha: comprimido rosa com um coração marcado
    i, d = new()
    d.ellipse([3, 4, 13, 13], fill=(170, 62, 126, 255))
    d.ellipse([2, 3, 12, 12], fill=(240, 128, 192, 255), outline=(186, 74, 140, 255))
    d.line([(4, 5), (6, 4)], fill=(255, 214, 236, 255))
    for q in ((5, 7), (6, 6), (7, 7), (8, 6), (9, 7), (6, 8), (7, 9), (8, 8), (7, 8)):
        d.point(q, fill=(196, 78, 146, 255))
    png(i, "item/candy")
    # cristal: três pontas lilases
    i, d = new()
    for a, dark, mid in (([(3, 13), (2, 7), (4, 4), (6, 8), (6, 13)], (86, 56, 160), (150, 112, 226)), ([(10, 13), (10, 8), (13, 5), (14, 9), (13, 13)], (86, 56, 160), (160, 124, 232)),
                         ([(5, 14), (5, 5), (8, 1), (11, 5), (11, 14)], (96, 62, 178), (182, 150, 246))):
        d.polygon(a, fill=mid + (255,), outline=dark + (255,))
    d.line([(8, 3), (8, 13)], fill=(224, 206, 255, 255))
    d.line([(7, 5), (7, 12)], fill=(246, 240, 255, 255))
    d.line([(10, 6), (10, 13)], fill=(130, 94, 210, 255))
    png(i, "item/crystal")
    for n in ("mistleaf", "dried_mistleaf", "mist_brownie", "mist_crepe", "candy", "crystal"):
        write(f"assets/bobeffects/models/item/{n}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"bobeffects:item/{n}"}})

    smoking()

    R = "data/bobeffects/recipes/"
    item = lambda n: {"item": n}
    for suffix, kind, time in (("", "smelting", 200), ("_smoking", "smoking", 100), ("_campfire", "campfire_cooking", 600)):
        write(R + f"dried_mistleaf{suffix}.json", {"type": "minecraft:" + kind, "category": "misc", "ingredient": item("bobeffects:mistleaf"),
                                                  "result": "bobeffects:dried_mistleaf", "experience": 0.1, "cookingtime": time})
    shapeless = lambda n, result, count, *parts: write(R + n + ".json", {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [item(p) for p in parts],
                                                                         "result": {"item": result, "count": count}})
    # a seda; o cigarro não tem receita: enrola-se na mão
    shapeless("rolling_paper", "bobeffects:rolling_paper", 8, "minecraft:paper", "minecraft:sugar_cane")
    shapeless("mist_brownie", "bobeffects:mist_brownie", 2, "bobeffects:mistleaf", "minecraft:cocoa_beans", "minecraft:wheat", "minecraft:sugar")
    shapeless("mist_crepe", "bobeffects:mist_crepe", 2, "bobeffects:mistleaf", "minecraft:egg", "minecraft:wheat", "minecraft:wheat")
    write("data/closelook/tags/items/placeable.json", {"replace": False, "values": ["bobeffects:" + n for n in
                                                       ("mistleaf", "dried_mistleaf", "rolling_paper", "mist_brownie", "mist_crepe", "candy", "crystal", "glasses")]})
    age = lambda n: {"condition": "minecraft:block_state_property", "block": "bobeffects:mist_bush", "properties": {"age": str(n)}}
    pool = lambda n, a, b: {"rolls": 1, "conditions": [age(n)], "entries": [{"type": "minecraft:item", "name": "bobeffects:mistleaf", "functions": [
        {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": a, "max": b}}]}]}
    write("data/bobeffects/loot_tables/blocks/mist_bush.json", {"type": "minecraft:block", "pools": [pool(0, 1, 1), pool(1, 1, 1), pool(2, 1, 2), pool(3, 2, 3)]})
    # nasce, rara, nas florestas novas
    write("data/bobeffects/worldgen/configured_feature/wild_mist_bush.json", {"type": "minecraft:random_patch", "config": {"tries": 24, "xz_spread": 4, "y_spread": 2, "feature": {
        "feature": {"type": "minecraft:simple_block", "config": {"to_place": {"type": "minecraft:simple_state_provider", "state": {"Name": "bobeffects:mist_bush", "Properties": {"age": "3"}}}}},
        "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"}, {"type": "minecraft:matching_blocks", "blocks": "minecraft:grass_block", "offset": [0, -1, 0]}]}}]}}})
    write("data/bobeffects/worldgen/placed_feature/wild_mist_bush.json", {"feature": "bobeffects:wild_mist_bush", "placement": [
        {"type": "minecraft:rarity_filter", "chance": 60}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]})
    write("data/bobeffects/forge/biome_modifier/wild_mist_bush.json", {"type": "forge:add_features", "biomes": "#minecraft:is_forest",
                                                                       "features": "bobeffects:wild_mist_bush", "step": "vegetal_decoration"})



def smoking():
    """Cigarro, bituca e seda em 3D. Editáveis em assets_source/blockbench."""
    def speckled(base, spots, seed):
        i = Image.new("RGBA", (16, 16), base)
        d = ImageDraw.Draw(i)
        for n in range(44):
            d.point(((n * 7 + seed) % 16, (n * 11 + seed * 3 + n // 5) % 16), fill=spots[n % len(spots)])
        return i

    png(speckled((244, 241, 230, 255), [(232, 228, 214, 255), (250, 248, 240, 255)], 3), "item/joint_paper")
    png(speckled((122, 94, 50, 255), [(84, 62, 34, 255), (160, 130, 72, 255), (104, 112, 62, 255)], 5), "item/joint_filling")
    png(speckled((206, 178, 126, 255), [(190, 160, 108, 255), (220, 196, 148, 255)], 2), "item/joint_tip")
    png(speckled((255, 110, 30, 255), [(255, 190, 80, 255), (170, 66, 26, 255)], 4), "item/joint_ember")
    png(speckled((136, 132, 126, 255), [(104, 100, 96, 255), (172, 168, 160, 255)], 6), "item/joint_ash")
    P, F, T, E, A_ = ("item/joint_" + n for n in ("paper", "filling", "tip", "ember", "ash"))
    for n in (P, F, T, E, A_):
        G.TEXTURES[n] = lambda n=n: Image.open(os.path.join(A, "textures", n + ".png")).convert("RGBA")
    cube = G.cube

    def tube(x, y, z0, z1, r, tex, name, **faces):
        return cube(name, (x - r, y - r, z0), (x + r, y + r, z1), tex, faces=faces or None)

    def cigarette(y, start, ahead):
        """De {start} (o lado que queima) até a boca; {ahead}: o que vai na frente."""
        out = [tube(8, y, start, 9.6, 0.4, P, "papel"), tube(8, y, 9.6, 10.6, 0.36, T, "piteira")]
        z = start
        for name, size, r, tex in ahead:
            out.append(tube(8, y, z - size, z, r, tex, name))
            z -= size
        return out

    new_ = [("fumo", 0.2, 0.3, F)]
    lit = [("cinza", 0.5, 0.37, A_), ("brasa", 0.3, 0.33, E)]
    for kind, name, y in (("item", "cigarette%s_hand", 8), ("block", "cigarette%s_lying", 0.4)):
        folder, disp = ("items", TW.HAND_DISPLAY) if kind == "item" else ("blocks", None)
        # deitados, o lado aceso fica onde o do charuto fica: a fumaça sai do lugar certo
        z = 2.4 if kind == "item" else 5.6
        shift = 0 if kind == "item" else 0.6
        for suffix, start, ahead in (("", z, new_), ("_lit", z + 0.6, lit)):
            els = cigarette(y, start, ahead)
            G.emit(kind, name % suffix, G.shift(els, dz=shift) if shift else els, P, folder, disp)
        stub = [tube(8, y, 8.2, 9.2, 0.4, P, "papel"), tube(8, y, 9.2, 10.2, 0.36, T, "piteira"), tube(8, y, 7.9, 8.2, 0.37, A_, "cinza")]
        G.emit(kind, name % "_butt", stub if kind == "item" else G.shift(stub, dz=-0.6), P, folder, disp)

    # a seda: 0 fechada na mão; 1 a 5 recebendo o fumo, dobrando e fechando
    def turned(c, side, angle, y=7.9):
        c["rotation"] = {"origin": [8 + side, y, 8], "axis": "z", "angle": angle}
        return c

    flat = [cube("seda", (5.6, 7.9, 3), (10.4, 8, 13), P)]
    def wings(w, angle):
        return [cube("fundo", (8 - w, 7.9, 3), (8 + w, 8, 13), P),
                turned(cube("aba_l", (8 + w, 7.9, 3), (10.4, 8, 13), P), w, angle), turned(cube("aba_o", (5.6, 7.9, 3), (8 - w, 8, 13), P), -w, -angle)]
    stages = [flat,
              flat + [cube("fumo", (7.5, 8, 5), (8.6, 8.35, 8), F), cube("fumo2", (7.3, 8, 8.5), (8.4, 8.3, 10.5), F)],
              wings(1.0, 22.5) + [cube("fumo", (7.3, 8, 3.8), (8.7, 8.6, 12.2), F), cube("fumo2", (7.6, 8.6, 5), (8.4, 8.85, 10.6), F)],
              wings(0.8, 45) + [cube("fumo", (7.3, 8, 3.6), (8.7, 8.9, 12.4), F)],
              [cube("rolo", (7.35, 7.9, 3), (8.65, 9.1, 13), P, faces={"north": F, "south": F}), turned(cube("aba", (8.65, 9.0, 3), (10.0, 9.1, 13), P), 0.65, 45, 9.05)],
              [cube("rolo", (7.5, 7.9, 3), (8.5, 8.9, 13), P, faces={"north": F, "south": F}), cube("cola", (7.6, 8.9, 3.2), (8.3, 8.96, 12.8), T)]]
    rolling = {k: dict(v) for k, v in TW.HAND_DISPLAY.items()}
    for side in ("firstperson_righthand", "firstperson_lefthand"):
        rolling[side] = {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.62, 0.62, 0.62]}
    for n, els in enumerate(stages):
        G.emit("item", f"rolling_paper_{n}", els, P, "items", rolling)

    i = Image.new("RGBA", (16, 16), CLEAR)
    d = ImageDraw.Draw(i)
    d.polygon([(2, 5), (11, 1), (14, 9), (5, 14)], fill=(246, 243, 232, 255), outline=(196, 190, 172, 255))
    d.line([(4, 6), (11, 3)], fill=(255, 255, 250, 255))
    d.line([(5, 12), (13, 8)], fill=(214, 190, 140, 255))
    d.line([(6, 9), (11, 7)], fill=(228, 223, 208, 255))
    png(i, "item/rolling_paper")
    i = Image.new("RGBA", (16, 16), CLEAR)
    d = ImageDraw.Draw(i)
    for q, c in (((11, 4), (226, 200, 148, 255)), ((10, 5), (226, 200, 148, 255)), ((11, 5), (186, 156, 104, 255)), ((9, 6), (250, 248, 240, 255)), ((8, 7), (250, 248, 240, 255)),
                 ((7, 8), (240, 236, 224, 255)), ((10, 6), (190, 160, 110, 255)), ((9, 7), (206, 200, 186, 255)), ((8, 8), (206, 200, 186, 255)), ((7, 9), (170, 164, 150, 255)),
                 ((6, 9), (128, 122, 116, 255)), ((6, 10), (92, 88, 84, 255)), ((5, 10), (110, 106, 100, 255))):
        d.point(q, fill=c)
    png(i, "item/cigarette_butt")
    # o ícone aceso é o do cigarro; o apagado troca a brasa por fumo
    ember = Image.open(os.path.join(A, "textures", "item", "cigarette.png")).convert("RGBA")
    png(ember, "item/cigarette_lit")
    for q, c in (((12, 3), (160, 130, 72, 255)), ((11, 3), (122, 94, 50, 255)), ((12, 4), (122, 94, 50, 255)), ((13, 3), CLEAR)):
        ember.putpixel(q, c)
    png(ember, "item/cigarette")

    def separate(name, hand, icon, overrides=None):
        flat_ = {"parent": "minecraft:item/generated", "textures": {"layer0": "bobeffects:item/" + icon}}
        m = {"loader": "forge:separate_transforms", "base": {"parent": "bobeffects:item/" + hand},
             "perspectives": {k: flat_ for k in ("gui", "fixed", "ground")}}
        if overrides:
            m["overrides"] = overrides
        write(f"assets/bobeffects/models/item/{name}.json", m)

    separate("cigarette_lit", "cigarette_lit_hand", "cigarette_lit")
    separate("cigarette", "cigarette_hand", "cigarette", [{"predicate": {"bobeffects:lit": 1}, "model": "bobeffects:item/cigarette_lit"}])
    separate("cigarette_butt", "cigarette_butt_hand", "cigarette_butt")
    for n in range(1, 6):
        separate(f"rolling_paper_use_{n}", f"rolling_paper_{n}", "rolling_paper")
    separate("rolling_paper", "rolling_paper_0", "rolling_paper",
             [{"predicate": {"bobeffects:roll": n / 5 - 0.01}, "model": f"bobeffects:item/rolling_paper_use_{n}"} for n in range(1, 6)])


TEXTS = {
    "block.bobeffects.mist_bush": ("Erva-da-névoa", "Mist Bush"),
    "item.bobeffects.mistleaf": ("Folha-da-névoa", "Mistleaf"),
    "item.bobeffects.mistleaf.hint": ("Planta-se na grama ou na terra. Crua, acalma um pouco.", "Plant it on grass or dirt. Raw, it calms a little."),
    "item.bobeffects.dried_mistleaf": ("Fumo", "Dried Mistleaf"),
    "item.bobeffects.cigarette": ("Cigarro", "Cigarette"),
    "item.bobeffects.cigarette.hint": ("Segure para tragar · agachado: põe na mesa · aceso, apoia no cinzeiro", "Hold to smoke · sneaking: lay it on a table · lit, rests on the ashtray"),
    "item.bobeffects.cigarette.finished": ("O cigarro acabou", "The cigarette is finished"),
    "item.bobeffects.cigarette_butt": ("Bituca de cigarro", "Cigarette Butt"),
    "item.bobeffects.cigarette_butt.hint": ("Apague no cinzeiro", "Put it out in the ashtray"),
    "item.bobeffects.rolling_paper": ("Seda", "Rolling Paper"),
    "item.bobeffects.rolling_paper.hint": ("Com fumo na outra mão, segure para enrolar um cigarro", "With dried mistleaf in the other hand, hold to roll a cigarette"),
    "item.bobeffects.rolling_paper.need": ("Ponha o fumo na outra mão para enrolar", "Put dried mistleaf in the other hand to roll"),
    "item.bobeffects.cigarette.left": ("Restam %s tragadas", "%s puffs left"),
    "item.bobeffects.mist_brownie": ("Bolinho da névoa", "Mist Brownie"),
    "item.bobeffects.mist_brownie.hint": ("Tem folha-da-névoa dentro.", "There is mistleaf inside."),
    "item.bobeffects.mist_crepe": ("Crepe da névoa", "Mist Crepe"),
    "item.bobeffects.mist_crepe.hint": ("Tem folha-da-névoa no recheio.", "There is mistleaf in the filling."),
    "item.bobeffects.candy": ("Balinha", "Candy Pill"),
    "item.bobeffects.candy.hint": ("Euforia por um tempo. Vicia rápido.", "Euphoria for a while. Quickly addictive."),
    "item.bobeffects.crystal": ("Cristal da névoa", "Mist Crystal"),
    "item.bobeffects.crystal.hint": ("Faz ver e ouvir o que não existe. Vicia muito rápido.", "Makes you see and hear what is not there. Very quickly addictive."),
    "effect.bobeffects.leaf_dependence": ("Dependência da folha", "Leaf Dependence"),
    "effect.bobeffects.candy_dependence": ("Dependência da balinha", "Candy Dependence"),
    "effect.bobeffects.crystal_dependence": ("Dependência do cristal", "Crystal Dependence"),
    "effect.bobeffects.alcohol_dependence": ("Dependência de álcool", "Alcohol Dependence"),
    "effect.bobeffects.medicine_dependence": ("Dependência de remédio", "Medicine Dependence"),
    "bobeffects.substance.leaf": ("fumo", "smoke"), "bobeffects.substance.candy": ("balinha", "candy"), "bobeffects.substance.crystal": ("cristal", "crystal"),
    "bobeffects.substance.alcohol": ("bebida", "drink"), "bobeffects.substance.medicine": ("remédio", "medicine"),
    "bobeffects.habit.hooked": ("Seu corpo já pede por mais...", "Your body already asks for more..."),
    "bobeffects.habit.craving": ("Você sente falta de alguma coisa.", "You are missing something."),
    "bobeffects.habit.agony": ("A falta dói no corpo todo.", "The craving hurts all over."),
    "bobeffects.habit.panic": ("O coração dispara. Falta ar.", "Your heart races. You cannot breathe."),
    "bobeffects.habit.vomit": ("Você passa mal e vomita.", "You feel sick and throw up."),
    "bobeffects.habit.relief": ("Um alívio percorre o corpo.", "Relief runs through your body."),
    "bobeffects.habit.free": ("A vontade passou. Você está livre.", "The craving is gone. You are free."),
    "bobeffects.habit.cured": ("O corpo não pede mais por aquilo.", "Your body no longer asks for it."),
    "bobeffects.habit.of": ("Costume de %s (50 já é dependência):", "Habit of %s (50 is dependence):"),
    "bobeffects.habit.line": ("%s: %s", "%s: %s"), "bobeffects.habit.line_hooked": ("%s: %s, dependente", "%s: %s, dependent"),
    "bobeffects.habit.unknown": ("Substância desconhecida: %s", "Unknown substance: %s"),
}


# ------------------------------------------------------------------ textos, receitas e shader
def data():
    names = {"myopia": ("Miopia", "Myopia"), "fever": ("Febre", "Fever"), "dizziness": ("Tontura", "Dizziness"), "pain": ("Dor", "Pain"),
             "faintness": ("Quase desmaio", "Faintness"), "chills": ("Calafrios", "Chills"), "drunk": ("Bebedeira", "Drunk"), "panic": ("Pânico", "Panic"), "calm": ("Calmaria", "Calm"),
             "euphoria": ("Euforia", "Euphoria"), "hallucination": ("Alucinação", "Hallucination")}
    kinds = {"potion": ("Poção: ", "Potion: "), "splash_potion": ("Poção arremessável: ", "Splash potion: "),
             "lingering_potion": ("Poção prolongada: ", "Lingering potion: "), "tipped_arrow": ("Flecha: ", "Arrow: ")}
    for i, lang in enumerate(("pt_br", "en_us")):
        t = {"itemGroup.bobeffects": "Bob Effects", "bobeffects.drink.nothing": ("nada", "nothing")[i], "item.bobeffects.glasses": ("Óculos", "Glasses")[i],
             "item.bobeffects.glasses.hint": ("Clique direito põe no rosto. Corrige a miopia.", "Right click to wear. Corrects myopia.")[i],
             "item.bobeffects.glasses.loose": ("Uma pancada forte derruba. Junte com linha para prender.", "A hard hit knocks them off. Craft with string to secure them.")[i],
             "item.bobeffects.glasses.strapped": ("Preso com cordão: nunca cai.", "Secured with a cord: never falls.")[i]}
        for k, v in names.items():
            t["effect.bobeffects." + k] = v[i]
            for item, p in kinds.items():
                t[f"item.minecraft.{item}.effect.bobeffects.{k}"] = p[i] + v[i]
        t.update({k: v[i] for k, v in TEXTS.items()})
        write(f"assets/bobeffects/lang/{lang}.json", t)
    write("data/bobeffects/recipes/glasses.json", {"type": "minecraft:crafting_shaped", "category": "equipment", "pattern": ["N N", "GNG"],
                                                   "key": {"N": {"tag": "forge:nuggets/iron"}, "G": {"tag": "forge:glass_panes/colorless"}},
                                                   "result": {"item": "bobeffects:glasses"}})
    write("data/bobeffects/recipes/strap_glasses.json", {"type": "bobeffects:strap_glasses", "category": "equipment"})
    write("data/bobeffects/tags/items/corrective_glasses.json", {"replace": False, "values": ["bobeffects:glasses"]})
    write("pack.mcmeta", {"pack": {"description": "Bob Effects", "pack_format": 15}})
    one = lambda n, v: {"name": n, "type": "float", "count": 1, "values": [v]}
    write("assets/bobeffects/shaders/program/vision.json", {
        # a mesma mistura dos shaders de interface: outra ficaria "lembrada" e a vinheta do jogo sairia preta
        "blend": {"func": "add", "srcrgb": "srcalpha", "dstrgb": "1-srcalpha"}, "vertex": "bobeffects:vision", "fragment": "bobeffects:vision",
        "attributes": ["Position"], "samplers": [{"name": "DiffuseSampler"}],
        "uniforms": [{"name": "ProjMat", "type": "matrix4x4", "count": 16, "values": [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]},
                     {"name": "InSize", "type": "float", "count": 2, "values": [1, 1]}, {"name": "OutSize", "type": "float", "count": 2, "values": [1, 1]},
                     one("Stage", 0), one("Clock", 0), one("Motion", 1)] + [one(k, 0) for k in names]})


if __name__ == "__main__":
    G.ASSETS, G.NS = A, "bobeffects"
    glasses()
    symptoms()
    plant()
    data()
