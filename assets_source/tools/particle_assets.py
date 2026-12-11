"""
Partícula da fumaça do charuto: 4 quadros 8x8 de um tufinho cinza que se abre (a cor final vem da partícula).
Uso: python particle_assets.py
"""
import json
import math
import os

from PIL import Image

import generate_assets as G


def main():
    out = os.path.join(G.ASSETS, "textures", "particle")
    os.makedirs(out, exist_ok=True)
    names = []
    for f in range(4):
        img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
        r = 1.6 + f * 0.7
        for y in range(8):
            for x in range(8):
                d = math.hypot(x - 3.5, y - 3.5)
                if d <= r:
                    a = int(255 * (1 - d / (r + 0.6)) ** 1.3 * (1 - f * 0.12))
                    img.putpixel((x, y), (255, 255, 255, max(0, a)))
        name = f"cigar_smoke_{f}"
        img.save(os.path.join(out, name + ".png"))
        names.append("closelook:" + name)
    p = os.path.join(G.ASSETS, "particles")
    os.makedirs(p, exist_ok=True)
    json.dump({"textures": names}, open(os.path.join(p, "cigar_smoke.json"), "w"), indent=2)
    print("ok")


if __name__ == "__main__":
    main()
