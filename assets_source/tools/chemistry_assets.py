"""Química do laboratório: frasco, tubo, suporte, conta-gotas, seringa, comprimido, bico de gás, lixeira e amostras.

Rode nesta pasta: python chemistry_assets.py
Escreve as texturas e os modelos do mod e os .bbmodel editáveis em assets_source/blockbench.
"""
import json
import os

from PIL import Image, ImageDraw

import generate_assets as G
from desk_lab_assets import DATA, TEXTURES, emit, icon, item_from_block, item_model, recipe, ring, tex
from furniture_assets import noise

K, S, Wt, GL = "block/lb_black", "block/lb_steel", "block/lb_white", "block/lb_glass"
WOOD, DARK = "block/dk_wood", "block/dk_wood_dark"
CLEAR = (0, 0, 0, 0)


# texturas que já existem (feitas por desk_lab_assets.py)
for _k in (K, S, Wt, GL, WOOD, DARK, "block/lb_pad"):
    G.TEXTURES[_k] = lambda k=_k: Image.open(os.path.join(TEXTURES, k + ".png")).convert("RGBA")


# ------------------------------------------------------------------ texturas de bloco
def textures():
    tex("block/lb_cork", noise((178, 128, 80), 951, 0.08))
    tex("block/lb_rubber", noise((176, 52, 44), 952, 0.05))
    tex("block/lb_brass", noise((204, 164, 78), 953, 0.06))
    tex("block/lb_yellow", noise((232, 186, 58), 954, 0.03))
    tex("block/lb_vessel", vessel_glass())
    flame = Image.new("RGBA", (16, 16), CLEAR)
    d = ImageDraw.Draw(flame)
    # chama: azul embaixo, amarela no meio e laranja na ponta
    rows = {15: (5, 10, (74, 126, 232)), 14: (5, 10, (96, 150, 240)), 13: (4, 11, (122, 176, 246)), 12: (4, 11, (250, 214, 96)), 11: (4, 11, (252, 224, 120)),
            10: (5, 11, (252, 214, 92)), 9: (5, 10, (250, 196, 72)), 8: (5, 10, (248, 178, 60)), 7: (6, 10, (244, 156, 50)), 6: (6, 9, (240, 138, 44)),
            5: (7, 9, (236, 120, 40)), 4: (7, 8, (230, 102, 36)), 3: (8, 8, (222, 88, 34))}
    for y, (a, b, c) in rows.items():
        d.line([(a, y), (b, y)], fill=c + (235,))
    for y in (9, 10, 11):
        d.line([(7, y), (8, y)], fill=(255, 246, 200, 245))
    tex("block/lb_flame", flame)
    # aviso da lixeira: gota do laboratório sobre a faixa amarela
    sign = Image.new("RGBA", (16, 16), (232, 186, 58, 255))
    d = ImageDraw.Draw(sign)
    for i in range(16):
        for y in (0, 1, 14, 15):
            if (i + y) % 6 < 3:
                d.point((i, y), fill=(38, 36, 34, 255))
    for y, (a, b) in {3: (7, 8), 4: (7, 8), 5: (6, 9), 6: (5, 10), 7: (5, 10), 8: (4, 11), 9: (4, 11), 10: (4, 11), 11: (5, 10), 12: (6, 9)}.items():
        d.line([(a, y), (b, y)], fill=(38, 36, 34, 255))
    d.line([(6, 8), (6, 10)], fill=(232, 186, 58, 255))
    tex("block/lb_bin_sign", sign)


def vessel_glass():
    """Vidro fino: quase transparente, com um risco de luz."""
    g = Image.new("RGBA", (16, 16), (214, 236, 242, 64))
    p = g.load()
    for i in range(16):
        p[0, i] = p[15, i] = (236, 250, 252, 150)
        p[i, 0] = (240, 252, 254, 170)
    for y in range(16):
        if y % 8 < 6:
            p[8, y] = (250, 255, 255, 130)
    return g


# ------------------------------------------------------------------ modelos
def glass(name, elements, main="block/lb_vessel"):
    emit(name, elements, main, translucent=True)


