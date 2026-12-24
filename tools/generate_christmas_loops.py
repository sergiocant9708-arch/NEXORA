"""Genera los 9 fondos de la categoria "Navidad" (dibujos originales en bucle, sin audio).

Uso, desde la raiz del repositorio: python3 tools/generate_christmas_loops.py  (requiere cairocffi y ffmpeg)
"""
import json
import math
import random
import subprocess
from pathlib import Path

import cairocffi as cairo

W, H, FPS, N = 720, 1280, 24, 144
ASSETS = Path("app/src/main/assets")
TAU = math.tau


def color(c, a=1.0):
    return (c[0] / 255, c[1] / 255, c[2] / 255, a)


def circle(cr, x, y, r, c, a=1.0):
    cr.new_path()
    cr.arc(x, y, r, 0, TAU)
    cr.set_source_rgba(*color(c, a))
    cr.fill()


def glow(cr, x, y, r, c, a=0.8):
    g = cairo.RadialGradient(x, y, 0, x, y, r)
    g.add_color_stop_rgba(0, *color(c, a))
    g.add_color_stop_rgba(1, *color(c, 0))
    cr.set_source(g)
    cr.arc(x, y, r, 0, TAU)
    cr.fill()


def poly(cr, points, c, a=1.0):
    cr.move_to(*points[0])
    for p in points[1:]:
        cr.line_to(*p)
    cr.close_path()
    cr.set_source_rgba(*color(c, a))
    cr.fill()


def sky(cr, top, bottom):
    g = cairo.LinearGradient(0, 0, 0, H)
    g.add_color_stop_rgb(0, *color(top)[:3])
    g.add_color_stop_rgb(1, *color(bottom)[:3])
    cr.set_source(g)
    cr.paint()


def snow(cr, t, count=240, seed=7):
    rng = random.Random(seed)
    for _ in range(count):
        x, y, depth, phase = rng.random() * W, rng.random() * H, rng.random(), rng.random() * TAU
        turns = 1 if depth < .8 else 2
        yy = (y + t * H * turns) % H
        xx = (x + math.sin(TAU * t * 2 + phase) * 22 * depth) % W
        circle(cr, xx, yy, 1.2 + depth * 4, (255, 255, 255), .35 + depth * .55)


def ground(cr, y=1010):
    for offset, c in ((0, (178, 200, 235)), (70, (226, 237, 255))):
        cr.move_to(0, y + offset)
        cr.curve_to(W * .3, y - 90 + offset, W * .6, y + 80 + offset, W, y - 30 + offset)
        cr.line_to(W, H)
        cr.line_to(0, H)
        cr.close_path()
        cr.set_source_rgba(*color(c))
        cr.fill()


def lights(cr, points, t):
    palette = ((255, 80, 80), (255, 214, 90), (90, 200, 255), (120, 255, 150))
    for i, (x, y) in enumerate(points):
        power = .5 + .5 * math.sin(TAU * t * 3 + i * 1.7)
        c = palette[i % 4]
        glow(cr, x, y, 16 + 14 * power, c, .35 + .5 * power)
        circle(cr, x, y, 6, c)


def pine(cr, x, base, height, t=0, decorated=False):
    width = height * .62
    cr.rectangle(x - height * .04, base - height * .1, height * .08, height * .14)
    cr.set_source_rgba(*color((92, 58, 38)))
    cr.fill()
    bulbs = []
    for level in range(4):
        low = base - height * .08 - level * height * .2
        half = width / 2 * (1 - level * .19)
        tip = low - height * .34
        poly(cr, [(x - half, low), (x, tip), (x + half, low)], (20, 100 + level * 12, 70))
        poly(cr, [(x, tip), (x + half, low), (x, low)], (8, 55, 45), .35)
        for k in range(5 - level):
            f = (k + .5) / (5 - level)
            bulbs.append((x - half * .8 + 1.6 * half * f, low - 16 - math.sin(f * math.pi) * 14))
    if decorated:
        lights(cr, bulbs, t)
        star(cr, x, base - height * 1.04, height * .07, t)


