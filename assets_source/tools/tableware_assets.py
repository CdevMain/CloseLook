"""
Louça e fumo: prato, pote, talheres, guardanapo (tingível), vaso de vidro e de cerâmica, jarra de suco, cinzeiro,
caixa de charutos, charuto e bituca. Gera os ícones (16x16), os modelos 3D da mesa (models/block/<id>.json e o
.bbmodel em assets_source/blockbench/blocks para editar no Blockbench) e as receitas.

Uso: python tableware_assets.py
"""
import json
import os

from PIL import Image, ImageDraw

import generate_assets as G
from recorder_assets import tex, noise, DATA


def recipe(name, data):
    G.write_json(os.path.join(DATA, "recipes", name + ".json"), data)


def item_model(name, layers, overrides=None):
    m = {"parent": "minecraft:item/generated", "textures": {f"layer{i}": "closelook:" + k for i, k in enumerate(layers)}}
    if overrides:
        m["overrides"] = overrides
    G.write_json(os.path.join(G.ASSETS, "models", "item", name + ".json"), m)


def emit(name, elements, particle, translucent=False):
    G.emit("block", name, elements, particle, "blocks")
    if translucent:
        path = os.path.join(G.ASSETS, "models", "block", name + ".json")
        m = json.load(open(path, encoding="utf-8"))
        m["render_type"] = "minecraft:translucent"
        G.write_json(path, m)


def ring(prefix, x0, z0, x1, z1, y0, y1, t, texture):
    """Quatro paredes de um recipiente quadrado (de cima é oco)."""
    return [G.cube(prefix + "_n", (x0, y0, z0), (x1, y1, z0 + t), texture),
            G.cube(prefix + "_s", (x0, y0, z1 - t), (x1, y1, z1), texture),
            G.cube(prefix + "_o", (x0, y0, z0 + t), (x0 + t, y1, z1 - t), texture),
            G.cube(prefix + "_l", (x1 - t, y0, z0 + t), (x1, y1, z1 - t), texture)]


def textures():
    glass = Image.new("RGBA", (16, 16), (225, 240, 245, 70))
    gp = glass.load()
    for i in range(16):
        gp[0, i] = gp[i, 0] = (250, 255, 255, 140)
    tex("block/tw_glass", glass)
    tex("block/tw_ceramic", noise((244, 242, 236), 801, 0.025))
    tex("block/tw_ceramic_rim", noise((222, 218, 208), 802, 0.03))
    tex("block/tw_terracotta", noise((168, 92, 62), 803, 0.06))
    tex("block/tw_soil", noise((74, 52, 36), 804, 0.1))
    tex("block/tw_metal", noise((196, 200, 206), 805, 0.05))
    tex("block/tw_cloth", noise((246, 246, 246), 806, 0.035))   # branco: o guardanapo é tingido pela cor
    tex("block/tw_ash", noise((88, 86, 84), 807, 0.08))
    tex("block/tw_ashtray", noise((60, 64, 70), 808, 0.05))
    tex("block/tw_box_wood", noise((116, 64, 36), 809, 0.07))
    tex("block/tw_box_inner", noise((180, 140, 96), 810, 0.05))
    cigar = noise((110, 70, 40), 811, 0.08)
    cp = cigar.load()
    for x in range(16):  # anel dourado do charuto
        for y in (5, 6):
            cp[x, y] = (196, 156, 64, 255)
    tex("block/tw_cigar", cigar)
    tex("block/tw_cigar_band", noise((196, 156, 64), 813, 0.05))
    tip = noise((120, 118, 114), 812, 0.12)
    tex("block/tw_cigar_tip", tip)


