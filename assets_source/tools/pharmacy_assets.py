"""Farmácia: frasco laranja, caixinha, xarope, prensa de comprimidos e agitador.

Rode nesta pasta: python pharmacy_assets.py
Escreve as texturas e os modelos do mod e os .bbmodel editáveis em assets_source/blockbench.
"""
import json
import os

from PIL import Image, ImageDraw

import generate_assets as G
from desk_lab_assets import DATA, TEXTURES, emit, recipe, tex
from furniture_assets import noise

K, S, Wt, PAD = "block/lb_black", "block/lb_steel", "block/lb_white", "block/lb_pad"
for _k in (K, S, Wt, PAD, "block/lb_vessel", "block/lb_rubber"):
    G.TEXTURES[_k] = lambda k=_k: Image.open(os.path.join(TEXTURES, k + ".png")).convert("RGBA")
cube = G.cube


def plastic(rgb, alpha):
    """Plástico colorido que deixa ver dentro, com um risco de luz."""
    g = Image.new("RGBA", (16, 16), rgb + (alpha,))
    p = g.load()
    light = tuple(min(255, c + 60) for c in rgb)
    for y in range(16):
        for x in (0, 15):
            p[x, y] = tuple(int(c * 0.8) for c in rgb) + (min(255, alpha + 50),)
        if y % 8 < 6:
            p[6, y] = p[7, y] = light + (min(255, alpha + 30),)
    return g


def textures():
    # claro: quem dá a cor é o corante (laranja no frasco e âmbar no xarope, de fábrica)
    tex("block/md_glass", plastic((226, 226, 226), 178))
    cap = noise((240, 240, 236), 1301, 0.02)
    d = ImageDraw.Draw(cap)
    for x in range(0, 16, 2):
        d.line([(x, 0), (x, 15)], fill=(206, 206, 202, 255))
    tex("block/md_cap", cap)
    tex("block/md_cap_top", noise((246, 246, 242), 1302, 0.015))
    tex("block/md_label", noise((250, 249, 243), 1303, 0.008))
    card = noise((244, 244, 240), 1304, 0.012)
    tex("block/md_card", card)
    tex("block/md_card_tint", noise((232, 232, 232), 1305, 0.015))
    tex("block/md_beige", noise((214, 208, 194), 1306, 0.02))
    plate = noise((58, 62, 70), 1307, 0.05)
    d = ImageDraw.Draw(plate)
    d.ellipse([1, 1, 14, 14], outline=(120, 126, 136, 255))
    tex("block/md_plate", plate)


def jar(glass, half, body, shoulder):
    a, b = 8 - half, 8 + half
    e = [cube("vidro", (a, 0, a), (b, body, b), glass)]
    if shoulder:
        e.append(cube("ombro", (a + 0.4, body, a + 0.4), (b - 0.4, body + shoulder, b - 0.4), glass, faces={"down": None}))
    return e


def label(half, y0, y1, side):
    """Rótulo colado na frente (sul), dobrado para os lados."""
    a, b = 8 - half - 0.06, 8 + half + 0.06
    off = {"up": None, "down": None, "north": None}
    return [cube("rotulo", (a, y0, 8 - side), (b, y1, b), "block/md_label", faces=off)]


def tinted(name):
    """O vidro e a faixa da caixinha são pintados pelo jogo, na cor do corante; o que está dentro, na cor do remédio."""
    p = os.path.join(G.ASSETS, "models", "block", name + ".json")
    m = json.load(open(p, encoding="utf-8"))
    keys = {"#" + k for k, v in m["textures"].items() if v.endswith((":block/md_card_tint", ":block/md_glass"))}
    for e in m["elements"]:
        for f in e["faces"].values():
            if e.get("name") in ("comprimidos", "xarope"):
                f["tintindex"] = 1
            elif f["texture"] in keys:
                f["tintindex"] = 0
    G.write_json(p, m)


HAND = {"gui": {"rotation": [14, -24, 0], "translation": [0, 7.6, 0], "scale": [2.3] * 3}, "ground": {"translation": [0, 3, 0], "scale": [0.9] * 3},
        "fixed": {"rotation": [0, 180, 0], "translation": [0, 5.6, 0], "scale": [1.6] * 3},
        "firstperson_righthand": {"rotation": [0, 12, 0], "translation": [-1, 5, 0], "scale": [0.85] * 3},
        "firstperson_lefthand": {"rotation": [0, 12, 0], "translation": [-1, 5, 0], "scale": [0.85] * 3},
        "thirdperson_righthand": {"rotation": [75, 180, 0], "translation": [0, 2.4, 3.4], "scale": [0.7] * 3}}


