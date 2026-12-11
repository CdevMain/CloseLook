"""
Gera os recursos da ficha de personagem (Fase 6):
  * textures/item/character_sheet.png        ícone (16x16): ficha com foto 3x4 e linhas
  * textures/item/character_sheet_blank.png  ficha em branco
  * models/item/character_sheet*.json        modelo com variação preenchida/em branco (predicado closelook:filled)

Uso: python assets_source/tools/generate_character_assets.py
Os PNG podem ser editados à mão depois; rode de novo só para recriá-los.
"""
import json
import os

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "closelook")

PAPER = (231, 220, 196, 255)
PAPER_DARK = (196, 182, 153, 255)
EDGE = (120, 98, 72, 255)
INK = (70, 62, 54, 255)
PHOTO = (150, 140, 124, 255)
SIL = (92, 84, 74, 255)
CLIP = (170, 170, 176, 255)
TAB = (176, 70, 56, 255)


def card(filled):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for x in range(2, 14):
        for y in range(1, 15):
            px[x, y] = PAPER
    for x in range(2, 14):
        px[x, 1] = EDGE
        px[x, 14] = EDGE
    for y in range(1, 15):
        px[2, y] = EDGE
        px[13, y] = EDGE
    for x in range(3, 13):
        px[x, 13] = PAPER_DARK
    for x in range(9, 13):
        px[x, 2] = TAB
    if filled:
        for x in range(4, 8):
            for y in range(3, 8):
                px[x, y] = PHOTO
        for x in range(5, 7):
            px[x, 4] = SIL
            px[x, 5] = SIL
        for x in range(4, 8):
            px[x, 7] = SIL
        px[6, 2] = CLIP
        px[6, 3] = CLIP
        for y in (4, 6):
            for x in range(9, 12):
                px[x, y] = INK
        for y in (9, 11):
            for x in range(4, 12):
                px[x, y] = INK
    else:
        for x in range(4, 8):
            for y in range(3, 8):
                px[x, y] = PAPER_DARK
        for y in (9, 11):
            for x in range(4, 12):
                px[x, y] = PAPER_DARK
    return img


def main():
    tex = os.path.join(ASSETS, "textures", "item")
    os.makedirs(tex, exist_ok=True)
    card(True).save(os.path.join(tex, "character_sheet.png"))
    card(False).save(os.path.join(tex, "character_sheet_blank.png"))
    models = os.path.join(ASSETS, "models", "item")
    with open(os.path.join(models, "character_sheet_filled.json"), "w") as f:
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "closelook:item/character_sheet"}}, f, indent=2)
    with open(os.path.join(models, "character_sheet.json"), "w") as f:
        json.dump({"parent": "minecraft:item/generated",
                   "textures": {"layer0": "closelook:item/character_sheet_blank"},
                   "overrides": [{"predicate": {"closelook:filled": 1}, "model": "closelook:item/character_sheet_filled"}]},
                  f, indent=2)
    print("ok")


if __name__ == "__main__":
    main()
