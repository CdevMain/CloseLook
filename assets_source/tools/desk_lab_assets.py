"""
Livro importado, ferramentas de escrita, objetos de mesa (porta-lápis, almofada, porta-copos, lupa deitada) e laboratório
(lâmina, microscópio e centrífuga): texturas, ícones, modelos (e .bbmodel), receitas, loot e o som da folha arrancada.

Uso: python desk_lab_assets.py
"""
import json
import math
import os
import random
import subprocess
import wave

from PIL import Image, ImageDraw

import generate_assets as G
import generate_extra_assets as E
from recorder_assets import tex, noise, DATA
from tableware_assets import recipe, item_model, emit, ring, icon

TEXTURES = os.path.join(G.ASSETS, "textures")


def save(img, *path):
    p = os.path.join(TEXTURES, *path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)


# ------------------------------------------------------------------ livro
def book():
    # lisa: a cor vem da capa e o volume, só da sombra de cada face
    leather = Image.new("RGBA", (32, 32), (255, 255, 255, 255))
    save(leather, "entity", "book", "leather.png")
    pages = Image.new("RGBA", (32, 32))
    rnd = random.Random(902)
    px = pages.load()
    for x in range(32):
        k = 0.82 + rnd.random() * 0.18 - (0.10 if x % 4 == 0 else 0)
        for y in range(32):
            j = k + rnd.uniform(-0.015, 0.015)
            px[x, y] = (int(238 * j), int(228 * j), int(204 * j), 255)
    save(pages, "entity", "book", "pages.png")

    # página do leitor: papel creme, um pouco mais escuro nas bordas
    w, h = 96, 128
    img = Image.new("RGBA", (w, h))
    px = img.load()
    rnd = random.Random(903)
    for x in range(w):
        for y in range(h):
            edge = min(x, y, w - 1 - x, h - 1 - y)
            k = 1 - max(0, 5 - edge) * 0.012 + rnd.uniform(-0.008, 0.008)
            px[x, y] = tuple(min(255, int(c * k)) for c in (246, 239, 221)) + (255,)
    save(img, "document", "paper", "book_page.png")
    for v, base in enumerate(((244, 236, 216), (234, 222, 194))):
        p = Image.new("RGBA", (24, 32))
        q = p.load()
        rnd = random.Random(904 + v)
        for x in range(24):
            for y in range(32):
                k = 1 + rnd.uniform(-0.02, 0.02)
                q[x, y] = tuple(min(255, int(c * k)) for c in base) + (255,)
        for y in range(4, 29, 2):
            for x in range(3, 21 if y % 8 else 14):
                if rnd.random() < 0.8:
                    q[x, y] = (110, 100, 86, 255)
        for y in range(32):           # borda da encadernação, rasgada
            for x in range(rnd.randrange(0, 2)):
                q[x, y] = (0, 0, 0, 0)
        save(p, "entity", "paper", f"book_page_{v}.png")

    def page_icon(d):
        d.polygon([(3, 1), (13, 1), (13, 14), (3, 14), (4, 12), (3, 10), (4, 8), (3, 6), (4, 4)], fill=(244, 236, 216, 255), outline=(170, 156, 126, 255))
        for y in range(4, 13, 2):
            d.line([(6, y), (11 if y % 4 else 9, y)], fill=(110, 100, 86, 255))
    icon("document_book_page", page_icon)
    item_model("document_book_page", ["item/document_book_page"])
    path = os.path.join(G.ASSETS, "models", "item", "document.json")
    m = json.load(open(path, encoding="utf-8"))
    m["overrides"] = [o for o in m["overrides"] if o["model"] != "closelook:item/document_book_page"]
    m["overrides"].append({"predicate": {"closelook:doc_type": 1.0}, "model": "closelook:item/document_book_page"})
    G.write_json(path, m)

    def d(rot, tr, s):
        return {"rotation": rot, "translation": tr, "scale": [s] * 3}
    G.write_json(os.path.join(G.ASSETS, "models", "item", "real_book.json"), {
        "parent": "builtin/entity", "textures": {"particle": "closelook:block/desk_wood"}, "gui_light": "front",
        "display": {"gui": d([0, 0, 0], [0, 0, 0], 1.18), "ground": d([0, 0, 0], [0, 2, 0], 0.5), "fixed": d([0, 180, 0], [0, 0, 0], 1.0),
                    "thirdperson_righthand": d([0, 180, 0], [0, 3, 1], 0.6), "thirdperson_lefthand": d([0, 180, 0], [0, 3, 1], 0.6),
                    "firstperson_righthand": d([0, -25, 0], [-1.2, 3.4, 0], 0.5), "firstperson_lefthand": d([0, -25, 0], [-1.2, 3.4, 0], 0.5)}})