def models():
    C, R, M = "block/tw_ceramic", "block/tw_ceramic_rim", "block/tw_metal"
    emit("plate", [G.cube("prato", (4.5, 0, 4.5), (11.5, 0.5, 11.5), C)]
         + ring("borda", 3.5, 3.5, 12.5, 12.5, 0.2, 0.9, 1, R), C)
    emit("bowl", [G.cube("fundo", (6, 0, 6), (10, 0.6, 10), C)]
         + ring("parede", 5, 5, 11, 11, 0.4, 3.2, 0.5, C), C)
    emit("cutlery", [G.cube("faca_lamina", (5.6, 0, 3.5), (6.6, 0.25, 8.5), M), G.cube("faca_cabo", (5.7, 0, 8.5), (6.5, 0.35, 12.5), M),
                     G.cube("garfo_cabo", (9.5, 0, 7.5), (10.3, 0.35, 12.5), M), G.cube("garfo_base", (9.0, 0, 6.5), (10.8, 0.25, 7.5), M),
                     G.cube("dente1", (9.0, 0, 3.8), (9.35, 0.25, 6.5), M), G.cube("dente2", (9.73, 0, 3.8), (10.07, 0.25, 6.5), M),
                     G.cube("dente3", (10.45, 0, 3.8), (10.8, 0.25, 6.5), M)], M)
    emit("napkin", [G.cube("guardanapo", (4.5, 0, 4.5), (11.5, 0.4, 11.5), "block/tw_cloth"),
                    G.cube("dobra", (4.5, 0.4, 4.5), (11.5, 0.7, 8), "block/tw_cloth")], "block/tw_cloth")
    # o guardanapo é tingido na mesa: as faces usam tintindex 0 (a cor vem do renderer)
    path = os.path.join(G.ASSETS, "models", "block", "napkin.json")
    m = json.load(open(path, encoding="utf-8"))
    for el in m["elements"]:
        for f in el["faces"].values():
            f["tintindex"] = 0
    G.write_json(path, m)
    emit("glass_vase", [G.cube("fundo", (6, 0, 6), (10, 0.5, 10), "block/tw_glass")]
         + ring("parede", 5.8, 5.8, 10.2, 10.2, 0.5, 7, 0.4, "block/tw_glass"), "block/tw_glass", translucent=True)
    emit("ceramic_vase", [G.cube("corpo", (5.5, 0, 5.5), (10.5, 5, 10.5), "block/tw_terracotta"),
                          G.cube("gargalo", (6.5, 5, 6.5), (9.5, 7, 9.5), "block/tw_terracotta",
                                 faces={"up": "block/tw_soil"})], "block/tw_terracotta")
    emit("juice_jug", [G.cube("fundo", (5.5, 0, 5.5), (10.5, 0.6, 10.5), "block/tw_glass")]
         + ring("parede", 5.5, 5.5, 10.5, 10.5, 0.6, 8, 0.4, "block/tw_glass")
         + [G.cube("bico", (7.3, 7.2, 4.8), (8.7, 8, 5.5), "block/tw_glass"),
            G.cube("asa_topo", (10.5, 6.2, 7.5), (12, 6.8, 8.5), "block/tw_glass"),
            G.cube("asa_lado", (11.4, 2, 7.5), (12, 6.2, 8.5), "block/tw_glass"),
            G.cube("asa_base", (10.5, 1.6, 7.5), (12, 2.2, 8.5), "block/tw_glass")], "block/tw_glass", translucent=True)
    emit("ashtray", [G.cube("fundo", (5, 0, 5), (11, 0.5, 11), "block/tw_ashtray", faces={"up": "block/tw_ash"})]
         + ring("borda", 5, 5, 11, 11, 0.5, 1.4, 0.8, "block/tw_ashtray")
         + [G.cube("apoio", (7.5, 1.4, 4.6), (8.5, 1.6, 5.4), "block/tw_ashtray")], "block/tw_ashtray")
    emit("cigar_box", [G.cube("fundo", (4, 0, 5), (12, 0.6, 11), "block/tw_box_wood", faces={"up": "block/tw_box_inner"})]
         + ring("lado", 4, 5, 12, 11, 0.6, 2.6, 0.5, "block/tw_box_wood")
         + [G.cube("tampa", (4, 2.6, 10.5), (12, 8.6, 11), "block/tw_box_wood", faces={"north": "block/tw_box_inner"})],
         "block/tw_box_wood")
    emit("cigar_box_closed", [G.cube("fundo", (4, 0, 5), (12, 0.6, 11), "block/tw_box_wood")]
         + ring("lado", 4, 5, 12, 11, 0.6, 2.6, 0.5, "block/tw_box_wood")
         + [G.cube("tampa", (3.9, 2.6, 4.9), (12.1, 3.1, 11.1), "block/tw_box_wood"),
            G.cube("selo", (6.5, 3.1, 7.2), (9.5, 3.15, 8.8), "block/tw_cigar_band")], "block/tw_box_wood")
    emit("cigar_lying", [G.cube("charuto", (7.6, 0, 5.5), (8.4, 0.8, 10.5), "block/tw_cigar"),
                         G.cube("ponta", (7.6, 0, 5.2), (8.4, 0.8, 5.5), "block/tw_cigar_tip")], "block/tw_cigar")
    emit("cigar_butt_lying", [G.cube("bituca", (7.6, 0, 7.6), (8.4, 0.7, 9.6), "block/tw_cigar"),
                              G.cube("cinza", (7.6, 0, 7.3), (8.4, 0.7, 7.6), "block/tw_ash")], "block/tw_cigar")