def star(cr, x, y, r, t):
    glow(cr, x, y, r * (3.2 + .6 * math.sin(TAU * t * 2)), (255, 220, 110))
    poly(cr, [(x + math.sin(i * math.pi / 5) * (r if i % 2 == 0 else r * .45),
               y - math.cos(i * math.pi / 5) * (r if i % 2 == 0 else r * .45)) for i in range(10)],
         (255, 232, 140))


def snowman(cr, x, base, s, t, scarf=(214, 40, 57)):
    sway = math.sin(TAU * t) * 6 * s
    for dy, r in ((90, 100), (225, 72), (330, 52)):
        cx = x + sway * (dy / 330)
        g = cairo.RadialGradient(cx - r * s * .4, base - dy * s - r * s * .4, 4, cx, base - dy * s, r * s)
        g.add_color_stop_rgb(0, 1, 1, 1)
        g.add_color_stop_rgb(1, *color((182, 204, 232))[:3])
        cr.set_source(g)
        cr.arc(cx, base - dy * s, r * s, 0, TAU)
        cr.fill()
    hx, hy = x + sway, base - 330 * s
    cr.set_line_width(8 * s)
    cr.set_line_cap(cairo.LINE_CAP_ROUND)
    cr.set_source_rgba(*color((105, 68, 45)))
    wave = math.sin(TAU * t * 2) * 30 * s
    for side, lift in ((-1, 0), (1, wave)):
        cr.move_to(x + side * 60 * s, base - 235 * s)
        cr.line_to(x + side * 150 * s, base - 285 * s - lift)
        cr.stroke()
    for side in (-1, 1):
        circle(cr, hx + side * 18 * s, hy - 10 * s, 7 * s, (30, 30, 40))
    poly(cr, [(hx, hy + 2 * s), (hx + 58 * s, hy + 12 * s), (hx, hy + 20 * s)], (255, 140, 40))
    for i in range(-2, 3):
        circle(cr, hx + i * 11 * s, hy + 30 * s - abs(i) * 4 * s, 4 * s, (30, 30, 40))
    cr.set_source_rgba(*color(scarf))
    cr.set_line_width(24 * s)
    cr.move_to(hx - 45 * s, hy + 44 * s)
    cr.curve_to(hx - 10 * s, hy + 62 * s, hx + 10 * s, hy + 62 * s, hx + 45 * s, hy + 44 * s)
    cr.stroke()
    cr.move_to(hx + 28 * s, hy + 56 * s)
    cr.line_to(hx + 46 * s + wave * .4, hy + 125 * s)
    cr.stroke()
    for i in range(3):
        circle(cr, x + sway * .6, base - (250 - i * 38) * s, 8 * s, (40, 40, 55))
    cr.rectangle(hx - 60 * s, hy - 52 * s, 120 * s, 14 * s)
    cr.rectangle(hx - 38 * s, hy - 118 * s, 76 * s, 70 * s)
    cr.set_source_rgba(*color((28, 30, 44)))
    cr.fill()
    cr.rectangle(hx - 38 * s, hy - 70 * s, 76 * s, 16 * s)
    cr.set_source_rgba(*color(scarf))
    cr.fill()


