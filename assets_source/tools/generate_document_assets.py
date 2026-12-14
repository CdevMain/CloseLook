"""
Gera as texturas do Document Engine (Fase 5):
  * textures/document/paper/<tipo>.png   papel de cada tipo de documento (metade da resolução lógica)
  * textures/document/note_slip.png      nota pequena dos grupos de notas
  * textures/document/crumpled.png       sobreposição de papel amassado
  * textures/document/sprite/<nome>.png  sprites de modificação (camadas)
  * textures/item/document_<tipo>.png    ícones do item documento
  * models/item/document*.json           modelo do item com variação por tipo

Sprites de tinta (fingerprint, scribble, strike, ink, seal, stamp, signature) são gerados em tons de
branco/cinza para receberem a cor escolhida no editor.

Uso: python assets_source/tools/generate_document_assets.py
As texturas são PNG comuns e podem ser editadas à mão depois; rode o script de novo só se quiser
recriá-las do zero.
"""
import json
import math
import os
import random

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "closelook")
DOC = os.path.join(ASSETS, "textures", "document")

TYPES = ["printed_page", "handwritten_page", "small_note", "torn_page", "photo", "book", "custom", "transcription", "lab_report"]

LAB_TEAL = (38, 120, 128)
# Letras 3x5 para o timbre do laudo
GLYPH = {"L": [4, 4, 4, 4, 7], "A": [2, 5, 7, 5, 5], "B": [6, 5, 6, 5, 6]}


def flask(d, x, y, col, liquid):
    """Frasco de Erlenmeyer de 7x9 pixels com o canto superior esquerdo em (x, y)."""
    d.rectangle([x + 2, y, x + 4, y + 3], outline=col)
    d.polygon([(x + 2, y + 3), (x + 4, y + 3), (x + 6, y + 8), (x, y + 8)], outline=col)
    d.line([(x + 1, y + 7), (x + 5, y + 7)], fill=liquid)
    d.line([(x + 2, y + 6), (x + 4, y + 6)], fill=liquid)


def save(img, *parts):
    path = os.path.join(*parts)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def noise_fill(w, h, base, amount, seed, alpha=255):
    rnd = random.Random(seed)
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            f = 1 + rnd.uniform(-amount, amount)
            px[x, y] = tuple(max(0, min(255, int(c * f))) for c in base) + (alpha,)
    return img


def vignette(img, strength=0.12):
    w, h = img.size
    px = img.load()
    for y in range(h):
        for x in range(w):
            dx = (x - w / 2) / (w / 2)
            dy = (y - h / 2) / (h / 2)
            d = min(1.0, math.sqrt(dx * dx + dy * dy))
            f = 1 - strength * d * d
            r, g, b, a = px[x, y]
            px[x, y] = (int(r * f), int(g * f), int(b * f), a)
    return img