# ------------------------------------------------------------------ ícones
def stick(body, dark, tip, cap):
    """Ferramenta na diagonal, como o lápis."""
    def draw(d):
        for i in range(8):
            d.line([(3 + i, 13 - i), (4 + i, 13 - i)], fill=body)
            d.point((4 + i, 14 - i), fill=dark)
        d.line([(2, 13), (3, 14)], fill=cap)
        d.point((2, 14), fill=cap)
        d.point((11, 5), fill=tip)
        d.point((12, 5), fill=tip)
        d.point((12, 4), fill=tip)
        d.point((13, 3), fill=tip)
    return draw


def icons():
    icon("pen", stick((38, 52, 92, 255), (22, 30, 58, 255), (208, 172, 84, 255), (208, 172, 84, 255)))
    icon("highlighter", lambda d: (
        [d.line([(3 + i, 12 - i), (5 + i, 14 - i)], fill=(246, 226, 60, 255), width=2) for i in range(6)],
        [d.point((5 + i, 14 - i), fill=(196, 170, 30, 255)) for i in range(6)],
        d.line([(9, 6), (11, 8)], fill=(50, 50, 54, 255), width=2), d.line([(11, 5), (12, 6)], fill=(246, 226, 60, 255)),
        d.point((12, 4), fill=(246, 226, 60, 255)), d.line([(1, 13), (3, 15)], fill=(50, 50, 54, 255))))
    icon("bookmark", lambda d: (d.polygon([(5, 1), (10, 1), (10, 14), (7.5, 11), (5, 14)], fill=(176, 48, 48, 255), outline=(116, 26, 28, 255)),
                                d.line([(7, 3), (8, 3)], fill=(232, 200, 120, 255)), d.line([(7, 5), (8, 5)], fill=(232, 200, 120, 255))))
    for n in ("pen", "highlighter", "bookmark"):
        item_model(n, ["item/" + n])
    glass, edge = (206, 230, 236, 150), (140, 176, 186, 255)

    def slide(d):
        d.polygon([(1, 10), (11, 3), (14, 6), (4, 13)], fill=glass, outline=edge)
        d.line([(3, 10), (6, 8)], fill=(250, 255, 255, 230))
    icon("glass_slide", slide, {"spot": lambda d: (d.ellipse([6, 5, 10, 9], fill=(228, 228, 228, 240)), d.point([(7, 6), (8, 6)], fill=(255, 255, 255, 255)), d.point([(9, 9), (10, 8)], fill=(176, 176, 176, 240)))})
    item_model("glass_slide_filled", ["item/glass_slide", "item/glass_slide_spot"])
    item_model("glass_slide", ["item/glass_slide"], [{"predicate": {"closelook:filled": 1}, "model": "closelook:item/glass_slide_filled"}])

    # tira de teste: papel e três quadradinhos que o jogo colore
    def pad(y):
        return lambda d: (d.rectangle([6, y, 9, y + 2], fill=(255, 255, 255, 255)), d.line([(6, y + 2), (9, y + 2)], fill=(214, 214, 214, 255)))
    icon("test_strip", lambda d: (d.rectangle([5, 1, 10, 14], fill=(238, 232, 214, 255), outline=(168, 158, 132, 255)),
                                  d.line([(6, 13), (9, 13)], fill=(206, 196, 168, 255))),
         {"pad1": pad(2), "pad2": pad(6), "pad3": pad(10)})
    item_model("test_strip", ["item/test_strip", "item/test_strip_pad1", "item/test_strip_pad2", "item/test_strip_pad3"])


