"""Guia médico: o livro em 3D (capa de couro verde com a cruz), para a mão, a mesa e o inventário.

Rode nesta pasta: python guide_assets.py
"""
import os

from PIL import Image, ImageDraw

import generate_assets as G
from desk_lab_assets import emit, recipe, tex
from furniture_assets import noise


def textures():
    cover = noise((30, 92, 86), 1401, 0.06)
    d = ImageDraw.Draw(cover)
    d.rectangle([0, 0, 15, 15], outline=(20, 64, 60, 255))
    d.rectangle([1, 1, 14, 14], outline=(196, 160, 84, 255))
    tex("block/gd_cover", cover)
    tex("block/gd_leather", noise((26, 82, 77), 1402, 0.05))
    pages = noise((236, 226, 200), 1403, 0.02)
    d = ImageDraw.Draw(pages)
    for y in range(1, 16, 2):
        d.line([(0, y), (15, y)], fill=(206, 194, 164, 255))
    tex("block/gd_pages", pages)
    cross = Image.new("RGBA", (16, 16), (244, 240, 228, 255))
    d = ImageDraw.Draw(cross)
    d.rectangle([0, 0, 15, 15], outline=(196, 160, 84, 255))
    d.rectangle([6, 2, 9, 13], fill=(186, 44, 38, 255))
    d.rectangle([2, 6, 13, 9], fill=(186, 44, 38, 255))
    d.line([(6, 2), (6, 5)], fill=(222, 92, 80, 255))
    d.line([(2, 6), (5, 6)], fill=(222, 92, 80, 255))
    tex("block/gd_cross", cross)
    tex("block/gd_ribbon", noise((176, 40, 36), 1404, 0.05))


def main():
    textures()
    L, P = "block/gd_leather", "block/gd_pages"
    c = G.cube
    book = [c("capa_baixo", (4, 0, 3), (12, 0.35, 13), L), c("folhas", (4.5, 0.35, 3.3), (11.7, 2.05, 12.7), P),
            c("capa_cima", (4, 2.05, 3), (12, 2.4, 13), L, faces={"up": "block/gd_cover"}, full_uv=["up"]),
            c("lombada", (3.8, 0, 3), (4.4, 2.4, 13), L), c("nervura1", (3.7, 0.2, 4.6), (4.3, 2.5, 5.1), "block/gd_ribbon"),
            c("nervura2", (3.7, 0.2, 10.9), (4.3, 2.5, 11.4), "block/gd_ribbon"),
            c("cruz", (6.1, 2.4, 6), (10.1, 2.5, 10), "block/gd_cross", full_uv=["up"]), c("fita", (9.6, 1.2, 12.6), (10.4, 1.3, 14.2), "block/gd_ribbon")]
    emit("medical_guide", book, L)
    G.write_json(os.path.join(G.ASSETS, "models", "item", "medical_guide.json"), {"parent": "closelook:block/medical_guide", "display": {
        "gui": {"rotation": [66, 0, -14], "translation": [0, 0.2, 0], "scale": [1.45] * 3}, "ground": {"translation": [0, 3, 0], "scale": [0.6] * 3},
        "fixed": {"rotation": [-90, 0, 0], "translation": [0, 0, -5], "scale": [1.2] * 3},
        "firstperson_righthand": {"rotation": [58, 0, 8], "translation": [-1.5, 3.5, 0], "scale": [0.72] * 3},
        "firstperson_lefthand": {"rotation": [58, 0, -8], "translation": [-1.5, 3.5, 0], "scale": [0.72] * 3},
        "thirdperson_righthand": {"rotation": [20, 0, 0], "translation": [0, 3, 2], "scale": [0.55] * 3},
        "thirdperson_lefthand": {"rotation": [20, 0, 0], "translation": [0, 3, 2], "scale": [0.55] * 3}}})
    recipe("medical_guide", {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": "minecraft:book"}, {"item": "closelook:test_tube"}],
                             "result": {"item": "closelook:medical_guide"}})


if __name__ == "__main__":
    main()