def models():
    V = "block/lb_vessel"
    cube = G.cube
    glass("seasoning_vial", [cube("vidro", (6.8, 0, 6.8), (9.2, 3.6, 9.2), V), cube("ombro", (7.2, 3.6, 7.2), (8.8, 4, 8.8), V),
                             cube("rolha", (7.35, 3.7, 7.35), (8.65, 5, 8.65), "block/lb_cork")])
    glass("test_tube", [cube("vidro", (7.45, 0.1, 7.45), (8.55, 5.6, 8.55), V), cube("fundo", (7.6, 0, 7.6), (8.4, 0.1, 8.4), V),
                        cube("borda", (7.3, 5.6, 7.3), (8.7, 5.95, 8.7), V)])
    # a seringa fica em syringe_assets.py
    glass("dropper", [cube("ponta", (7.85, 0, 7.85), (8.15, 1.2, 8.15), V), cube("vidro", (7.62, 1.2, 7.62), (8.38, 4, 8.38), V),
                      cube("gola", (7.5, 4, 7.5), (8.5, 4.3, 8.5), K), cube("pera", (7.4, 4.3, 7.4), (8.6, 6, 8.6), "block/lb_rubber")])
    emit("pill", [cube("metade", (7, 0, 7.5), (8, 0.7, 8.5), Wt)], Wt)
    emit("pill_half", [cube("metade", (8, 0, 7.5), (9, 0.7, 8.5), "block/lb_pad")], "block/lb_pad")
    posts = []
    for i in range(7):
        x = 2.3 + i * 1.9
        posts += [cube(f"divisa{i}", (x - 0.2, 3.3, 7.1), (x + 0.2, 3.9, 8.9), WOOD)]
    emit("test_tube_rack", [cube("base", (1.9, 0, 5.9), (14.1, 0.6, 10.1), DARK), cube("lado_o", (1.5, 0, 6.2), (2.1, 4.1, 9.8), DARK),
                            cube("lado_l", (13.9, 0, 6.2), (14.5, 4.1, 9.8), DARK), cube("ripa_f", (2.1, 3.3, 6.5), (13.9, 3.9, 7.1), WOOD),
                            cube("ripa_t", (2.1, 3.3, 8.9), (13.9, 3.9, 9.5), WOOD)] + posts, WOOD)

    # bico de gás: a chama fica sob o tubo, que o jogo desenha preso na garra (y 6,4)
    stand = [cube("base", (3.5, 0, 9.5), (12.5, 0.7, 13), K), cube("haste", (7.65, 0.7, 11.6), (8.35, 13.6, 12.3), S), cube("ponta", (7.5, 13.6, 11.45), (8.5, 14, 12.45), K),
             cube("presilha", (7.3, 9.6, 11.2), (8.7, 10.8, 12.7), K), cube("braco", (7.75, 9.9, 9), (8.25, 10.5, 11.3), S)] \
        + ring("garra", 7.1, 7.1, 8.9, 8.9, 9.9, 10.5, 0.3, S) \
        + [cube("pe", (5.5, 0, 5.5), (10.5, 0.8, 10.5), K), cube("cano", (7.3, 0.8, 7.3), (8.7, 3.4, 8.7), "block/lb_brass"),
           cube("anel", (7.05, 1.6, 7.05), (8.95, 2.2, 8.95), S), cube("boca", (7.1, 3.4, 7.1), (8.9, 3.8, 8.9), K),
           cube("registro", (4.8, 1, 7.6), (7.3, 1.5, 8.4), "block/lb_rubber")]
    emit("burner", stand, K)
    fl = {"north": "block/lb_flame", "south": "block/lb_flame", "east": None, "west": None, "up": None, "down": None}
    fs = {"east": "block/lb_flame", "west": "block/lb_flame", "north": None, "south": None, "up": None, "down": None}
    emit("burner_lit", stand + [G.cube("chama1", (6.5, 3.7, 8), (9.5, 6.7, 8.01), "block/lb_flame", faces=fl, full_uv=["north", "south"]),
                                G.cube("chama2", (8, 3.7, 6.5), (8.01, 6.7, 9.5), "block/lb_flame", faces=fs, full_uv=["east", "west"])], K, translucent=True)
    item_from_block("burner", 0.95, 0)

    body = [cube("pe", (4.2, 0, 4.2), (11.8, 0.6, 11.8), K), cube("corpo", (4, 0.6, 4), (12, 10.4, 12), Wt, faces={"up": K}),
            cube("faixa", (3.9, 8.6, 3.9), (12.1, 9.4, 12.1), S), cube("placa", (5.6, 3.2, 3.85), (10.4, 8, 4), "block/lb_bin_sign", full_uv=["north"]),
            cube("pedal", (6.8, 0.2, 2.9), (9.2, 0.7, 4.2), S)]
    emit("lab_bin", body + [cube("tampa", (3.7, 10.4, 3.7), (12.3, 11.2, 12.3), "block/lb_yellow"), cube("topo", (5, 11.2, 5), (11, 11.6, 11), "block/lb_yellow")], Wt)
    emit("lab_bin_open", body + [cube("tampa", (3.7, 10.4, 11.5), (12.3, 19, 12.3), "block/lb_yellow")], Wt)
    item_from_block("lab_bin", 0.95, 0)

    facing = (("north", 0), ("east", 90), ("south", 180), ("west", 270))
    for name, prop, on in (("burner", "lit", "burner_lit"), ("lab_bin", "open", "lab_bin_open")):
        v = {}
        for f, y in facing:
            for state, model in (("false", name), ("true", on)):
                v[f"facing={f},{prop}={state}"] = {"model": "closelook:block/" + model, **({"y": y} if y else {})}
        G.write_json(os.path.join(G.ASSETS, "blockstates", name + ".json"), {"variants": v})
        G.write_json(os.path.join(DATA, "loot_tables", "blocks", name + ".json"), {
            "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "closelook:" + name}],
                                                  "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    tag = os.path.join(os.path.dirname(DATA), "minecraft", "tags", "blocks", "mineable", "pickaxe.json")
    t = json.load(open(tag, encoding="utf-8"))
    for b in ("closelook:burner", "closelook:lab_bin"):
        if b not in t["values"]:
            t["values"].append(b)
    G.write_json(tag, t)


# ------------------------------------------------------------------ ícones
OUT, INK = (120, 148, 160, 255), (58, 70, 80, 255)
PANE, SHINE = (214, 234, 240, 120), (250, 255, 255, 230)


def layered(name, base, liquid, extra=None):
    """Ícone com a camada do líquido, pintada pelo jogo na cor do que está dentro."""
    icon(name, base)
    icon(name + "_liquid", liquid)
    item_model(name + "_filled", ["item/" + name, "item/" + name + "_liquid"])
    path = os.path.join(G.ASSETS, "models", "item", name + ".json")
    G.write_json(path, {"parent": "minecraft:item/generated", "textures": {"layer0": "closelook:item/" + name},
                        "overrides": [{"predicate": {"closelook:liquid": 1}, "model": f"closelook:item/{name}_filled"}]})


def diagonal(d, pts, c):
    for p in pts:
        d.point(p, fill=c)


def icons():
    def syringe(d):
        diagonal(d, [(1, 14), (2, 13), (3, 12)], (176, 186, 194, 255))
        for i in range(6):
            diagonal(d, [(4 + i, 10 - i), (5 + i, 12 - i)], OUT)
            diagonal(d, [(4 + i, 11 - i), (5 + i, 11 - i), (5 + i, 10 - i)], PANE)
        diagonal(d, [(4, 12), (3, 11)], OUT)
        diagonal(d, [(9, 4), (10, 5), (11, 6), (8, 3), (12, 7)], (236, 240, 240, 255))
        diagonal(d, [(11, 4), (12, 3), (11, 5), (12, 4)], (206, 212, 214, 255))
        diagonal(d, [(12, 1), (13, 2), (14, 3), (13, 3)], (236, 240, 240, 255))
    icon("syringe", syringe)
    icon("syringe_liquid", lambda d: [diagonal(d, [(4 + i, 11 - i), (5 + i, 11 - i), (5 + i, 10 - i)], (255, 255, 255, 235)) for i in range(4)])

    def dropper(d):
        diagonal(d, [(2, 13), (3, 12)], OUT)
        for i in range(5):
            diagonal(d, [(4 + i, 10 - i), (5 + i, 12 - i)], OUT)
            diagonal(d, [(4 + i, 11 - i), (5 + i, 11 - i)], PANE)
        diagonal(d, [(8, 5), (9, 6), (10, 7)], INK)
        for i in range(3):
            diagonal(d, [(9 + i, 5 - i), (10 + i, 5 - i), (10 + i, 6 - i), (11 + i, 5 - i)], (190, 58, 48, 255))
        diagonal(d, [(10, 3), (11, 2), (12, 1)], (230, 112, 96, 255))
        diagonal(d, [(13, 2), (13, 4), (12, 5)], (132, 34, 30, 255))
    layered("dropper", dropper, lambda d: [diagonal(d, [(4 + i, 11 - i), (5 + i, 11 - i)], (255, 255, 255, 235)) for i in range(4)])

    def pill_a(d):
        for i in range(5):
            diagonal(d, [(4 + i, 9 - i + 1), (5 + i, 10 - i + 1)], (240, 240, 236, 255))
        d.polygon([(3, 10), (7, 6), (10, 9), (6, 13), (4, 12)], fill=(240, 240, 236, 255), outline=(150, 150, 146, 255))

    def pill_b(d):
        d.polygon([(7, 6), (10, 3), (12, 4), (13, 6), (10, 9)], fill=(255, 255, 255, 255), outline=(176, 176, 176, 255))
        diagonal(d, [(10, 4), (9, 5)], (255, 255, 255, 255))
    icon("pill", pill_a)
    icon("pill_half", pill_b)
    item_model("pill", ["item/pill", "item/pill_half"])

    def rack(tubes):
        def draw(d):
            if tubes:
                for i, c in enumerate([(216, 58, 52), (76, 175, 80), (58, 100, 216), (235, 203, 58)]):
                    x = 3 + i * 3
                    d.rectangle([x, 2, x + 1, 11], fill=(222, 238, 244, 220))
                    d.rectangle([x, 6, x + 1, 11], fill=c + (255,))
                    d.point((x, 6), fill=tuple(min(255, v + 60) for v in c) + (255,))
                    d.line([(x, 1), (x + 1, 1)], fill=OUT)
            d.rectangle([1, 5, 14, 6], fill=(164, 112, 66, 255))
            d.line([(1, 6), (14, 6)], fill=(124, 80, 46, 255))
            d.rectangle([1, 12, 14, 13], fill=(132, 86, 50, 255))
            d.line([(1, 14), (14, 14)], fill=(86, 54, 32, 255))
            for x in (1, 14):
                d.line([(x, 4), (x, 13)], fill=(104, 66, 38, 255))
        return draw
    icon("test_tube_rack", rack(False))
    icon("test_tube_rack_full", rack(True))
    item_model("test_tube_rack_full", ["item/test_tube_rack_full"])
    G.write_json(os.path.join(G.ASSETS, "models", "item", "test_tube_rack.json"), {
        "parent": "minecraft:item/generated", "textures": {"layer0": "closelook:item/test_tube_rack"},
        "overrides": [{"predicate": {"closelook:filled": 1}, "model": "closelook:item/test_tube_rack_full"}]})
    samples()


def bag(d, old=False):
    """Saquinho de provas: plástico com fecho vermelho, brilho e etiqueta."""
    film = (210, 206, 178, 190) if old else (222, 236, 240, 176)
    edge = (128, 122, 92, 255) if old else (126, 148, 158, 255)
    d.rectangle([2, 1, 13, 14], fill=film, outline=edge)
    d.line([(3, 2), (12, 2)], fill=(206, 70, 56, 255))
    d.line([(3, 3), (12, 3)], fill=(146, 44, 36, 255))
    for x in (4, 7, 10):
        d.point((x, 2), fill=(240, 130, 112, 255))
    d.line([(3, 5), (3, 10)], fill=(255, 255, 255, 170))
    d.rectangle([4, 11, 11, 13], fill=(248, 244, 228, 255))
    d.line([(5, 12), (9, 12)], fill=(70, 66, 60, 255))
    d.point((11, 11), fill=(206, 70, 56, 255))


def samples():
    icon("sample", bag)

    def vial(d):
        d.rectangle([6, 4, 9, 10], fill=(234, 246, 250, 210), outline=(140, 164, 176, 255))
        d.line([(6, 4), (9, 4)], fill=(60, 70, 80, 255))
    icon("sample_vial", vial)
    icon("sample_drop", lambda d: (d.rectangle([7, 6, 8, 9], fill=(255, 255, 255, 255)), d.point((7, 6), fill=(255, 255, 255, 255))))

    def crumbs(d):
        for x, y, w in ((4, 8, 2), (6, 6, 2), (8, 8, 3), (10, 6, 1), (6, 9, 1), (9, 5, 1)):
            d.rectangle([x, y, x + w, y + 1], fill=(255, 255, 255, 255))
            d.line([(x, y + 1), (x + w, y + 1)], fill=(196, 196, 196, 255))
    icon("sample_crumbs", crumbs)

    def swab(d):
        d.line([(5, 9), (10, 4)], fill=(232, 220, 190, 255))
        d.rectangle([4, 8, 6, 10], fill=(255, 255, 255, 255))
        d.point((4, 10), fill=(206, 150, 146, 255))
        d.point((5, 10), fill=(206, 150, 146, 255))
    icon("sample_swab", swab)
    icon("sample_old_bag", lambda d: bag(d, True))

    def mould(d):
        for p in ((6, 7), (7, 6), (7, 7), (8, 7), (8, 8), (9, 6), (6, 9), (10, 9)):
            d.point(p, fill=(92, 98, 52, 255))
        for p in ((5, 8), (9, 8), (7, 9), (10, 7)):
            d.point(p, fill=(132, 134, 84, 255))
    icon("sample_mould", mould)
    item_model("sample_food", ["item/sample", "item/sample_crumbs"])
    item_model("sample_print", ["item/sample", "item/sample_swab"])
    item_model("sample_old", ["item/sample_old_bag", "item/sample_mould"])
    # layer1 é a que o jogo pinta com a cor do líquido; o vidro fica por cima do saquinho, no fundo
    G.write_json(os.path.join(G.ASSETS, "models", "item", "sample.json"), {
        "parent": "minecraft:item/generated", "textures": {"layer0": "closelook:item/sample_with_vial", "layer1": "closelook:item/sample_drop"},
        "overrides": [{"predicate": {"closelook:sample": 0.25}, "model": "closelook:item/sample_food"},
                      {"predicate": {"closelook:sample": 0.5}, "model": "closelook:item/sample_print"},
                      {"predicate": {"closelook:sample": 1}, "model": "closelook:item/sample_old"}]})

    def both(d):
        bag(d)
        vial(d)
    icon("sample_with_vial", both)
    os.remove(os.path.join(G.ASSETS, "textures", "item", "sample_vial.png"))


# ------------------------------------------------------------------ receitas
def recipes():
    def i(x):
        return {"item": x if ":" in x else "minecraft:" + x}

    def shaped(name, pattern, key, count=1):
        recipe(name, {"type": "minecraft:crafting_shaped", "pattern": pattern, "key": key, "result": {"item": "closelook:" + name, "count": count}})

    planks, slab = {"tag": "minecraft:planks"}, {"tag": "minecraft:wooden_slabs"}
    shaped("test_tube_rack", ["SSS", "P P", "SSS"], {"S": slab, "P": planks})
    shaped("dropper", ["R", "G", "G"], {"R": i("slime_ball"), "G": i("glass_pane")}, 2)
    shaped("syringe", ["I", "G", "N"], {"I": i("iron_nugget"), "G": i("glass_pane"), "N": i("iron_ingot")}, 2)
    shaped("burner", [" I ", "CIF", "III"], {"I": i("iron_ingot"), "C": i("copper_ingot"), "F": i("flint_and_steel")})
    shaped("lab_bin", ["YYY", "I I", "III"], {"Y": i("yellow_dye"), "I": i("iron_ingot")})


if __name__ == "__main__":
    textures()
    models()
    icons()
    recipes()