def icon(name, draw, extra=None):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    draw(ImageDraw.Draw(img))
    tex("item/" + name, img)
    if extra:
        for suffix, fn in extra.items():
            e = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
            fn(ImageDraw.Draw(e))
            tex("item/" + name + "_" + suffix, e)


WHITE, EDGE = (246, 244, 238, 255), (170, 166, 156, 255)
GLASS, GLASS_EDGE = (214, 232, 240, 110), (170, 196, 208, 255)


def icons():
    filled_over = [{"predicate": {"closelook:liquid": 0.5}, "model": None}, {"predicate": {"closelook:liquid": 1}, "model": None}]

    def holder(name, draw, food_box, stain_box):
        icon(name, draw, {
            "food": lambda d: (d.ellipse(food_box, fill=(196, 120, 64, 255), outline=(140, 80, 40, 255)),
                               d.point([(food_box[0] + 2, food_box[1] + 1)], fill=(240, 200, 120, 255))),
            "residue": lambda d: d.ellipse(stain_box, fill=(255, 255, 255, 190))})
        item_model(name + "_filled", ["item/" + name, "item/" + name + "_food"])
        item_model(name + "_dirty", ["item/" + name, "item/" + name + "_residue"])
        item_model(name, ["item/" + name], [{"predicate": {"closelook:liquid": 0.5}, "model": f"closelook:item/{name}_dirty"},
                                            {"predicate": {"closelook:liquid": 1}, "model": f"closelook:item/{name}_filled"}])

    holder("plate", lambda d: (d.ellipse([1, 4, 14, 12], fill=WHITE, outline=EDGE), d.ellipse([4, 6, 11, 10], outline=(224, 220, 210, 255))),
           [5, 6, 10, 9], [4, 6, 11, 10])
    holder("bowl", lambda d: (d.pieslice([2, 2, 13, 14], 0, 180, fill=WHITE, outline=EDGE), d.ellipse([2, 5, 13, 9], fill=(214, 210, 200, 255), outline=EDGE)),
           [4, 4, 11, 8], [4, 6, 11, 8])
    icon("cutlery", lambda d: (d.line([(5, 2), (5, 14)], fill=(196, 200, 206, 255), width=2), d.line([(4, 2), (4, 7)], fill=(150, 154, 160, 255)),
                               d.line([(10, 7), (10, 14)], fill=(196, 200, 206, 255), width=2),
                               d.line([(9, 2), (9, 6)], fill=(196, 200, 206, 255)), d.line([(11, 2), (11, 6)], fill=(196, 200, 206, 255)),
                               d.line([(9, 6), (11, 6)], fill=(196, 200, 206, 255))),
         {"residue": lambda d: (d.rectangle([4, 3, 6, 6], fill=(255, 255, 255, 180)), d.rectangle([9, 3, 11, 5], fill=(255, 255, 255, 180)))})
    item_model("cutlery_dirty", ["item/cutlery", "item/cutlery_residue"])
    item_model("cutlery", ["item/cutlery"], [{"predicate": {"closelook:liquid": 0.5}, "model": "closelook:item/cutlery_dirty"}])
    # guardanapo em tons de cinza claro: a cor vem do tingimento (camada 0)
    icon("napkin", lambda d: (d.polygon([(2, 4), (13, 3), (14, 12), (3, 13)], fill=(250, 250, 250, 255), outline=(190, 190, 190, 255)),
                              d.line([(2, 4), (14, 12)], fill=(214, 214, 214, 255))))
    item_model("napkin", ["item/napkin"])

    def vase(name, body, outline):
        icon(name, lambda d: (d.rectangle([5, 7, 10, 14], fill=body, outline=outline), d.rectangle([6, 5, 9, 7], fill=body, outline=outline)),
             {"flower": lambda d: (d.line([(7, 1), (7, 6)], fill=(60, 140, 50, 255)), d.ellipse([5, 0, 9, 3], fill=(220, 60, 70, 255)))})
        item_model(name + "_flower", ["item/" + name, "item/" + name + "_flower"])
        item_model(name, ["item/" + name], [{"predicate": {"closelook:liquid": 1}, "model": f"closelook:item/{name}_flower"}])

    vase("glass_vase", GLASS, GLASS_EDGE)
    vase("ceramic_vase", (168, 92, 62, 255), (110, 58, 38, 255))
    icon("juice_jug", lambda d: (d.rectangle([3, 3, 10, 14], fill=GLASS, outline=GLASS_EDGE), d.line([(11, 5), (12, 5), (12, 11), (11, 11)], fill=GLASS_EDGE)),
         {"liquid": lambda d: d.rectangle([4, 7, 9, 13], fill=(255, 255, 255, 235))})
    item_model("juice_jug_filled", ["item/juice_jug", "item/juice_jug_liquid"])
    item_model("juice_jug", ["item/juice_jug"], [{"predicate": {"closelook:liquid": 1}, "model": "closelook:item/juice_jug_filled"}])
    icon("ashtray", lambda d: (d.ellipse([1, 6, 14, 13], fill=(60, 64, 70, 255), outline=(36, 38, 42, 255)), d.ellipse([4, 8, 11, 11], fill=(88, 86, 84, 255))),
         {"butts": lambda d: (d.line([(5, 9), (9, 8)], fill=(110, 70, 40, 255), width=2), d.point([(5, 9)], fill=(150, 150, 150, 255)))})
    item_model("ashtray_full", ["item/ashtray", "item/ashtray_butts"])
    item_model("ashtray", ["item/ashtray"], [{"predicate": {"closelook:liquid": 1}, "model": "closelook:item/ashtray_full"}])
    icon("cigar_box", lambda d: (d.rectangle([1, 6, 14, 13], fill=(116, 64, 36, 255), outline=(70, 38, 20, 255)),
                                 d.rectangle([1, 2, 14, 6], fill=(140, 80, 46, 255), outline=(70, 38, 20, 255)),
                                 d.rectangle([5, 8, 10, 10], fill=(196, 156, 64, 255))),
         {"cigars": lambda d: [d.line([(3 + i * 2, 4), (3 + i * 2, 6)], fill=(110, 70, 40, 255)) for i in range(5)]})
    item_model("cigar_box_full", ["item/cigar_box", "item/cigar_box_cigars"])
    item_model("cigar_box", ["item/cigar_box"], [{"predicate": {"closelook:liquid": 1}, "model": "closelook:item/cigar_box_full"}])
    icon("cigar", lambda d: (d.line([(2, 13), (12, 3)], fill=(110, 70, 40, 255), width=3), d.line([(9, 6), (10, 5)], fill=(196, 156, 64, 255), width=3),
                             d.point([(12, 3)], fill=(120, 118, 114, 255))),
         {"lit": lambda d: (d.point([(13, 2)], fill=(255, 120, 40, 255)), d.point([(12, 2)], fill=(255, 190, 80, 255)),
                            d.point([(14, 0)], fill=(200, 200, 200, 160)))})
    item_model("cigar_lit", ["item/cigar", "item/cigar_lit"])
    item_model("cigar", ["item/cigar"], [{"predicate": {"closelook:lit": 1}, "model": "closelook:item/cigar_lit"}])
    icon("cigar_butt", lambda d: (d.line([(5, 11), (9, 7)], fill=(110, 70, 40, 255), width=3), d.point([(9, 7), (10, 6)], fill=(120, 118, 114, 255))))
    item_model("cigar_butt", ["item/cigar_butt"])


