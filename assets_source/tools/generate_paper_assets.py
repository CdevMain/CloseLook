"""
Texturas dos documentos físicos no mundo (Fase 8): papéis na parede e nas pilhas.
Duas variações por tipo (tom do papel, manchas, linhas) para as pilhas não parecerem repetidas.

Saída: src/main/resources/assets/closelook/textures/entity/paper/<tipo>_<0|1>.png
Uso: python assets_source/tools/generate_paper_assets.py
"""
import os
import random

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "..", "src", "main", "resources", "assets", "closelook", "textures", "entity", "paper")

# tipo -> (largura, altura) em pixels; a proporção casa com o tamanho desenhado no mundo
SIZES = {
    "printed_page": (24, 32),
    "handwritten_page": (24, 32),
    "custom": (24, 32),
    "small_note": (16, 16),
    "torn_page": (22, 28),
    "photo": (18, 21),
    "book": (21, 28),
    "transcription": (24, 32),
    "lab_report": (24, 32),
}
PAPER = [(236, 229, 210), (226, 214, 186)]
INK = (58, 52, 46)
BLUE_INK = (52, 64, 104)


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


def paper(w, h, base, rnd):
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    for x in range(w):
        for y in range(h):
            px[x, y] = shade(base, 1 + rnd.uniform(-0.035, 0.035)) + (255,)
    # bordas levemente mais escuras e uma mancha de uso
    for x in range(w):
        px[x, 0] = shade(base, 0.9) + (255,)
        px[x, h - 1] = shade(base, 0.85) + (255,)
    for y in range(h):
        px[0, y] = shade(base, 0.9) + (255,)
        px[w - 1, y] = shade(base, 0.85) + (255,)
    sx, sy = rnd.randrange(2, w - 3), rnd.randrange(2, h - 3)
    for dx in range(-1, 2):
        for dy in range(-1, 2):
            if rnd.random() < 0.7:
                px[sx + dx, sy + dy] = shade(base, 0.9) + (255,)
    return img


def lines(img, rnd, color, start, step, margin, ragged):
    px = img.load()
    w, h = img.size
    y = start
    while y < h - 2:
        end = w - margin - (rnd.randrange(0, 6) if ragged else rnd.randrange(0, 2))
        x = margin
        while x < end:
            if not ragged or rnd.random() > 0.12:
                px[x, y] = color + (255,)
            x += 1
        y += step


def make(kind, v):
    rnd = random.Random(sum(map(ord, kind)) * 7 + v)  # semente estável entre execuções
    w, h = SIZES[kind]
    base = PAPER[v]
    if kind == "photo":
        img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        px = img.load()
        border = (244, 240, 230) if v == 0 else (232, 224, 204)
        for x in range(w):
            for y in range(h):
                px[x, y] = shade(border, 1 + rnd.uniform(-0.02, 0.02)) + (255,)
        # área da imagem (o renderizador desenha a foto real por cima quando ela chega)
        for x in range(2, w - 2):
            for y in range(2, h - 5):
                g = int(70 + 60 * (y / h) + rnd.uniform(-8, 8))
                px[x, y] = (g + 18, g + 8, g - 6, 255)
        return img
    if kind == "book":
        img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        px = img.load()
        cover = (110, 44, 38) if v == 0 else (52, 70, 58)
        for x in range(w):
            for y in range(h):
                px[x, y] = shade(cover, 1 + rnd.uniform(-0.06, 0.06)) + (255,)
        for y in range(h):
            px[0, y] = shade(cover, 0.6) + (255,)
            px[1, y] = shade(cover, 0.75) + (255,)
        # fichário: lombada com as argolas de metal e a janelinha da etiqueta na capa
        for y in range(h):
            for x in range(4):
                px[x, y] = shade(cover, 0.55 + 0.05 * x) + (255,)
        for ry in (h // 5, h // 2, h - h // 5 - 1):
            for dy in (-1, 0, 1):
                px[1, ry + dy] = (205, 205, 210, 255) if dy == 0 else (150, 150, 156, 255)
                px[2, ry + dy] = (176, 176, 182, 255)
        label = (232, 226, 206)
        for x in range(7, w - 4):
            for y in range(5, 10):
                px[x, y] = shade(label, 1 + rnd.uniform(-0.03, 0.03)) + (255,)
        for x in range(7, w - 4):
            px[x, 4] = shade(cover, 0.5) + (255,)
            px[x, 10] = shade(cover, 0.5) + (255,)
        for x in range(9, w - 6):
            px[x, 7] = (70, 60, 52, 255)
        return img
    img = paper(w, h, base, rnd)
    if kind == "printed_page":
        px = img.load()
        for x in range(3, w - 3):
            px[x, 3] = INK + (255,)
        lines(img, rnd, shade(INK, 1.4), 6, 2, 3, False)
    elif kind == "handwritten_page" or kind == "custom":
        lines(img, rnd, BLUE_INK if kind == "handwritten_page" else INK, 4, 3, 2, True)
    elif kind == "transcription":
        # papel branco com pautas azuis e algumas linhas escritas à mão
        img = paper(w, h, (250, 250, 247) if v == 0 else (244, 245, 242), rnd)
        px = img.load()
        for y in range(5, h - 1, 3):
            for x in range(1, w - 1):
                px[x, y] = (150, 180, 230, 255)
        lines(img, rnd, BLUE_INK, 4, 3, 2, True)
    elif kind == "lab_report":
        # laudo: papel branco, faixa timbrada verde-azulada, linhas impressas
        img = paper(w, h, (250, 251, 249) if v == 0 else (244, 247, 246), rnd)
        px = img.load()
        for y in range(1, 5):
            for x in range(1, w - 1):
                px[x, y] = (38, 120, 128, 255)
        for (x, y) in ((3, 2), (3, 3), (2, 3), (4, 3)):
            px[x, y] = (210, 240, 236, 255)
        for x in range(1, w - 1):
            px[x, 6] = (38, 120, 128, 255)
        lines(img, rnd, shade(INK, 1.4), 9, 2, 3, False)
    elif kind == "small_note":
        note = (238, 214, 120) if v == 0 else (226, 228, 176)
        img = paper(w, h, note, rnd)
        lines(img, rnd, INK, 4, 3, 3, True)
    elif kind == "torn_page":
        lines(img, rnd, BLUE_INK, 6, 3, 2, True)
        px = img.load()
        # borda de cima rasgada (transparente e irregular)
        for x in range(w):
            depth = rnd.randrange(0, 4)
            for y in range(depth):
                px[x, y] = (0, 0, 0, 0)
    return img


def main():
    os.makedirs(OUT, exist_ok=True)
    for kind in SIZES:
        for v in (0, 1):
            make(kind, v).save(os.path.join(OUT, f"{kind}_{v}.png"))
    print("ok", len(SIZES) * 2, "texturas")


if __name__ == "__main__":
    main()
