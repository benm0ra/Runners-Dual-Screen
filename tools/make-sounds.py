#!/usr/bin/env python3
"""Makes the menu sounds from scratch, so nothing in them belongs to anyone else. Needs numpy and ffmpeg.
Usage: python3 tools/make-sounds.py app/src/main/res/raw"""
import subprocess, sys, tempfile, wave, os
import numpy as np
R = 44100
rng = np.random.default_rng(7)
t = lambda s: np.arange(int(R * s)) / R
fall = lambda x, k: np.exp(-x * k)
def low(x, hz):  # one-pole low pass
    a, y, out = 1 - np.exp(-2 * np.pi * hz / R), 0.0, np.empty_like(x)
    for i, v in enumerate(x): y += a * (v - y); out[i] = y
    return out
def put(into, at, x):
    i = int(at * R); into[i:i + len(x)] += x[:len(into) - i]; return into
def sweep(x, f0, f1, k): return np.sin(2 * np.pi * np.cumsum(f1 + (f0 - f1) * fall(x, k)) / R)
def click(s=.012, hz=5000): x = t(s); return low(rng.standard_normal(len(x)), hz) * fall(x, 400)

def move():  x = t(.035); return .5 * np.sin(2 * np.pi * 1900 * x) * fall(x, 190) + put(np.zeros(len(x)), 0, .5 * click(.01, 7000))
def pick():  # a gear lever going home
    out = np.zeros(int(R * .17)); x = t(.12)
    put(out, 0, .5 * click()); put(out, .022, sweep(x, 210, 72, 45) * fall(x, 32)); put(out, .022, .8 * click(.02, 3500)); return out
def back():
    out = np.zeros(int(R * .13)); x = t(.09)
    put(out, 0, .7 * sweep(x, 120, 60, 40) * fall(x, 40)); put(out, .028, .5 * click(.012, 2500)); return out
def shift():  # tape skipping to the next track
    x = t(.15); n = rng.standard_normal(len(x)); air = n - low(n, 1800)
    return .55 * low(air, 7000) * np.sin(np.pi * x / .15) ** 2 + put(np.zeros(len(x)), .1, .7 * click(.02, 4000))
def beep():  # a key on a flip phone
    x = t(.085); e = np.minimum(1, np.minimum(x, .085 - x) / .004)
    return .42 * e * (np.tanh(2.2 * np.sin(2 * np.pi * 1318.5 * x)) + .5 * np.sin(2 * np.pi * 1975.5 * x))
def launch():  # starter motor, then it catches and revs
    s = 1.9; x = t(s); out = np.zeros(len(x))
    c = t(.5); crank = low(rng.standard_normal(len(c)), 900) * 2.2 + .5 * np.sin(2 * np.pi * 172 * c)
    put(out, 0, .5 * crank * (.35 + .65 * np.abs(np.sin(np.pi * 9 * c)) ** 1.5) * np.minimum(1, (.5 - c) / .05))
    v = t(s - .45); rpm = 48 + 105 * np.exp(-((v - .42) / .24) ** 2) + 10 * fall(v, 9)
    ph = 2 * np.pi * np.cumsum(rpm) / R
    e = sum(a * np.sin(k * ph + k) for k, a in ((.5, .5), (1, 1), (1.5, .55), (2, .8), (3, .6), (4, .35), (6, .25), (8, .12)))
    e = np.tanh(1.5 * e + .5 * low(rng.standard_normal(len(v)), 1400) * (1 + np.sin(ph)))
    put(out, .45, low(e, 2600) * np.minimum(1, v / .03) * np.clip((s - .45 - v) / .7, 0, 1) ** 1.3); return out

PEAK = dict(move=.28, pick=.8, back=.6, shift=.5, beep=.4, launch=.6)
for name, peak in PEAK.items():
    x = globals()[name](); x = x / np.abs(x).max() * peak
    n = min(200, len(x)); x[-n:] *= np.linspace(1, 0, n)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f: tmp = f.name
    with wave.open(tmp, "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(R); w.writeframes((x * 32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp, "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "5", os.path.join(sys.argv[1], "sfx_" + name + ".ogg")], check=True)
    os.unlink(tmp)
