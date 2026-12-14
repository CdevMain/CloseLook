"""Desenhos soltos da interface: a mãozinha do modo de interação (16 x 16).

Rode nesta pasta: python interface_assets.py
"""
import os

from PIL import Image

import generate_assets as G

HAND = ["................",
        "......oo........",
        ".....owwo.......",
        ".....owwo.......",
        ".....owwooo.....",
        ".....owwowwoo...",
        ".....owwowwowo..",
        "..oo.owwowwowwo.",
        ".owwoowwwwwwwwo.",
        ".owwwowwwwwwwwo.",
        "..owwwwwwwwwwwo.",
        "...owwwwwwwwwso.",
        "...owwwwwwwwso..",
        "....osssssssso..",
        "....otttttttto..",
        ".....oooooooo..."]
COLORS = {".": (0, 0, 0, 0), "o": (24, 30, 34, 255), "w": (245, 239, 226, 255), "s": (206, 196, 176, 255), "t": (38, 150, 156, 255)}

img = Image.new("RGBA", (16, 16))
for y, row in enumerate(HAND):
    for x, c in enumerate(row):
        img.putpixel((x, y), COLORS[c])
img.save(os.path.join(G.ROOT, "src", "main", "resources", "assets", "closelook", "textures", "gui", "interact.png"))