# ------------------------------------------------------------------ modelos
def scaled(elements, k, dy=0):
    out = []
    for e in elements:
        f, t = e
        out.append(([8 + (f[0] - 8) * k, f[1] * k + dy, 8 + (f[2] - 8) * k], [8 + (t[0] - 8) * k, t[1] * k + dy, 8 + (t[2] - 8) * k]))
    return out


def item_from_block(name, gui=1.0, y=0):
    G.write_json(os.path.join(G.ASSETS, "models", "item", name + ".json"), {
        "parent": "closelook:block/" + name,
        "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, y, 0], "scale": [0.625 * gui] * 3},
                    "ground": {"translation": [0, 3, 0], "scale": [0.4 * gui] * 3}, "fixed": {"scale": [0.6 * gui] * 3},
                    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 3, 0], "scale": [0.4 * gui] * 3},
                    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 3, 0], "scale": [0.4 * gui] * 3},
                    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375 * gui] * 3}}})


def desk_models():
    tex("block/dk_wood", G.tex_wood((150, 102, 60), 911))
    tex("block/dk_wood_dark", noise((86, 54, 32), 912, 0.08))
    tex("block/dk_quartz", noise((236, 230, 222), 913, 0.025))
    tex("block/dk_stone", noise((128, 128, 130), 914, 0.09))
    tex("block/dk_cork", noise((176, 132, 86), 915, 0.12))
    tex("block/dk_pad", noise((48, 48, 54), 916, 0.05))
    tex("block/dk_ink", noise((120, 24, 30), 917, 0.08))
    for key, rgb in (("yellow", (232, 188, 52)), ("navy", (38, 52, 92)), ("gold", (208, 172, 84)), ("neon", (246, 226, 60)),
                     ("black", (44, 44, 48)), ("red", (176, 48, 48)), ("lead", (62, 60, 62)), ("pale", (222, 186, 138)), ("pink", (226, 138, 138))):
        tex("block/dk_" + key, noise(rgb, 920 + len(key) * 7 + rgb[0], 0.04))
    W, D = "block/dk_wood", "block/dk_wood_dark"
    emit("pencil_cup", [G.cube("fundo", (6, 0, 6), (10, 0.6, 10), D)] + ring("parede", 5.8, 5.8, 10.2, 10.2, 0, 4.6, 0.5, W)
         + ring("friso", 5.7, 5.7, 10.3, 10.3, 3.6, 4.0, 0.3, D), W)
    emit("ink_pad", [G.cube("caixa", (4, 0, 4), (12, 1.2, 12), "block/dk_pad"), G.cube("feltro", (4.4, 1.2, 4.4), (11.6, 1.5, 11.6), "block/dk_ink"),
                     G.cube("divisoria", (4.4, 1.5, 6.95), (11.6, 1.7, 7.25), "block/dk_gold")]
         + ring("borda", 4, 4, 12, 12, 1.2, 1.7, 0.4, "block/dk_gold"), "block/dk_pad")
    for n, body, top in (("wood", W, "block/dk_cork"), ("quartz", "block/dk_quartz", "block/dk_quartz"), ("stone", "block/dk_stone", "block/dk_stone")):
        # copo em cima: fundo até 0,5 (COASTER_HEIGHT) e um rebaixo no meio com beirada
        emit(n + "_coaster", [G.cube("corpo", (5.2, 0, 5.2), (10.8, 0.42, 10.8), body, faces={"up": top})]
             + ring("beirada", 5.2, 5.2, 10.8, 10.8, 0.42, 0.62, 0.45, D if n == "wood" else body), body)
        item_from_block(n + "_coaster", 1.9, -1)
    item_from_block("pencil_cup", 1.9, 0)
    item_from_block("ink_pad", 1.8, 0)
    for key in ("item/stamp_rubber", "item/stamp_handle", "item/stamp_brass", "block/tw_glass"):
        G.TEXTURES[key] = lambda key=key: Image.open(os.path.join(TEXTURES, key + ".png")).convert("RGBA")
    for name, k in (("stamp", 0.4), ("signature_stamp", 0.4)):
        m = json.load(open(os.path.join(G.ASSETS, "models", "item", name + ".json"), encoding="utf-8"))
        parts = scaled([(e["from"], e["to"]) for e in m["elements"]], k)
        keys = [next(iter(e["faces"].values()))["texture"][1:] for e in m["elements"]]
        emit(name + "_standing", [G.cube(f"parte{i}", f, t, m["textures"][key].split(":")[1]) for i, ((f, t), key) in enumerate(zip(parts, keys))],
             "item/stamp_handle")
    # ferramentas em pé, centradas em (8, 8), com a ponta para baixo no lápis e na caneta
    a, b = 7.6, 8.4
    emit("pencil_tool", [G.cube("corpo", (a, 0, a), (b, 5.8, b), "block/dk_yellow"), G.cube("madeira", (7.7, 5.8, 7.7), (8.3, 6.5, 8.3), "block/dk_pale"),
                         G.cube("grafite", (7.87, 6.5, 7.87), (8.13, 7, 8.13), "block/dk_lead")], "block/dk_yellow")
    emit("pen_tool", [G.cube("corpo", (a, 0, a), (b, 4.2, b), "block/dk_navy"), G.cube("anel", (7.55, 4.2, 7.55), (8.45, 4.5, 8.45), "block/dk_gold"),
                      G.cube("tampa", (7.6, 4.5, 7.6), (8.4, 6.9, 8.4), "block/dk_navy"), G.cube("clipe", (7.85, 4.7, 7.4), (8.15, 6.7, 7.6), "block/dk_gold")],
         "block/dk_navy")
    emit("highlighter_tool", [G.cube("corpo", (7.4, 0, 7.4), (8.6, 4, 8.6), "block/dk_neon"), G.cube("tampa", (7.35, 4, 7.35), (8.65, 6, 8.65), "block/dk_black"),
                              G.cube("clipe", (7.8, 4.2, 7.15), (8.2, 5.8, 7.35), "block/dk_black")], "block/dk_neon")
    emit("bookmark_tool", [G.cube("fita", (7.2, 0, 7.9), (8.8, 6, 8.1), "block/dk_red"), G.cube("ponta", (7.2, 6, 7.9), (7.7, 6.6, 8.1), "block/dk_red"),
                           G.cube("ponta2", (8.3, 6, 7.9), (8.8, 6.6, 8.1), "block/dk_red")], "block/dk_red")
    emit("magnifier_lying", ring("aro", 5.8, 3.6, 10.2, 8, 0, 0.7, 0.5, "block/dk_gold")
         + [G.cube("lente", (6.3, 0.25, 4.1), (9.7, 0.45, 7.5), "block/tw_glass"), G.cube("gola", (7.6, 0.05, 8), (8.4, 0.65, 8.8), "block/dk_gold"),
            G.cube("cabo", (7.5, 0, 8.8), (8.5, 0.8, 13), "block/dk_wood_dark")], "block/dk_gold", translucent=True)


