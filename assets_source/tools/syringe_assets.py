"""Seringa em 3D: corpo graduado e êmbolo que desce, e os ícones chapados do inventário.

Rode nesta pasta: python syringe_assets.py
Escreve os modelos do mod e os .bbmodel editáveis em assets_source/blockbench.
"""
import os

from PIL import Image, ImageDraw

import generate_assets as G
from desk_lab_assets import TEXTURES, emit

S, Wt, V, K = "block/lb_steel", "block/lb_white", "block/lb_vessel", "block/lb_rubber"
for _k in (S, Wt, V, K, "block/lb_black"):
    G.TEXTURES[_k] = lambda k=_k: Image.open(os.path.join(TEXTURES, k + ".png")).convert("RGBA")
cube = G.cube
# altura do fundo do êmbolo, da seringa vazia à cheia (em 1/16 de bloco)
LEVELS = [1.95, 2.6, 3.25, 3.9, 4.55]


def body():
    marks = [cube(f"risco{i}", (7.44, 2.3 + i * 0.6, 8.2), (7.46, 2.36 + i * 0.6, 8.56), "block/lb_black") for i in range(4)] \
        + [cube(f"traco{i}", (7.9, 2.3 + i * 0.6, 8.55), (8.56 - 0.2 * (i % 2), 2.36 + i * 0.6, 8.57), "block/lb_black") for i in range(4)]
    return [cube("agulha", (7.94, -1.2, 7.94), (8.06, 1.3, 8.06), S), cube("canhao", (7.8, 1.1, 7.8), (8.2, 1.5, 8.2), K),
            cube("bico", (7.7, 1.4, 7.7), (8.3, 1.75, 8.3), Wt), cube("vidro", (7.45, 1.75, 7.45), (8.55, 5.1, 8.55), V),
            cube("aba", (6.7, 5.1, 7.55), (9.3, 5.35, 8.45), Wt)] + marks


def plunger(y=0):
    """O êmbolo com o fundo em y."""
    return [cube("borracha", (7.52, y, 7.52), (8.48, y + 0.35, 8.48), "block/lb_black"), cube("haste", (7.86, y + 0.35, 7.86), (8.14, y + 3.5, 8.14), Wt),
            cube("haste2", (7.7, y + 0.35, 7.95), (8.3, y + 3.5, 8.05), Wt), cube("botao", (7.3, y + 3.5, 7.3), (8.7, y + 3.75, 8.7), Wt)]


DISPLAY = {"ground": {"translation": [0, 4, 0], "scale": [1.2] * 3}, "fixed": {"rotation": [0, 0, -45], "translation": [1.5, 1.5, 0], "scale": [1.9] * 3},
           "gui": {"rotation": [20, -30, -45], "scale": [2] * 3},
           # entre os dedos, com a agulha para a frente
           "firstperson_righthand": {"rotation": [108, 0, -16], "translation": [0, 3.6, 1], "scale": [1.35] * 3},
           "firstperson_lefthand": {"rotation": [108, 0, -16], "translation": [0, 3.6, 1], "scale": [1.35] * 3},
           "thirdperson_righthand": {"rotation": [-20, 0, 0], "translation": [0, 4.2, 1.2], "scale": [1.15] * 3},
           "thirdperson_lefthand": {"rotation": [-20, 0, 0], "translation": [0, 4.2, 1.2], "scale": [1.15] * 3}}


def tint(name):
    import json
    p = os.path.join(G.ASSETS, "models", "block", name + ".json")
    m = json.load(open(p, encoding="utf-8"))
    for e in m["elements"]:
        if e.get("name") == "liquido":
            for f in e["faces"].values():
                f["tintindex"] = 1
    G.write_json(p, m)


def item(name, **kw):
    G.write_json(os.path.join(G.ASSETS, "models", "item", name + ".json"), kw)


def main():
    emit("syringe", body(), V, translucent=True)
    emit("syringe_plunger", plunger(), Wt)
    for i, y in enumerate(LEVELS):
        liquid = [cube("liquido", (7.55, 1.8, 7.55), (8.45, y, 8.45), "block/lb_white")] if i else []
        emit(f"syringe_{i}", liquid + plunger(y) + body(), V, translucent=True)
        if i:
            tint(f"syringe_{i}")
        item(f"syringe_hand_{i}", parent=f"closelook:block/syringe_{i}", display=DISPLAY)
    item("syringe_flat", parent="minecraft:item/generated", textures={"layer0": "closelook:item/syringe"})
    item("syringe_flat_filled", parent="minecraft:item/generated", textures={"layer0": "closelook:item/syringe", "layer1": "closelook:item/syringe_liquid"})

    def split(i):
        return {"parent": "forge:item/default", "loader": "forge:separate_transforms", "base": {"parent": f"closelook:item/syringe_hand_{i}"},
                "perspectives": {"gui": {"parent": "closelook:item/syringe_flat" + ("_filled" if i else "")}}}
    for i in range(5):
        item(f"syringe_{i}", **split(i))

    def over(i, **p):
        return {"predicate": {"closelook:" + k: v for k, v in p.items()}, "model": f"closelook:item/syringe_{i}"}
    # vazia e em uso, enche; cheia e em uso, esvazia
    item("syringe", **split(0), overrides=[over(1, push=0.25), over(2, push=0.5), over(3, push=0.75), over(4, liquid=1),
                                         over(3, liquid=1, push=0.25), over(2, liquid=1, push=0.5), over(1, liquid=1, push=0.75)])
    old = os.path.join(G.ASSETS, "models", "item", "syringe_filled.json")
    if os.path.exists(old):
        os.remove(old)


if __name__ == "__main__":
    main()