def paper(kind):
    if kind == "photo":
        img = noise_fill(88, 100, (244, 241, 233), 0.02, 11)
        d = ImageDraw.Draw(img)
        d.rectangle([5, 5, 82, 82], fill=(40, 40, 44, 255))
        d.rectangle([0, 0, 87, 99], outline=(205, 200, 188, 255))
        return img
    w, h = 96, 128
    if kind == "printed_page":
        img = vignette(noise_fill(w, h, (246, 242, 230), 0.025, 1), 0.08)
    elif kind == "handwritten_page":
        img = vignette(noise_fill(w, h, (243, 238, 222), 0.03, 2), 0.1)
        d = ImageDraw.Draw(img)
        for y in range(14, h - 4, 6):
            d.line([(2, y), (w - 3, y)], fill=(150, 175, 205, 255))
        d.line([(11, 0), (11, h)], fill=(205, 120, 120, 255))
    elif kind == "transcription":
        # Transcrição: papel branco com linhas azuis, sem margem vermelha.
        img = vignette(noise_fill(w, h, (252, 252, 250), 0.012, 8), 0.05)
        d = ImageDraw.Draw(img)
        d.line([(3, 9), (w - 4, 9)], fill=(70, 110, 190, 255))
        for y in range(15, h - 4, 6):
            d.line([(3, y), (w - 4, y)], fill=(120, 160, 225, 255))
    elif kind == "lab_report":
        # Laudo de laboratório: papel branco, faixa timbrada verde-azulada com frasco e "LAB", grade clara no corpo.
        img = vignette(noise_fill(w, h, (250, 251, 249), 0.012, 9), 0.05)
        d = ImageDraw.Draw(img)
        px = img.load()
        for y in range(28, h - 6, 4):
            for x in range(5, w - 5):
                if px[x, y][3]:
                    px[x, y] = (226, 236, 236, 255)
        for x in range(8, w - 5, 8):
            for y in range(28, h - 6):
                px[x, y] = (232, 240, 240, 255)
        d.rectangle([0, 0, w - 1, 14], fill=LAB_TEAL + (255,))
        d.line([(0, 15), (w - 1, 15)], fill=(24, 84, 90, 255))
        d.line([(4, 18), (w - 5, 18)], fill=LAB_TEAL + (255,))
        flask(d, 4, 3, (236, 246, 246, 255), (130, 230, 170, 255))
        x0 = 14
        for ch in "LAB":
            rows = GLYPH[ch]
            for gy, bits in enumerate(rows):
                for gx in range(3):
                    if bits >> (2 - gx) & 1:
                        d.point((x0 + gx, 5 + gy), fill=(244, 250, 250, 255))
            x0 += 4
        for x in range(w - 22, w - 5, 3):
            d.point((x, 7), fill=(170, 220, 220, 255))
        d.rectangle([0, 0, w - 1, h - 1], outline=(188, 204, 204, 255))
    elif kind == "small_note":
        img = vignette(noise_fill(w, h, (238, 226, 160), 0.03, 3), 0.1)
    elif kind == "torn_page":
        img = vignette(noise_fill(w, h, (236, 228, 205), 0.04, 4), 0.16)
        rnd = random.Random(44)
        px = img.load()
        edge = h - 12
        for x in range(w):
            edge += rnd.choice((-1, 0, 0, 1))
            edge = max(h - 16, min(h - 3, edge))
            for y in range(edge, h):
                px[x, y] = (0, 0, 0, 0)
            r, g, b, a = px[x, edge - 1]
            px[x, edge - 1] = (int(r * .85), int(g * .85), int(b * .8), a)
        # canto superior também irregular
        for y in range(10):
            cut = rnd.randint(0, 2) if y < 6 else 0
            for x in range(cut):
                px[x, y] = (0, 0, 0, 0)
    elif kind == "book":
        img = vignette(noise_fill(w, h, (232, 216, 178), 0.05, 5), 0.22)
        d = ImageDraw.Draw(img)
        d.line([(1, 0), (1, h)], fill=(190, 170, 130, 255))
    else:  # custom: pasta/manila
        img = vignette(noise_fill(w, h, (222, 200, 150), 0.04, 6), 0.12)
        d = ImageDraw.Draw(img)
        d.rectangle([0, 0, w - 1, h - 1], outline=(180, 155, 105, 255))
    return img


def note_slip():
    img = vignette(noise_fill(42, 48, (240, 222, 120), 0.04, 7), 0.15)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 41, 4], fill=(225, 200, 95, 255))
    return img


def crumpled():
    w, h = 96, 128
    rnd = random.Random(8)
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for _ in range(26):
        x0, y0 = rnd.randint(-10, w + 10), rnd.randint(-10, h + 10)
        ang = rnd.uniform(0, math.pi)
        ln = rnd.randint(25, 90)
        x1, y1 = x0 + math.cos(ang) * ln, y0 + math.sin(ang) * ln
        d.line([(x0, y0), (x1, y1)], fill=(60, 50, 40, rnd.randint(40, 80)), width=1)
        d.line([(x0 + 1, y0), (x1 + 1, y1)], fill=(255, 255, 255, rnd.randint(30, 60)), width=1)
    for _ in range(14):
        x, y = rnd.randint(0, w), rnd.randint(0, h)
        r = rnd.randint(6, 18)
        d.ellipse([x - r, y - r, x + r, y + r], fill=(50, 40, 30, rnd.randint(8, 20)))
    return img.filter(ImageFilter.SMOOTH)


def blob(w, h, color, seed, count=7, alpha=200, blur=1.5):
    rnd = random.Random(seed)
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for _ in range(count):
        rx, ry = rnd.uniform(w * .15, w * .35), rnd.uniform(h * .15, h * .35)
        cx, cy = w / 2 + rnd.uniform(-w * .18, w * .18), h / 2 + rnd.uniform(-h * .18, h * .18)
        d.ellipse([cx - rx, cy - ry, cx + rx, cy + ry], fill=color + (alpha,))
    return img.filter(ImageFilter.GaussianBlur(blur))


