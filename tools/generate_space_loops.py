"""Genera los 9 fondos de la categoria "Espacio y galaxias" (bucles perfectos, sin audio).

Uso, desde la raiz del repositorio: python3 tools/generate_space_loops.py  (requiere numpy y ffmpeg)
"""
import json
import subprocess
from pathlib import Path

import numpy as np

W, H, FPS, N = 720, 1280, 24, 144
ASSETS = Path("app/src/main/assets")
Y, X = np.mgrid[0:H, 0:W].astype(np.float32)
CX, CY = X - W / 2, Y - H / 2
R = np.hypot(CX, CY)
A = np.arctan2(CY, CX)
TAU = 2 * np.pi


def rgb(*c):
    return np.array(c, np.float32)


def noise(rng, cells):
    """Ruido suave que se repite en los bordes."""
    g = rng.random((cells, cells)).astype(np.float32)
    ys, xs = np.arange(512) * cells / 512, np.arange(512) * cells / 512
    y0, x0 = ys.astype(int), xs.astype(int)
    fy, fx = ys - y0, xs - x0
    fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
    y1, x1 = (y0 + 1) % cells, (x0 + 1) % cells
    top = g[y0][:, x0] * (1 - fx) + g[y0][:, x1] * fx
    bot = g[y1][:, x0] * (1 - fx) + g[y1][:, x1] * fx
    return (top * (1 - fy[:, None]) + bot * fy[:, None]).astype(np.float32)


def fbm(rng):
    return sum(noise(rng, 4 << i) / (2 ** i) for i in range(5)) / 1.94


def sample(tex, x, y):
    return tex[y.astype(np.int32) % 512, x.astype(np.int32) % 512]


class Stars:
    def __init__(self, rng, count, speed=0):
        self.x = rng.integers(1, W - 1, count)
        self.y = rng.integers(0, H, count)
        self.phase = rng.random(count) * TAU
        self.k = rng.integers(1, 4, count)
        self.power = (rng.random(count) ** 3 * 230 + 25).astype(np.float32)
        self.speed = speed * rng.integers(1, 3, count)

    def draw(self, img, t):
        v = self.power * (0.7 + 0.3 * np.sin(TAU * self.k * t + self.phase))
        y = (self.y + (self.speed * H * t).astype(int)) % H
        for dx, dy, f in ((0, 0, 1.0), (1, 0, .35), (-1, 0, .35), (0, 1, .35), (0, -1, .35)):
            np.add.at(img, ((y + dy) % H, self.x + dx), (v * f)[:, None])


def nebula(color_a, color_b):
    def make(rng):
        n1, n2, stars = fbm(rng), fbm(rng), Stars(rng, 900)

        def frame(t):
            ox, oy = 40 * np.cos(TAU * t), 40 * np.sin(TAU * t)
            a = np.clip(sample(n1, X * .6 + ox, Y * .45 + oy) * 2.2 - .9, 0, 1)
            b = np.clip(sample(n2, X * .6 - oy, Y * .45 + ox) * 2.2 - .9, 0, 1)
            img = rgb(5, 6, 16) + a[..., None] * color_a + b[..., None] * color_b
            stars.draw(img, t)
            return img
        return frame
    return make


def galaxy(arms, twist, color):
    def make(rng):
        grain, stars = fbm(rng), Stars(rng, 500)
        rr = R / (W * .55)

        def frame(t):
            phase = A * arms + np.log(R + 8) * twist - TAU * t
            arm = (0.5 + 0.5 * np.cos(phase)) ** 3
            disc = np.exp(-rr ** 2 * 1.3) * (.2 + arm) * (.5 + sample(grain, X * 1.7, Y * 1.7))
            core = np.exp(-(rr * 5) ** 2)
            img = rgb(3, 4, 12) + disc[..., None] * color + core[..., None] * rgb(255, 225, 180)
            stars.draw(img, t)
            return img
        return frame
    return make


def warp(color):
    def make(rng):
        n = 420
        angle = rng.random(n) * TAU
        offset = rng.random(n)

        def frame(t):
            img = np.full((H, W, 3), (2, 3, 10), np.float32)
            d = (offset + t) % 1.0
            for step in range(26):
                p = np.clip(d - step * .004, 0, 1) ** 2.4 * H * .62
                x = (W / 2 + np.cos(angle) * p).astype(int)
                y = (H / 2 + np.sin(angle) * p).astype(int)
                ok = (x >= 0) & (x < W - 2) & (y >= 0) & (y < H - 1)
                v = (np.minimum(d * 1.8, 1) * (1 - step / 26))[ok]
                for dx in (0, 1, 2):
                    np.add.at(img, (y[ok], x[ok] + dx), v[:, None] * color * .8)
            return img
        return frame
    return make


