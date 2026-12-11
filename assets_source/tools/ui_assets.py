"""Texturas das telas do Close Look (pixel art editável).

textures/gui/button.png (256x256):
  (0,0)   200x20  botão normal
  (0,20)  200x20  botão com o mouse em cima
  (0,40)  200x20  botão desativado
  Borda de 3 px (cantos e laterais ficam fixos; o meio se repete).
textures/gui/folder.png (256x256):
  (0,0)    64x64  pasta (fundo das telas): faixa de cima com 24 px (aba + linha vermelha), bordas de 4 px
  (0,64)   64x32  ficha de papel (listas), faixa vermelha de 3 px à esquerda, bordas de 3 px
  (64,64)  64x32  ficha de papel com o mouse em cima
Uso: python ui_assets.py  (sobrescreve as texturas acima)
"""
import os
import random

from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
GUI = os.path.join(ROOT, "src", "main", "resources", "assets", "closelook", "textures", "gui")


def rgb(h):
    return ((h >> 16) & 255, (h >> 8) & 255, h & 255, 255)


FOLDER, EDGE, TAB, ACCENT = rgb(0x2B2420), rgb(0x4A3B2E), rgb(0x3A2F27), rgb(0xB0322A)
PAPER, PAPER_HOVER = rgb(0xEDE4CF), rgb(0xF7F0DE)


def grain(img, box, amt, seed):
    rnd = random.Random(seed)
    px = img.load()
    x0, y0, x1, y1 = box
    for y in range(y0, y1):
        for x in range(x0, x1):
            r, g, b, a = px[x, y]
            f = 1 + rnd.uniform(-amt, amt)
            px[x, y] = (min(255, int(r * f)), min(255, int(g * f)), min(255, int(b * f)), a)


def button(img, y, face, top, bottom, border):
    d = ImageDraw.Draw(img)
    d.rectangle([0, y, 199, y + 19], fill=border)
    d.rectangle([1, y + 1, 198, y + 18], fill=face)
    d.line([(1, y + 1), (198, y + 1)], fill=top)
    d.line([(1, y + 2), (1, y + 17)], fill=top)
    d.line([(1, y + 18), (198, y + 18)], fill=bottom)
    d.line([(198, y + 2), (198, y + 17)], fill=bottom)
    grain(img, (2, y + 2, 198, y + 18), 0.04, y)


def main():
    os.makedirs(GUI, exist_ok=True)
    b = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    button(b, 0, rgb(0x5A4836), rgb(0x7A6450), rgb(0x3A2E23), rgb(0x1E1813))
    button(b, 20, rgb(0x6E5842), rgb(0x947A60), rgb(0x46382A), ACCENT)
    button(b, 40, rgb(0x3A322B), rgb(0x463C33), rgb(0x2E2722), rgb(0x1E1813))
    b.save(os.path.join(GUI, "button.png"))

    f = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    d = ImageDraw.Draw(f)
    d.rectangle([0, 0, 63, 63], fill=EDGE)
    d.rectangle([1, 1, 62, 62], fill=FOLDER)
    d.rectangle([1, 1, 62, 21], fill=TAB)
    d.line([(1, 22), (62, 22)], fill=ACCENT)
    grain(f, (1, 1, 63, 22), 0.05, 1)
    grain(f, (1, 23, 63, 63), 0.05, 2)
    for x0, face in ((0, PAPER), (64, PAPER_HOVER)):
        d.rectangle([x0, 64, x0 + 63, 95], fill=face)
        d.rectangle([x0, 64, x0 + 2, 95], fill=ACCENT)
        d.line([(x0 + 3, 95), (x0 + 63, 95)], fill=rgb(0xC9BC9F))
        grain(f, (x0 + 3, 64, x0 + 64, 95), 0.025, x0 + 3)
    f.save(os.path.join(GUI, "folder.png"))
    print("ok")


if __name__ == "__main__":
    main()