def house(cr, x, base, s, t):
    cr.rectangle(x - 150 * s, base - 200 * s, 300 * s, 200 * s)
    cr.set_source_rgba(*color((140, 62, 62)))
    cr.fill()
    poly(cr, [(x - 190 * s, base - 190 * s), (x, base - 340 * s), (x + 190 * s, base - 190 * s)], (238, 245, 255))
    warm = .8 + .2 * math.sin(TAU * t * 2)
    for wx in (-100, 40):
        glow(cr, x + (wx + 30) * s, base - 125 * s, 90 * s, (255, 190, 80), .4 * warm)
        cr.rectangle(x + wx * s, base - 155 * s, 60 * s, 60 * s)
        cr.set_source_rgba(*color((255, 214, 120)))
        cr.fill()
    cr.rectangle(x - 26 * s, base - 80 * s, 52 * s, 80 * s)
    cr.set_source_rgba(*color((70, 40, 35)))
    cr.fill()
    lights(cr, [(x + (i - 6) * 30 * s, base - (192 + 142 * (1 - abs(i - 6) / 6)) * s + 8) for i in range(13)], t)


def gift(cr, x, base, size, body, ribbon):
    cr.rectangle(x - size / 2, base - size, size, size)
    cr.set_source_rgba(*color(body))
    cr.fill()
    cr.rectangle(x - size * .09, base - size, size * .18, size)
    cr.rectangle(x - size / 2, base - size * .62, size, size * .16)
    cr.set_source_rgba(*color(ribbon))
    cr.fill()
    for side in (-1, 1):
        circle(cr, x + side * size * .15, base - size - size * .09, size * .13, ribbon)


def moon(cr, x, y):
    glow(cr, x, y, 190, (220, 232, 255), .45)
    circle(cr, x, y, 72, (248, 246, 230))


def night(cr):
    sky(cr, (8, 14, 44), (52, 84, 140))


def scene_snowman(cr, t):
    night(cr)
    moon(cr, 560, 210)
    ground(cr)
    pine(cr, 120, 1040, 380)
    pine(cr, 640, 1000, 300)
    snowman(cr, 370, 1150, 1.3, t)
    snow(cr, t)


def scene_family(cr, t):
    sky(cr, (30, 16, 62), (120, 80, 150))
    moon(cr, 150, 190)
    ground(cr)
    snowman(cr, 200, 1130, 1.0, t, (46, 160, 110))
    snowman(cr, 500, 1150, 1.15, (t + .5) % 1)
    snowman(cr, 380, 1220, .55, (t + .25) % 1, (60, 130, 230))
    snow(cr, t, seed=11)


def scene_tree(cr, t):
    sky(cr, (10, 26, 50), (30, 70, 100))
    ground(cr, 1040)
    pine(cr, 360, 1080, 800, t, True)
    gift(cr, 190, 1140, 130, (214, 40, 57), (255, 214, 90))
    gift(cr, 530, 1160, 150, (46, 120, 220), (240, 240, 255))
    gift(cr, 360, 1190, 100, (40, 150, 100), (214, 40, 57))
    snow(cr, t, 180, 3)


def scene_house(cr, t):
    night(cr)
    moon(cr, 170, 200)
    ground(cr)
    pine(cr, 90, 1000, 340)
    pine(cr, 640, 1010, 420, t, True)
    house(cr, 340, 1070, 1.25, t)
    snow(cr, t, seed=5)


def scene_forest(cr, t):
    sky(cr, (4, 20, 40), (40, 110, 120))
    for i in range(3):
        cr.set_line_width(70)
        cr.set_source_rgba(*color((80, 255, 180), .13))
        y = 230 + i * 90
        swing = math.sin(TAU * t + i * 2) * 110
        cr.move_to(-60, y)
        cr.curve_to(220, y - swing, 480, y + swing, W + 60, y - 40)
        cr.stroke()
    rng = random.Random(2)
    for base, height, count in ((940, 260, 9), (1060, 360, 6), (1240, 470, 4)):
        for i in range(count):
            pine(cr, (i + .5) * W / count + rng.uniform(-30, 30), base, height * rng.uniform(.8, 1.1))
        cr.rectangle(0, base - 4, W, H)
        cr.set_source_rgba(*color((196, 222, 240), .55))
        cr.fill()
    snow(cr, t, 200, 9)