# Na mão: o charuto é 3D, deitado no eixo Z (a ponta acesa em z baixo, que fica para fora do punho); no inventário
# continua o ícone 2D. Na pose de fumar (a da corneta) o punho vai à boca e o charuto aponta para a frente.
HAND_DISPLAY = {
    "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 0.5, 0], "scale": [0.7, 0.7, 0.7]},
    "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 0.5, 0], "scale": [0.7, 0.7, 0.7]},
    "firstperson_righthand": {"rotation": [0, -12, 0], "translation": [0, 1, 0], "scale": [0.8, 0.8, 0.8]},
    "firstperson_lefthand": {"rotation": [0, 12, 0], "translation": [0, 1, 0], "scale": [0.8, 0.8, 0.8]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [0, 90, 0], "translation": [0, 0, 0], "scale": [0.8, 0.8, 0.8]},
    "head": {"rotation": [0, 0, 0], "translation": [0, 0, -6], "scale": [0.6, 0.6, 0.6]},
}


def cigar_hand_models():
    ember = Image.new("RGBA", (16, 16), (255, 110, 30, 255))
    ep = ember.load()
    for y in range(16):
        for x in range(16):
            if (x * 7 + y * 13) % 5 == 0:
                ep[x, y] = (255, 190, 80, 255)
            elif (x + y * 3) % 7 == 0:
                ep[x, y] = (110, 104, 98, 255)
    tex("block/tw_cigar_ember", ember)
    C, B, A, E = "block/tw_cigar", "block/tw_cigar_band", "block/tw_ash", "block/tw_cigar_ember"
    body = lambda z0: G.cube("charuto", (7.5, 7.5, z0), (8.5, 8.5, 10), C)
    band = G.cube("anel", (7.45, 7.45, 8.4), (8.55, 8.55, 9.0), B)
    variants = {
        "cigar_hand": [body(2.4), G.cube("ponta", (7.5, 7.5, 2.0), (8.5, 8.5, 2.4), C), band],
        "cigar_lit_hand": [body(2.6), G.cube("cinza", (7.55, 7.55, 2.1), (8.45, 8.45, 2.6), A),
                           G.cube("brasa", (7.6, 7.6, 1.8), (8.4, 8.4, 2.1), E), band],
        "cigar_butt_hand": [body(6.4), G.cube("cinza", (7.55, 7.55, 6.0), (8.45, 8.45, 6.4), A), band],
    }
    for name, els in variants.items():
        G.emit("item", name, els, C, "items", HAND_DISPLAY)

    def separate(name, hand, icon_tex, overrides=None):
        m = {"loader": "forge:separate_transforms",
             "base": {"parent": "closelook:item/" + hand},
             "perspectives": {"gui": {"parent": "minecraft:item/generated", "textures": {"layer0": "closelook:" + icon_tex}}}}
        if overrides:
            m["overrides"] = overrides
        G.write_json(os.path.join(G.ASSETS, "models", "item", name + ".json"), m)

    lit_icon = os.path.join(G.ASSETS, "models", "item", "cigar_lit.json")
    separate("cigar_lit", "cigar_lit_hand", "item/cigar")
    # o ícone aceso tem duas camadas (charuto + brasa): o 2D do inventário usa as duas
    m = json.load(open(lit_icon, encoding="utf-8"))
    m["perspectives"]["gui"]["textures"]["layer1"] = "closelook:item/cigar_lit"
    G.write_json(lit_icon, m)
    separate("cigar", "cigar_hand", "item/cigar", [{"predicate": {"closelook:lit": 1}, "model": "closelook:item/cigar_lit"}])
    separate("cigar_butt", "cigar_butt_hand", "item/cigar_butt")