def planet(color, ring):
    def make(rng):
        surface, stars = fbm(rng), Stars(rng, 450)
        px, py, pr = W * .5, H * .58, W * .3
        dx, dy = (X - px) / pr, (Y - py) / pr
        d = np.hypot(dx, dy)
        z = np.sqrt(np.clip(1 - d ** 2, 0, 1))
        lon = np.arctan2(dx, z) / TAU * 512
        light = np.clip(-.55 * dx - .45 * dy + .7 * z, 0, 1)
        body = np.clip((1 - d) * pr, 0, 1)[..., None]
        halo = np.exp(-np.clip(d - 1, 0, None) * 9)[..., None]
        ry = (Y - py) / pr * 3.4
        rd = np.hypot(dx, ry)
        band = ((rd > 1.35) & (rd < 2.0)).astype(np.float32) * (.55 + .45 * np.sin(rd * 40))
        band *= np.where((ry < 0) & (d < 1), 0, 1)

        def frame(t):
            tex = sample(surface, lon + 512 * t, dy * 260 + 256)
            img = np.full((H, W, 3), (3, 4, 11), np.float32)
            stars.draw(img, t)
            img += halo * color * .35
            lit = color * ((.35 + tex * 1.1) * (.06 + light))[..., None]
            img = img * (1 - body) + lit * body
            if ring:
                a = (band * .75)[..., None]
                shimmer = (.85 + .15 * np.sin(np.arctan2(ry, dx) * 9 + TAU * t))[..., None]
                img = img * (1 - a) + rgb(214, 196, 160) * shimmer * a
            return img
        return frame
    return make


def starfall(rng):
    layers = [Stars(rng, 500, 0), Stars(rng, 220, 1), Stars(rng, 60, 2)]
    glow = fbm(rng)

    def frame(t):
        g = np.clip(sample(glow, X * .5, Y * .4) - .35, 0, 1)
        img = rgb(4, 6, 18) + g[..., None] * rgb(40, 70, 140)
        for layer in layers:
            layer.draw(img, t)
        return img
    return frame


LOOPS = [
    ("Nebulosa violeta", nebula(rgb(150, 40, 190), rgb(30, 60, 160))),
    ("Nebulosa esmeralda", nebula(rgb(20, 160, 130), rgb(90, 40, 140))),
    ("Galaxia espiral", galaxy(2, 7.0, rgb(130, 160, 255))),
    ("Galaxia rosa", galaxy(4, 5.0, rgb(255, 110, 180))),
    ("Salto hiperespacial", warp(rgb(130, 190, 255))),
    ("Tunel dorado", warp(rgb(255, 190, 90))),
    ("Planeta azul", planet(rgb(70, 140, 255), False)),
    ("Planeta con anillos", planet(rgb(226, 150, 90), True)),
    ("Lluvia de estrellas", starfall),
]


def main():
    items = []
    for i, (title, make) in enumerate(LOOPS, 1):
        name = f"space-{i:02d}"
        asset = f"offline-wallpapers/videos/{name}.mp4"
        frame = make(np.random.default_rng(100 + i))
        enc = subprocess.Popen(
            ["ffmpeg", "-loglevel", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24",
             "-s", f"{W}x{H}", "-r", str(FPS), "-i", "-", "-an", "-c:v", "libx264",
             "-profile:v", "main", "-pix_fmt", "yuv420p", "-crf", "28", "-preset", "slow",
             "-movflags", "+faststart", str(ASSETS / asset)],
            stdin=subprocess.PIPE)
        for n in range(N):
            enc.stdin.write(np.clip(frame(n / N), 0, 255).astype(np.uint8).tobytes())
        enc.stdin.close()
        if enc.wait():
            raise SystemExit(f"ffmpeg fallo en {name}")
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-ss", "1", "-i", str(ASSETS / asset),
                        "-frames:v", "1", "-vf", "scale=180:320", str((ASSETS / asset).with_suffix(".jpg"))],
                       check=True)
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", str(ASSETS / asset),
                        "-vf", "fps=12,scale=180:320", "-c:v", "libwebp_anim", "-loop", "0",
                        "-quality", "65", str((ASSETS / asset).with_suffix(".webp"))],
                       check=True)
        items.append({"id": name, "title": title, "asset": asset, "license": "Apache-2.0",
                      "source": "tools/generate_space_loops.py", "attribution": "NEXORA"})
        print(name, title, flush=True)

    manifest = ASSETS / "offline-wallpapers/catalog.json"
    catalog = json.loads(manifest.read_text(encoding="utf-8"))
    next(c for c in catalog["categories"] if c["id"] == "space")["items"] = items
    manifest.write_text(json.dumps(catalog, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