def lab_models():
    tex("block/lb_orange", noise((176, 96, 44), 941, 0.05))
    tex("block/lb_brown", noise((92, 56, 36), 942, 0.06))
    tex("block/lb_black", noise((40, 40, 44), 943, 0.05))
    tex("block/lb_steel", noise((186, 192, 198), 944, 0.04))
    tex("block/lb_white", noise((228, 232, 232), 945, 0.02))
    tex("block/lb_teal", noise((38, 120, 128), 946, 0.05))
    lamp = noise((255, 244, 196), 947, 0.02)
    tex("block/lb_lamp", lamp)
    glass = Image.new("RGBA", (16, 16), (206, 232, 240, 96))
    gp = glass.load()
    for i in range(16):
        gp[0, i] = gp[i, 0] = gp[15, i] = gp[i, 15] = (236, 250, 252, 170)
    tex("block/lb_glass", glass)
    lens = noise((120, 190, 214), 948, 0.05)
    tex("block/lb_lens", lens)
    screen = Image.new("RGBA", (16, 16), (18, 34, 38, 255))
    d = ImageDraw.Draw(screen)
    # lisa: o número da centrífuga é escrito pelo jogo por cima
    d.line([(1, 1), (14, 1)], fill=(34, 58, 64, 255))
    tex("block/lb_screen", screen)
    O, B, K, S = "block/lb_orange", "block/lb_brown", "block/lb_black", "block/lb_steel"
    tilt = G.rot("x", -22.5, [8, 11.5, 5])
    emit("microscope", [
        G.cube("base", (4, 0, 3), (12, 1.2, 13.5), B), G.cube("base_topo", (4.6, 1.2, 3.6), (11.4, 1.6, 13), O),
        G.cube("lampada", (7, 1.6, 5.5), (9, 2.4, 7.5), K, faces={"up": "block/lb_lamp"}),
        G.cube("braco", (6.5, 1.6, 10.5), (9.5, 11.5, 13), O), G.cube("braco_fundo", (6, 1.6, 12.2), (10, 6, 13.4), B),
        G.cube("suporte", (7, 3.6, 9.5), (9, 4.4, 10.5), K),
        G.cube("platina", (4.5, 4.4, 4), (11.5, 5, 10.2), K),
        G.cube("pinca1", (5, 5, 4.6), (5.5, 5.5, 5.6), S), G.cube("pinca2", (10.5, 5, 4.6), (11, 5.5, 5.6), S),
        G.cube("cabeca", (5.6, 9.6, 4.8), (10.4, 12, 12.6), O), G.cube("cabeca_topo", (6.2, 12, 6), (9.8, 12.6, 12), B),
        G.cube("revolver", (6.8, 8.8, 5.3), (9.2, 9.6, 7.7), S), G.cube("objetiva", (7.4, 6.8, 5.9), (8.6, 8.8, 7.1), S, faces={"down": "block/lb_lens"}),
        G.cube("objetiva_anel", (7.3, 7.6, 5.8), (8.7, 8, 7.2), "block/dk_red"),
        G.cube("ocular1", (5.9, 11, 4.2), (7.5, 14.2, 5.8), K, faces={"up": "block/lb_lens"}, rot=tilt),
        G.cube("ocular2", (8.5, 11, 4.2), (10.1, 14.2, 5.8), K, faces={"up": "block/lb_lens"}, rot=tilt),
        G.cube("foco1", (5, 4.8, 11.2), (6.5, 6.4, 12.8), S), G.cube("foco2", (9.5, 4.8, 11.2), (11, 6.4, 12.8), S)], O)
    item_from_block("microscope", 1.0, 0)
    Wt = "block/lb_white"
    # no mundo a tampa é uma peça à parte, que o jogo fecha; o item usa o modelo inteiro
    base = [
        G.cube("pe1", (3, 0, 3), (4.5, 0.5, 4.5), K), G.cube("pe2", (11.5, 0, 3), (13, 0.5, 4.5), K),
        G.cube("pe3", (3, 0, 11.5), (4.5, 0.5, 13), K), G.cube("pe4", (11.5, 0, 11.5), (13, 0.5, 13), K),
        G.cube("corpo", (2, 0.5, 2), (14, 4.8, 14), Wt, faces={"up": K}),
        G.cube("faixa", (1.95, 1, 1.95), (14.05, 1.5, 14.05), "block/lb_teal"),
        G.cube("tela", (4, 2.2, 1.9), (8.5, 4.2, 2), "block/lb_screen", full_uv=["north"]),
        G.cube("botao1", (9.6, 2.6, 1.8), (10.6, 3.6, 2), "block/dk_red"), G.cube("botao2", (11.4, 2.6, 1.8), (12.4, 3.6, 2), S)] \
        + ring("camara", 2, 2, 14, 14, 4.8, 8, 0.8, Wt) + [G.cube("dobradica", (6, 7.6, 13.6), (10, 8.4, 14.2), S)]
    emit("centrifuge_base", base, Wt)
    emit("centrifuge_lid", [G.cube("tampa", (2, 8, 13.4), (14, 19.4, 13.9), "block/lb_glass"), G.cube("puxador", (7, 18.4, 13.9), (9, 18.9, 14.3), K)],
         "block/lb_glass", translucent=True)
    emit("centrifuge", base + [G.cube("tampa", (2.4, 8, 13.4), (13.6, 15.4, 13.9), "block/lb_glass"),
            G.cube("puxador", (7, 14.8, 13), (9, 15.3, 13.4), K)], Wt, translucent=True)
    item_from_block("centrifuge", 0.95, 0)
    T = [("n", 7.4, 4.9), ("s", 7.4, 9.9), ("o", 4.9, 7.4), ("l", 9.9, 7.4)]
    rotor = [G.cube("prato", (4.6, 0.2, 4.6), (11.4, 0.8, 11.4), S), G.cube("eixo", (7.2, 0.8, 7.2), (8.8, 2.4, 8.8), K)] \
        + [G.cube("copo_" + n, (x, 0.8, z), (x + 1.2, 1.7, z + 1.2), "block/lb_teal") for n, x, z in T]
    emit("centrifuge_rotor", rotor, S)
    emit("centrifuge_rotor_full", rotor + [G.cube("tubo_" + n, (x + 0.25, 1.7, z + 0.25), (x + 0.95, 2.6, z + 0.95), "block/dk_red" if n in "ns" else "block/dk_gold")
                                           for n, x, z in T], S)
    emit("glass_slide", [G.cube("vidro", (5.6, 0, 7), (10.4, 0.35, 9), "block/lb_glass"), G.cube("etiqueta", (5.6, 0.35, 7), (6.6, 0.4, 9), Wt)],
         "block/lb_glass", translucent=True)
    tex("block/lb_paper", noise((232, 226, 206), 949, 0.02))
    tex("block/lb_pad", noise((250, 250, 250), 950, 0.02))
    emit("test_strip", [G.cube("papel", (7.1, 0, 5), (8.9, 0.12, 11.4), "block/lb_paper")], "block/lb_paper")
    emit("test_strip_pad", [G.cube("quadradinho", (7.35, 0.12, 7.4), (8.65, 0.24, 8.6), "block/lb_pad")], "block/lb_pad")
    for b in ("microscope", "centrifuge"):
        v = {}
        for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            v["facing=" + f] = {"model": "closelook:block/" + b + ("_base" if b == "centrifuge" else ""), **({"y": y} if y else {})}
        G.write_json(os.path.join(G.ASSETS, "blockstates", b + ".json"), {"variants": v})
        G.write_json(os.path.join(DATA, "loot_tables", "blocks", b + ".json"), {
            "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "closelook:" + b}],
                                                  "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    tag = os.path.join(os.path.dirname(DATA), "minecraft", "tags", "blocks", "mineable", "pickaxe.json")
    t = json.load(open(tag, encoding="utf-8"))
    for b in ("closelook:microscope", "closelook:centrifuge"):
        if b not in t["values"]:
            t["values"].append(b)
    G.write_json(tag, t)


# ------------------------------------------------------------------ estantes
def shelves():
    """Estante de cada madeira, com as mesmas texturas das mesas e arquivos. Medidas iguais às de BookShelfBlock."""
    for w in E.WOODS:
        top, side = f"block/desk_wood_{w}", f"block/desk_wood_side_{w}"
        for key in (top, side):
            G.TEXTURES[key] = lambda key=key: Image.open(os.path.join(TEXTURES, key + ".png")).convert("RGBA")
        name = w + "_book_shelf"
        emit(name, [G.cube("fundo", (1, 1, 15), (15, 15, 16), side), G.cube("lado_l", (0, 0, 8), (1, 16, 16), side), G.cube("lado_o", (15, 0, 8), (16, 16, 16), side),
                    G.cube("base", (1, 0, 8), (15, 1, 16), side, faces={"up": top}), G.cube("tampo", (1, 15, 8), (15, 16, 16), side, faces={"up": top}),
                    G.cube("prateleira", (1, 7.6, 8.2), (15, 8.4, 15), side, faces={"up": top})], top)
        G.write_json(os.path.join(G.ASSETS, "models", "item", name + ".json"), {
            "parent": "closelook:block/" + name,
            "display": {"gui": {"rotation": [30, 225, 0], "translation": [-1.2, 0, 0], "scale": [0.64] * 3}, "ground": {"translation": [0, 3, 0], "scale": [0.3] * 3},
                        "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, -2], "scale": [0.6] * 3},
                        "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4] * 3}, "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.4] * 3},
                        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375] * 3}}})
        G.write_json(os.path.join(G.ASSETS, "blockstates", name + ".json"), {"variants": {
            "facing=" + f: {"model": "closelook:block/" + name, **({"y": y} if y else {})} for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
        G.write_json(os.path.join(DATA, "loot_tables", "blocks", name + ".json"), {
            "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "closelook:" + name}],
                                                  "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
        recipe(name, {"type": "minecraft:crafting_shaped", "group": "closelook_book_shelf", "pattern": ["PSP", "PSP", "PSP"],
                      "key": {"P": {"item": f"minecraft:{w}_planks"}, "S": {"item": f"minecraft:{w}_slab"}}, "result": {"item": "closelook:" + name}})
    path = os.path.join(os.path.dirname(DATA), "minecraft", "tags", "blocks", "mineable", "axe.json")
    t = json.load(open(path, encoding="utf-8"))
    t["values"] += [x for x in (f"closelook:{w}_book_shelf" for w in E.WOODS) if x not in t["values"]]
    G.write_json(path, t)


# ------------------------------------------------------------------ receitas
def recipes():
    def i(x):
        return {"item": x if ":" in x else "minecraft:" + x}

    def shapeless(name, what, count=1):
        recipe(name, {"type": "minecraft:crafting_shapeless", "ingredients": what, "result": {"item": "closelook:" + name, "count": count}})

    def shaped(name, pattern, key, count=1):
        recipe(name, {"type": "minecraft:crafting_shaped", "pattern": pattern, "key": key, "result": {"item": "closelook:" + name, "count": count}})
    shapeless("real_book", [i("book"), i("leather"), i("gold_nugget")])
    shapeless("pen", [i("iron_nugget"), i("ink_sac"), i("feather")])
    shapeless("highlighter", [i("iron_nugget"), i("glowstone_dust"), i("yellow_dye")])
    shapeless("bookmark", [i("string"), i("paper"), i("red_dye")], 4)
    shaped("pencil_cup", ["P P", "P P", "PPP"], {"P": {"tag": "minecraft:wooden_slabs"}})
    shaped("ink_pad", ["W", "I", "N"], {"W": {"tag": "minecraft:wool_carpets"}, "I": i("ink_sac"), "N": i("iron_ingot")})
    shaped("wood_coaster", ["PP"], {"P": {"tag": "minecraft:wooden_pressure_plates"}}, 4)
    shaped("quartz_coaster", ["QQ"], {"Q": i("quartz_slab")}, 4)
    shaped("stone_coaster", ["SS"], {"S": i("stone_slab")}, 4)
    shaped("glass_slide", ["GG"], {"G": i("glass_pane")}, 4)
    shapeless("test_strip", [i("paper"), i("beetroot"), i("blue_dye")], 4)


# ------------------------------------------------------------------ som
def tear_sound():
    """Papel rasgando: chiado agudo em rajadinhas irregulares, acelerando no fim."""
    rate, n = 44100, int(44100 * 0.55)
    rnd = random.Random(77)
    out, low, grain, level = [], 0.0, 0, 0.0
    for k in range(n):
        t = k / n
        if grain <= 0:
            grain = int(rate * rnd.uniform(0.002, 0.012) * (1.3 - t))
            level = rnd.uniform(0.25, 1.0)
        grain -= 1
        x = rnd.uniform(-1, 1)
        low += (x - low) * 0.35
        env = min(1, t * 14) * min(1, (1 - t) * 9) * (0.55 + 0.45 * t)
        out.append((x - low) * level * env)
    peak = max(abs(s) for s in out)
    path = os.path.join(G.ASSETS, "sounds", "page", "tear.ogg")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    tmp = path[:-4] + ".wav"
    with wave.open(tmp, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(b"".join(int(s / peak * 0.8 * 32767).to_bytes(2, "little", signed=True) for s in out))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp, "-c:a", "libvorbis", "-q:a", "5", path], check=True)
    os.remove(tmp)
    sj = os.path.join(G.ASSETS, "sounds.json")
    s = json.load(open(sj, encoding="utf-8"))
    s["page.tear"] = {"subtitle": "closelook.subtitle.page_tear", "sounds": ["closelook:page/tear"]}
    G.write_json(sj, s)


if __name__ == "__main__":
    book()
    icons()
    desk_models()
    lab_models()
    shelves()
    recipes()
    tear_sound()