def recipes():
    T = {"item": "minecraft:white_terracotta"}
    recipe("plate", {"type": "minecraft:crafting_shaped", "pattern": ["TTT"], "key": {"T": T},
                     "result": {"item": "closelook:plate", "count": 3}})
    recipe("bowl", {"type": "minecraft:crafting_shaped", "pattern": ["T T", " T "], "key": {"T": T},
                    "result": {"item": "closelook:bowl", "count": 2}})
    recipe("cutlery", {"type": "minecraft:crafting_shapeless",
                       "ingredients": [{"item": "minecraft:iron_nugget"}] * 3, "result": {"item": "closelook:cutlery"}})
    recipe("napkin", {"type": "minecraft:crafting_shapeless",
                      "ingredients": [{"item": "minecraft:white_carpet"}, {"item": "minecraft:paper"}],
                      "result": {"item": "closelook:napkin", "count": 4}})
    recipe("napkin_dye", {"type": "closelook:napkin_dye", "category": "misc"})
    recipe("glass_vase", {"type": "minecraft:crafting_shaped", "pattern": ["P P", "P P", " P "],
                          "key": {"P": {"item": "minecraft:glass_pane"}}, "result": {"item": "closelook:glass_vase"}})
    recipe("ceramic_vase", {"type": "minecraft:crafting_shaped", "pattern": ["T T", "T T", " T "],
                            "key": {"T": {"item": "minecraft:terracotta"}}, "result": {"item": "closelook:ceramic_vase"}})
    recipe("juice_jug", {"type": "minecraft:crafting_shaped", "pattern": ["P P", "P P", "PPP"],
                         "key": {"P": {"item": "minecraft:glass_pane"}}, "result": {"item": "closelook:juice_jug"}})
    recipe("ashtray", {"type": "minecraft:crafting_shaped", "pattern": ["B B", "BBB"],
                       "key": {"B": {"item": "minecraft:brick"}}, "result": {"item": "closelook:ashtray"}})
    recipe("cigar_box", {"type": "minecraft:crafting_shaped", "pattern": ["PSP", "PPP"],
                         "key": {"P": {"tag": "minecraft:planks"}, "S": {"item": "minecraft:paper"}},
                         "result": {"item": "closelook:cigar_box"}})
    recipe("cigar", {"type": "minecraft:crafting_shapeless",
                     "ingredients": [{"item": "minecraft:paper"}, {"item": "minecraft:dried_kelp"}],
                     "result": {"item": "closelook:cigar", "count": 2}})


def main():
    textures()
    models()
    icons()
    cigar_hand_models()
    recipes()
    print("ok")


if __name__ == "__main__":
    main()