def scene_ornaments(cr, t):
    sky(cr, (90, 8, 28), (28, 4, 18))
    rng = random.Random(4)
    for _ in range(60):
        x, y, r, p = rng.random() * W, rng.random() * H, rng.uniform(20, 70), rng.random() * TAU
        glow(cr, x, y, r, (255, 196, 110), .18 + .2 * (.5 + .5 * math.sin(TAU * t + p)))
    balls = ((200, 480, 120, (222, 40, 60), 0), (500, 700, 150, (228, 176, 54), 2), (250, 920, 100, (40, 150, 110), 4))
    for x, y, r, c, p in balls:
        bx = x + math.sin(TAU * t + p) * 26
        cr.set_line_width(4)
        cr.set_source_rgba(*color((235, 215, 160)))
        cr.move_to(x, 0)
        cr.line_to(bx, y - r)
        cr.stroke()
        g = cairo.RadialGradient(bx - r * .35, y - r * .4, 6, bx, y, r)
        g.add_color_stop_rgb(0, 1, .95, .9)
        g.add_color_stop_rgb(.25, *color(c)[:3])
        g.add_color_stop_rgb(1, *[v * .35 for v in color(c)[:3]])
        cr.set_source(g)
        cr.arc(bx, y, r, 0, TAU)
        cr.fill()
        cr.rectangle(bx - 24, y - r - 22, 48, 28)
        cr.set_source_rgba(*color((214, 184, 100)))
        cr.fill()
    snow(cr, t, 90, 13)


def scene_gifts(cr, t):
    sky(cr, (16, 48, 40), (6, 18, 20))
    lights(cr, [(i * 60, 130 + math.sin(i * .9) * 34) for i in range(13)], t)
    lights(cr, [(i * 60 + 30, 290 + math.cos(i * .8) * 34) for i in range(12)], (t + .3) % 1)
    cr.rectangle(0, 1080, W, 200)
    cr.set_source_rgba(*color((86, 46, 30)))
    cr.fill()
    hop = abs(math.sin(TAU * t * 2)) * 34
    gift(cr, 180, 1100, 230, (214, 40, 57), (255, 214, 90))
    gift(cr, 520, 1110, 270, (46, 100, 200), (240, 240, 255))
    gift(cr, 350, 1180 - hop, 180, (40, 150, 100), (214, 40, 57))
    snow(cr, t, 110, 17)


def scene_sleigh(cr, t):
    night(cr)
    moon(cr, 380, 390)
    ground(cr, 1040)
    house(cr, 210, 1100, .8, t)
    pine(cr, 560, 1090, 420, t, True)
    x = -420 + (W + 640) * t
    y = 420 + math.sin(TAU * t * 2) * 26
    ink = (16, 18, 38)
    for i in range(3):
        rx, ry = x + 130 + i * 92, y - 14 + math.sin(TAU * t * 8 + i) * 8
        cr.save()
        cr.translate(rx, ry)
        cr.scale(1.7, 1)
        circle(cr, 0, 0, 20, ink)
        cr.restore()
        circle(cr, rx + 38, ry - 26, 13, ink)
        cr.set_line_width(6)
        cr.set_source_rgba(*color(ink))
        for leg in (-20, -6, 10, 24):
            cr.move_to(rx + leg, ry + 12)
            cr.line_to(rx + leg + math.sin(TAU * t * 12 + leg) * 14, ry + 44)
        cr.move_to(rx + 38, ry - 36)
        cr.line_to(rx + 26, ry - 62)
        cr.move_to(rx + 42, ry - 36)
        cr.line_to(rx + 56, ry - 60)
        cr.stroke()
    circle(cr, x + 392, y - 40, 7, (255, 60, 60))
    poly(cr, [(x - 70, y - 24), (x + 50, y - 10), (x + 66, y + 26), (x - 52, y + 28)], (150, 24, 40))
    circle(cr, x - 14, y - 38, 26, (176, 30, 48))
    circle(cr, x - 6, y - 68, 16, (240, 214, 196))
    circle(cr, x - 56, y - 40, 30, (100, 70, 45))
    snow(cr, t, seed=23)