def sprite(name):
    rnd = random.Random(sum(map(ord, name)))
    if name == "burn":
        img = Image.new("RGBA", (96, 96), (0, 0, 0, 0))
        px = img.load()
        for y in range(96):
            for x in range(96):
                d = math.hypot(x - 48, y - 48) / 48 + rnd.uniform(-.08, .08)
                if d < .55:
                    px[x, y] = (25, 18, 12, 250)
                elif d < .75:
                    px[x, y] = (70, 40, 18, int(230 * (1 - (d - .55) / .2) + 20))
                elif d < 1:
                    px[x, y] = (140, 95, 45, int(120 * (1 - (d - .75) / .25)))
        return img.filter(ImageFilter.SMOOTH)
    if name == "coffee":
        img = Image.new("RGBA", (72, 72), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        d.ellipse([8, 8, 64, 64], outline=(110, 70, 35, 180), width=4)
        d.ellipse([12, 12, 60, 60], outline=(130, 85, 45, 60), width=6)
        d.ellipse([50, 52, 58, 60], fill=(110, 70, 35, 140))
        return img.filter(ImageFilter.GaussianBlur(0.8))
    if name == "dirt":
        img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        for _ in range(140):
            x, y = rnd.gauss(32, 12), rnd.gauss(32, 12)
            r = rnd.uniform(.5, 2.2)
            d.ellipse([x - r, y - r, x + r, y + r], fill=(80, 62, 40, rnd.randint(60, 170)))
        return img
    if name == "dust":
        img = Image.new("RGBA", (96, 96), (0, 0, 0, 0))
        px = img.load()
        for y in range(96):
            for x in range(96):
                if rnd.random() < .18:
                    px[x, y] = (150, 140, 120, rnd.randint(15, 60))
        return img.filter(ImageFilter.GaussianBlur(0.6))
    if name == "fingerprint":
        img = Image.new("RGBA", (32, 40), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        for i in range(8):
            d.ellipse([3 + i * 1.6, 3 + i * 2, 29 - i * 1.6, 37 - i * 2], outline=(255, 255, 255, 170 - i * 8), width=1)
        return img
    if name.startswith("blood_"):
        # uma poça com respingos e, nas frescas, um escorrido; as secas têm a borda escura e falhas
        rgb, alpha, dry = {"blood_very_fresh": ((140, 8, 12), 255, False), "blood_fresh": ((156, 18, 20), 132, False),
                           "blood_dry_dark": ((74, 22, 14), 250, True), "blood_dry_light": ((104, 48, 30), 92, True)}[name]
        mask = Image.new("L", (96 * 4, 72 * 4), 0)
        d = ImageDraw.Draw(mask)
        for _ in range(16):
            a, r = rnd.uniform(0, 6.283), rnd.uniform(0, 15)
            x, y, q = 44 + 1.5 * r * math.cos(a), 32 + r * math.sin(a), rnd.uniform(6, 13)
            d.ellipse([(x - q) * 4, (y - q * .8) * 4, (x + q) * 4, (y + q * .8) * 4], fill=255)
        for _ in range(22):
            a, r, q = rnd.uniform(0, 6.283), rnd.uniform(24, 40), rnd.uniform(.5, 2.6)
            x, y = 46 + 1.15 * r * math.cos(a), 33 + .8 * r * math.sin(a)
            d.ellipse([(x - q) * 4, (y - q) * 4, (x + q) * 4, (y + q) * 4], fill=255)
        if not dry:
            for x, y in ((38, 66), (52, 58)):
                d.rounded_rectangle([(x - 1.3) * 4, 40 * 4, (x + 1.3) * 4, y * 4], 5, fill=255)
                d.ellipse([(x - 2) * 4, (y - 3) * 4, (x + 2) * 4, (y + 1.5) * 4], fill=255)
        mask = mask.resize((96, 72), Image.LANCZOS)
        inner = mask.filter(ImageFilter.GaussianBlur(2.2))
        img = Image.new("RGBA", (96, 72), (0, 0, 0, 0))
        px, m, n = img.load(), mask.load(), inner.load()
        for y in range(72):
            for x in range(96):
                if m[x, y] < 40:
                    continue
                edge = 1 - n[x, y] / 255
                k = 1 - edge * (.55 if dry else .3) + rnd.uniform(-.05, .05) * (2 if dry else 1)
                if not dry and (x - 36) ** 2 / 60 + (y - 24) ** 2 / 10 < 1:
                    k += .28
                al = alpha * (1 if m[x, y] > 200 else m[x, y] / 255)
                if dry and alpha < 200:
                    al = min(255, al * rnd.uniform(.8, 1) * (1 + edge * .9))
                px[x, y] = tuple(max(0, min(255, int(c * k))) for c in rgb) + (int(al),)
        return img
    if name == "mud":
        return blob(80, 56, (72, 52, 30), 9, 9, 215, 2)
    if name == "tear":
        img = Image.new("RGBA", (64, 48), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        pts = [(0, 0), (64, 0)]
        x = 64
        while x > 0:
            pts.append((x, rnd.randint(14, 30)))
            x -= rnd.randint(4, 8)
        pts.append((0, rnd.randint(14, 30)))
        d.polygon(pts, fill=(28, 24, 20, 255))
        d.line(pts[2:], fill=(225, 215, 190, 255), width=2)
        return img
    if name == "cut":
        img = Image.new("RGBA", (96, 16), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        d.line([(2, 9), (94, 6)], fill=(25, 22, 18, 255), width=2)
        d.line([(2, 10), (94, 7)], fill=(235, 228, 210, 200), width=1)
        return img
    if name == "fold":
        img = Image.new("RGBA", (192, 24), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        for i in range(12):
            a = int(70 * (1 - abs(i - 6) / 6))
            d.line([(0, 6 + i), (191, 6 + i)], fill=(70, 60, 45, a) if i < 6 else (255, 255, 255, a))
        return img
    if name == "scribble":
        img = Image.new("RGBA", (80, 48), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        pts = [(rnd.randint(6, 74), rnd.randint(6, 42)) for _ in range(24)]
        d.line(pts, fill=(255, 255, 255, 230), width=2)
        return img
    if name == "strike":
        img = Image.new("RGBA", (96, 16), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        d.line([(2, 9), (30, 7), (64, 9), (94, 7)], fill=(255, 255, 255, 240), width=2)
        return img
    if name == "ink":
        img = blob(48, 48, (255, 255, 255), 12, 6, 235, 0.8)
        d = ImageDraw.Draw(img)
        for _ in range(6):
            x, y = rnd.randint(2, 46), rnd.randint(2, 46)
            d.ellipse([x - 1.5, y - 1.5, x + 1.5, y + 1.5], fill=(255, 255, 255, 220))
        return img
    if name == "seal":
        img = Image.new("RGBA", (48, 48), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        pts = []
        for i in range(24):
            r = 22 if i % 2 == 0 else 19
            a = i * math.pi / 12
            pts.append((24 + math.cos(a) * r, 24 + math.sin(a) * r))
        d.polygon(pts, fill=(235, 235, 235, 255))
        d.ellipse([11, 11, 37, 37], outline=(180, 180, 180, 255), width=2)
        d.line([(18, 24), (30, 24)], fill=(170, 170, 170, 255), width=2)
        d.line([(24, 18), (24, 30)], fill=(170, 170, 170, 255), width=2)
        return img
    if name == "stamp":
        img = Image.new("RGBA", (80, 48), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        d.rounded_rectangle([3, 3, 76, 44], radius=5, outline=(255, 255, 255, 230), width=3)
        d.rounded_rectangle([8, 8, 71, 39], radius=3, outline=(255, 255, 255, 170), width=1)
        for i in range(5):
            x = 14 + i * 11
            d.rectangle([x, 18, x + 7, 29], fill=(255, 255, 255, 210))
        px = img.load()
        for y in range(48):
            for x in range(80):
                r, g, b, a = px[x, y]
                if a and rnd.random() < .25:
                    px[x, y] = (r, g, b, a // 3)
        return img
    if name == "signature":
        img = Image.new("RGBA", (80, 32), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        pts = []
        for i in range(60):
            t = i / 59
            pts.append((4 + t * 72, 16 + math.sin(t * 14) * 7 * (1 - t * .5) + math.sin(t * 37) * 2))
        d.line(pts, fill=(255, 255, 255, 235), width=2)
        d.line([(10, 26), (70, 24)], fill=(255, 255, 255, 180), width=1)
        return img
    if name == "censor":
        img = Image.new("RGBA", (96, 14), (16, 16, 16, 255))
        d = ImageDraw.Draw(img)
        d.line([(0, 0), (95, 0)], fill=(40, 40, 40, 255))
        return img
    raise ValueError(name)


SPRITES = ["burn", "coffee", "dirt", "dust", "fingerprint", "mud", "tear", "cut", "fold", "scribble", "strike", "ink",
           "seal", "stamp", "signature", "censor", "blood_very_fresh", "blood_fresh", "blood_dry_dark", "blood_dry_light"]

ICON_COLORS = {
    "blank": (238, 234, 222), "printed_page": (246, 242, 230), "handwritten_page": (240, 236, 220),
    "small_note": (240, 222, 120), "torn_page": (232, 222, 196), "photo": (244, 241, 233), "book": (120, 70, 45),
    "custom": (222, 200, 150), "transcription": (252, 252, 250), "lab_report": (250, 251, 249),
}


def icon(kind):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    base = ICON_COLORS[kind]
    edge = tuple(int(c * .7) for c in base)
    if kind == "book":
        # fichário de argolas
        d.rectangle([3, 1, 12, 14], fill=base + (255,), outline=(70, 40, 25, 255))
        d.rectangle([3, 1, 5, 14], fill=(80, 46, 30, 255))
        for y in (3, 7, 11):
            d.point((4, y), fill=(210, 210, 216, 255))
        d.rectangle([7, 4, 11, 6], fill=(232, 226, 206, 255))
        d.rectangle([12, 2, 12, 13], fill=(235, 225, 200, 255))
        return img
    if kind == "photo":
        d.rectangle([2, 2, 13, 14], fill=base + (255,), outline=(190, 185, 175, 255))
        d.rectangle([3, 3, 12, 11], fill=(70, 95, 120, 255))
        d.polygon([(3, 11), (7, 6), (10, 9), (12, 7), (12, 11)], fill=(60, 110, 60, 255))
        return img
    if kind == "small_note":
        d.rectangle([3, 3, 12, 12], fill=base + (255,), outline=edge + (255,))
        d.rectangle([3, 3, 12, 4], fill=(222, 196, 90, 255))
        d.line([(5, 7), (10, 7)], fill=(90, 80, 60, 255))
        d.line([(5, 9), (9, 9)], fill=(90, 80, 60, 255))
        return img
    if kind == "lab_report":
        d.rectangle([3, 1, 12, 14], fill=base + (255,), outline=(150, 176, 178, 255))
        d.rectangle([3, 1, 12, 4], fill=LAB_TEAL + (255,))
        d.point((5, 2), fill=(236, 246, 246, 255))
        d.line([(4, 3), (6, 3)], fill=(236, 246, 246, 255))
        for i, y in enumerate((7, 9, 11)):
            d.line([(5, y), (10 - (i % 2) * 2, y)], fill=(70, 90, 96, 255))
        d.point((10, 12), fill=(216, 58, 52, 255))
        d.point((9, 12), fill=(76, 175, 80, 255))
        return img
    d.rectangle([3, 1, 12, 14], fill=base + (255,), outline=edge + (255,))
    if kind == "torn_page":
        for x in range(3, 13):
            d.point((x, 14 - (x % 2)), fill=(0, 0, 0, 0))
    if kind == "blank":
        return img
    ink = (40, 40, 60, 255) if kind not in ("handwritten_page", "transcription") else (40, 60, 140, 255)
    for i, y in enumerate((4, 6, 8, 10)):
        d.line([(5, y), (10 - (i % 2) * 2, y)], fill=ink)
    if kind == "custom":
        d.rectangle([3, 1, 7, 2], fill=(190, 160, 110, 255))
    return img


def item_models():
    models = os.path.join(ASSETS, "models", "item")
    overrides = []
    for i, t in enumerate(TYPES):
        name = "document_" + t
        with open(os.path.join(models, name + ".json"), "w") as f:
            json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "closelook:item/" + name}}, f, indent=2)
        overrides.append({"predicate": {"closelook:doc_type": round((i + 1) / 10, 1)}, "model": "closelook:item/" + name})
    with open(os.path.join(models, "document.json"), "w") as f:
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "closelook:item/document_blank"},
                   "overrides": overrides}, f, indent=2)


def main():
    for t in TYPES:
        save(paper(t), DOC, "paper", t + ".png")
    save(note_slip(), DOC, "note_slip.png")
    save(crumpled(), DOC, "crumpled.png")
    for s in SPRITES:
        save(sprite(s), DOC, "sprite", s + ".png")
    for k in ICON_COLORS:
        save(icon(k), ASSETS, "textures", "item", "document_" + k + ".png")
    item_models()
    print("texturas de documentos geradas")


if __name__ == "__main__":
    main()
