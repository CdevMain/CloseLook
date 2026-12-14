"""Botijão de gás do bico: o botijão (mão, mesa e encaixado) e a mangueira que o liga ao registro.

Rode nesta pasta: python gas_assets.py
"""
import os

from PIL import ImageDraw

import generate_assets as G
from desk_lab_assets import emit, recipe, tex
from furniture_assets import noise


def textures():
    body = noise((44, 104, 150), 1501, 0.05)
    d = ImageDraw.Draw(body)
    d.rectangle([0, 5, 15, 8], fill=(236, 232, 220, 255))
    d.polygon([(8, 4), (11, 8), (8, 10), (5, 8)], fill=(214, 92, 34, 255))
    d.line([(2, 0), (2, 15)], fill=(86, 148, 192, 255))
    tex("block/gs_body", body)
    tex("block/gs_paint", noise((38, 92, 134), 1502, 0.05))
    tex("block/gs_metal", noise((168, 162, 146), 1503, 0.06))
    tex("block/gs_hose", noise((46, 44, 44), 1504, 0.08))
    tex("block/gs_knob", noise((178, 46, 38), 1505, 0.06))


def main():
    textures()
    c, B, P, M, H, K = G.cube, "block/gs_body", "block/gs_paint", "block/gs_metal", "block/gs_hose", "block/gs_knob"
    side = {f: B for f in ("north", "south", "east", "west")}
    emit("gas_canister", [c("aro", (6.6, 0, 6.6), (9.4, 0.4, 9.4), M),
                          c("corpo", (6.3, 0.4, 6.3), (9.7, 4.1, 9.7), P, faces=side, full_uv=list(side)),
                          c("ombro", (6.7, 4.1, 6.7), (9.3, 4.5, 9.3), P), c("gargalo", (7.5, 4.5, 7.5), (8.5, 5, 8.5), M),
                          c("valvula", (7.3, 5, 7.6), (8.9, 5.5, 8.4), M), c("botao", (7.5, 5.5, 7.5), (8.5, 5.8, 8.5), K)], P)
    emit("gas_hose", [c("saida", (3.4, 5.05, 7.8), (4.5, 5.45, 8.2), H), c("desce", (4.5, 1.05, 7.8), (4.9, 5.45, 8.2), H),
                      c("bico", (4.3, 0.95, 7.7), (5.0, 1.55, 8.3), M)], H)
    G.write_json(os.path.join(G.ASSETS, "models", "item", "gas_canister.json"), {"parent": "closelook:block/gas_canister", "display": {
        "gui": {"rotation": [24, 40, 0], "translation": [0, 5.4, 0], "scale": [2.3] * 3}, "ground": {"translation": [0, 3, 0], "scale": [1] * 3},
        "fixed": {"rotation": [0, 180, 0], "translation": [0, 8, 0], "scale": [1.8] * 3},
        "firstperson_righthand": {"rotation": [0, 20, 0], "translation": [0, 6.5, 0], "scale": [1.1] * 3},
        "firstperson_lefthand": {"rotation": [0, 20, 0], "translation": [0, 6.5, 0], "scale": [1.1] * 3},
        "thirdperson_righthand": {"rotation": [75, 0, 0], "translation": [0, 2, 3.5], "scale": [0.9] * 3},
        "thirdperson_lefthand": {"rotation": [75, 0, 0], "translation": [0, 2, 3.5], "scale": [0.9] * 3}}})
    i = lambda x: {"item": "minecraft:" + x}
    recipe("gas_canister", {"type": "minecraft:crafting_shaped", "pattern": [" N ", "ICI", " I "], "key": {"N": i("iron_nugget"), "I": i("iron_ingot"), "C": {"tag": "minecraft:coals"}},
                            "result": {"item": "closelook:gas_canister"}})


if __name__ == "__main__":
    main()
