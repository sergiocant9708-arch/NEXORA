"""Genera el sonido original de la introduccion (subida, impacto y acorde). Requiere numpy y ffmpeg."""
import subprocess

import numpy as np

RATE, LENGTH, IMPACT = 44100, 5.4, 2.4
t = np.arange(int(RATE * LENGTH)) / RATE
rng = np.random.default_rng(1)

rise = np.clip(t / IMPACT, 0, 1)
sweep = np.sin(2 * np.pi * np.cumsum(60 + 700 * rise ** 3) / RATE)
noise = np.convolve(rng.standard_normal(t.size), np.ones(12) / 12, mode="same")
before = (t < IMPACT) * rise ** 2 * (0.22 * sweep + 0.35 * noise)

after = np.clip(t - IMPACT, 0, None)
on = t >= IMPACT
boom = on * np.sin(2 * np.pi * np.cumsum(38 + 90 * np.exp(-after * 7)) / RATE) * np.exp(-after * 2.2)
crash = on * noise * np.exp(-after * 6)
chord = on * sum(np.sin(2 * np.pi * f * t) for f in (261.6, 392.0, 523.3, 659.3)) * np.exp(-after * .9)
mix = before + .8 * boom + .5 * crash + .08 * chord
mix *= np.clip((LENGTH - t) / .6, 0, 1)
mix = (mix / np.abs(mix).max() * .8 * 32767).astype(np.int16)

subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-",
                "-c:a", "libvorbis", "-q:a", "4", "app/src/main/res/raw/intro.ogg"],
               input=mix.tobytes(), check=True)