def models():
    bottle = jar("block/md_glass", 1.9, 4, 0) + label(1.9, 0.8, 3.5, 0.8) + [
        cube("tampa", (6, 4, 6), (10, 5.3, 10), "block/md_cap", faces={"up": "block/md_cap_top", "down": "block/md_cap_top"}),
        cube("tampa_alto", (6.5, 5.3, 6.5), (9.5, 5.5, 9.5), "block/md_cap_top")]
    emit("pill_bottle", bottle, "block/md_glass", translucent=True)
    emit("pill_bottle_full", [cube("comprimidos", (6.5, 0.3, 6.5), (9.5, 2.7, 9.5), Wt)] + bottle, "block/md_glass", translucent=True)
    syrup = jar("block/md_glass", 1.8, 4.4, 0.5) + label(1.8, 0.9, 3.7, 0.8) + [
        cube("gargalo", (7.2, 4.9, 7.2), (8.8, 5.4, 8.8), "block/md_glass"),
        cube("tampa", (6.9, 5.4, 6.9), (9.1, 6.4, 9.1), "block/md_cap", faces={"up": "block/md_cap_top", "down": "block/md_cap_top"})]
    emit("syrup_bottle", syrup, "block/md_glass", translucent=True)
    emit("syrup_bottle_full", [cube("xarope", (6.6, 0.25, 6.6), (9.4, 3.9, 9.4), Wt)] + syrup, "block/md_glass", translucent=True)
    T = "block/md_card_tint"
    emit("medicine_box", [cube("caixa", (5, 0, 7), (11, 3.6, 9), "block/md_card", faces={"up": T}), cube("faixa", (4.97, 0, 6.97), (11.03, 0.7, 9.03), T, faces={"up": None}),
                          cube("faixa_alta", (4.97, 2.9, 6.97), (11.03, 3.62, 9.03), T)], "block/md_card")
    for n in ("medicine_box", "pill_bottle", "pill_bottle_full", "syrup_bottle", "syrup_bottle_full"):
        tinted(n)
    for n, m in (("pill_bottle", "pill_bottle"), ("syrup_bottle", "syrup_bottle"), ("medicine_box", "medicine_box")):
        display = json.loads(json.dumps(HAND))
        if n == "medicine_box":
            display["gui"]["translation"][1] = 9.2
        data = {"parent": "closelook:block/" + m, "gui_light": "front", "display": display}
        if n != "medicine_box":
            G.write_json(os.path.join(G.ASSETS, "models", "item", n + "_full.json"), {"parent": f"closelook:block/{m}_full", "gui_light": "front", "display": display})
            data["overrides"] = [{"predicate": {"closelook:filled": 1}, "model": f"closelook:item/{n}_full"}]
        G.write_json(os.path.join(G.ASSETS, "models", "item", n + ".json"), data)

    # prensa: coluna atrás, punção que desce, forma embaixo e o pratinho na frente
    press = [cube("base", (3, 0, 3), (13, 1.4, 13), "block/md_beige"), cube("pes", (3.4, -0.0, 3.4), (12.6, 0.3, 12.6), K),
             cube("coluna", (6, 1.4, 10), (10, 13, 12.6), "block/md_beige"), cube("braco", (6, 11, 6), (10, 13.4, 10), "block/md_beige"),
             cube("topo", (5.6, 13.4, 5.6), (10.4, 13.9, 12.8), S), cube("matriz", (6, 1.4, 6), (10, 3.6, 10), S, faces={"up": "block/md_plate"}),
             cube("bandeja", (5, 1.4, 3.3), (11, 1.7, 5.9), S), cube("beira_f", (5, 1.7, 3.3), (11, 2.2, 3.6), S), cube("beira_o", (5, 1.7, 3.6), (5.3, 2.2, 5.9), S),
             cube("beira_l", (10.7, 1.7, 3.6), (11, 2.2, 5.9), S), cube("calha", (7, 1.7, 5.4), (9, 2.6, 6), S)]
    head = [cube("puncao", (7, 6.6, 7), (9, 11.2, 9), S), cube("ponta", (6.6, 5.9, 6.6), (9.4, 6.6, 9.4), K),
            cube("eixo", (10, 11.6, 7.6), (11.2, 12.4, 8.4), S), cube("alavanca", (11.2, 11.7, 3.4), (11.8, 12.3, 8.4), S), cube("bola", (10.9, 11.4, 2.4), (12.1, 12.6, 3.6), "block/lb_rubber")]
    emit("pill_press", press, "block/md_beige")
    emit("pill_press_head", head, S)
    emit("pill_press_item", press + head, "block/md_beige")
    beaker = [cube("vidro_n", (5.4, 4.2, 5.4), (10.6, 9.4, 5.6), "block/lb_vessel"), cube("vidro_s", (5.4, 4.2, 10.4), (10.6, 9.4, 10.6), "block/lb_vessel"),
              cube("vidro_o", (5.4, 4.2, 5.6), (5.6, 9.4, 10.4), "block/lb_vessel"), cube("vidro_l", (10.4, 4.2, 5.6), (10.6, 9.4, 10.4), "block/lb_vessel")]
    stirrer = [cube("corpo", (3, 0.3, 2.6), (13, 3.6, 13.4), Wt), cube("pe", (3.4, 0, 3), (12.6, 0.3, 13), K), cube("chapa", (4, 3.6, 4), (12, 4.1, 12), S, faces={"up": "block/md_plate"}),
               cube("visor", (3.8, 1.2, 2.5), (8.2, 2.8, 2.6), K), cube("botao", (9.6, 1.1, 2.2), (11.4, 2.9, 2.6), K), cube("traco", (10.4, 2.2, 2.15), (10.6, 2.8, 2.2), Wt)] + beaker
    emit("stirrer", stirrer, Wt, translucent=True)
    emit("stirrer_bar", [cube("barra", (6.7, 0, 7.75), (9.3, 0.4, 8.25), Wt), cube("meio", (7.8, -0.02, 7.7), (8.2, 0.42, 8.3), "block/lb_rubber")], Wt)
    for n, m in (("pill_press", "pill_press_item"), ("stirrer", "stirrer")):
        G.write_json(os.path.join(G.ASSETS, "models", "item", n + ".json"), {"parent": "closelook:block/" + m, "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, 0 if n == "pill_press" else 1.6, 0], "scale": [0.62 if n == "pill_press" else 0.75] * 3},
            "ground": {"translation": [0, 3, 0], "scale": [0.4] * 3}, "fixed": {"scale": [0.6] * 3},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 3, 0], "scale": [0.4] * 3},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 3, 0], "scale": [0.4] * 3},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375] * 3}}})
        v = {f"facing={f}": {"model": "closelook:block/" + n, **({"y": y} if y else {})} for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}
        G.write_json(os.path.join(G.ASSETS, "blockstates", n + ".json"), {"variants": v})
        G.write_json(os.path.join(DATA, "loot_tables", "blocks", n + ".json"), {
            "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "closelook:" + n}],
                                                  "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    tag = os.path.join(os.path.dirname(DATA), "minecraft", "tags", "blocks", "mineable", "pickaxe.json")
    t = json.load(open(tag, encoding="utf-8"))
    for b in ("closelook:pill_press", "closelook:stirrer"):
        if b not in t["values"]:
            t["values"].append(b)
    G.write_json(tag, t)


def recipes():
    def i(x):
        return {"item": x if ":" in x else "minecraft:" + x}

    def shaped(name, pattern, key, count=1):
        recipe(name, {"type": "minecraft:crafting_shaped", "pattern": pattern, "key": key, "result": {"item": "closelook:" + name, "count": count}})
    shaped("pill_bottle", ["P", "O", "G"], {"P": i("paper"), "O": i("orange_dye"), "G": i("glass_bottle")}, 2)
    shaped("syrup_bottle", ["P", "B", "G"], {"P": i("paper"), "B": i("brown_dye"), "G": i("glass_bottle")}, 2)
    shaped("medicine_box", ["PPP", "P P", "PPP"], {"P": i("paper")}, 4)
    shaped("pill_press", ["III", "IPI", "SSS"], {"I": i("iron_ingot"), "P": i("piston"), "S": i("smooth_stone")})
    shaped("stirrer", ["G", "R", "I"], {"G": i("glass"), "R": i("redstone_block"), "I": i("iron_block")})


if __name__ == "__main__":
    textures()
    models()
    recipes()