def scene_candles(cr, t):
    sky(cr, (44, 18, 36), (14, 6, 16))
    cr.rectangle(0, 1000, W, 280)
    cr.set_source_rgba(*color((92, 50, 32)))
    cr.fill()
    for x, tall, p in ((190, 340, 0), (360, 470, .33), (530, 280, .66)):
        flick = math.sin(TAU * (t * 6 + p)) * 5
        top = 1030 - tall
        glow(cr, x, top - 50, 230 + flick * 6, (255, 170, 60), .42)
        cr.rectangle(x - 52, top, 104, tall)
        cr.set_source_rgba(*color((236, 224, 208)))
        cr.fill()
        cr.move_to(x, top - 105 - flick)
        cr.curve_to(x + 36 + flick, top - 50, x + 26, top - 12, x, top - 12)
        cr.curve_to(x - 26, top - 12, x - 36 + flick, top - 50, x, top - 105 - flick)
        cr.set_source_rgba(*color((255, 190, 60)))
        cr.fill()
        circle(cr, x, top - 34, 13, (255, 245, 200))
    for i in range(11):
        x = i * 72
        pine(cr, x, 1150 + (i % 2) * 40, 170)
    lights(cr, [(i * 66 + 30, 1100 + (i % 2) * 40) for i in range(11)], t)


LOOPS = [
    ("Muñeco de nieve", scene_snowman), ("Familia de nieve", scene_family), ("Árbol con regalos", scene_tree),
    ("Casa iluminada", scene_house), ("Bosque nevado", scene_forest), ("Esferas navideñas", scene_ornaments),
    ("Regalos y luces", scene_gifts), ("Trineo en la noche", scene_sleigh), ("Velas de Navidad", scene_candles),
]


def ffmpeg(*args):
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", *args], check=True)


def main():
    items = []
    surface = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H)
    for i, (title, scene) in enumerate(LOOPS, 1):
        name = f"xmas-{i:02d}"
        asset = f"offline-wallpapers/videos/{name}.mp4"
        out = ASSETS / asset
        enc = subprocess.Popen(
            ["ffmpeg", "-loglevel", "error", "-y", "-f", "rawvideo", "-pix_fmt", "bgra",
             "-s", f"{W}x{H}", "-r", str(FPS), "-i", "-", "-an", "-c:v", "libx264",
             "-profile:v", "main", "-pix_fmt", "yuv420p", "-crf", "28", "-preset", "slow",
             "-movflags", "+faststart", str(out)],
            stdin=subprocess.PIPE)
        for n in range(N):
            cr = cairo.Context(surface)
            scene(cr, n / N)
            surface.flush()
            enc.stdin.write(bytes(surface.get_data()))
        enc.stdin.close()
        if enc.wait():
            raise SystemExit(f"ffmpeg fallo en {name}")
        ffmpeg("-ss", "1", "-i", str(out), "-frames:v", "1", "-vf", "scale=180:320", str(out.with_suffix(".jpg")))
        ffmpeg("-i", str(out), "-vf", "fps=12,scale=180:320", "-c:v", "libwebp_anim", "-loop", "0",
               "-quality", "65", str(out.with_suffix(".webp")))
        items.append({"id": name, "title": title, "asset": asset, "license": "Apache-2.0",
                      "source": "tools/generate_christmas_loops.py", "attribution": "NEXORA"})
        print(name, title, flush=True)

    manifest = ASSETS / "offline-wallpapers/catalog.json"
    catalog = json.loads(manifest.read_text(encoding="utf-8"))
    entry = {"id": "christmas", "title": "Navidad", "minimum": 9, "maximum": 18, "items": items}
    catalog["categories"] = [entry] + [c for c in catalog["categories"] if c["id"] != "christmas"]
    manifest.write_text(json.dumps(catalog, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
