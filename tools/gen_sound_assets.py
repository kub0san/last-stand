#!/usr/bin/env python3
"""Generates Last Stand's original weapon sounds (no third-party samples).

Run from the repo root: python tools/gen_sound_assets.py
Needs `pip install numpy soundfile` (libsndfile inside soundfile writes Ogg Vorbis).
"""
import json, math, os, sys
import numpy as np
import soundfile as sf

SR = 44100
ROOT = os.path.join(sys.argv[1] if len(sys.argv) > 1 else ".", "resourcepack/assets/laststand")
OUT = os.path.join(ROOT, "sounds")
os.makedirs(OUT, exist_ok=True)


def noise(n, rng):
    return rng.standard_normal(n)


def lowpass(x, cutoff):
    a = math.exp(-2 * math.pi * cutoff / SR)
    y = np.empty_like(x)
    acc = 0.0
    for i, v in enumerate(x):
        acc = (1 - a) * v + a * acc
        y[i] = acc
    return y


def event(buf, at, click, freq=180.0, decay=0.05, gain=1.0):
    """Adds a short metallic hit: decaying sine + a noise tick."""
    n = min(len(buf) - at, int(SR * decay * 5))
    if n <= 0:
        return
    t = np.arange(n) / SR
    env = np.exp(-t / decay)
    tick = noise(n, np.random.default_rng(int(at) + 7)) * np.exp(-t / 0.008) * 0.6
    buf[at:at + n] += gain * env * (np.sin(2 * math.pi * freq * t) * click + tick)


def write(name, data, peak=0.92):
    data = np.asarray(data, dtype=np.float64)
    m = np.max(np.abs(data)) or 1.0
    data = data / m * peak
    fade = min(len(data), int(SR * 0.004))
    if fade > 1:
        data[-fade:] *= np.linspace(1.0, 0.0, fade)
    sf.write(os.path.join(OUT, name + ".ogg"), data.astype(np.float32), SR, format="OGG", subtype="VORBIS")


def gunshot(name, dur, body_freq, body_decay, noise_decay, crack_gain, seed, gain=1.0):
    n = int(SR * dur)
    t = np.arange(n) / SR
    rng = np.random.default_rng(seed)
    body = np.sin(2 * math.pi * body_freq * t * (1 - 0.18 * t / dur)) * np.exp(-t / body_decay)
    raw = noise(n, rng)
    crack = raw * np.exp(-t / 0.004)
    mid = lowpass(raw, 2600.0) * np.exp(-t / noise_decay)
    hiss = (raw - lowpass(raw, 900.0)) * np.exp(-t / (noise_decay * 0.6)) * 0.45
    env = 1 - np.exp(-t / 0.0008)  # hard attack without a click at t=0
    write(name, gain * env * (body * 1.1 + mid * 1.5 + crack * crack_gain + hiss))


gunshot("gun_m9", 0.26, 185.0, 0.038, 0.032, 0.85, 11, 0.85)
gunshot("gun_m1911", 0.42, 112.0, 0.065, 0.052, 0.8, 23, 1.0)
gunshot("gun_skorpion", 0.17, 245.0, 0.022, 0.020, 1.0, 37, 0.75)

# Reloads: magazine out, magazine in, slide/bolt.
buf = np.zeros(int(SR * 0.85))
event(buf, int(SR * 0.04), 0.8, 620, 0.018, 0.7)
event(buf, int(SR * 0.22), 0.9, 310, 0.025, 0.8)
event(buf, int(SR * 0.46), 1.0, 430, 0.03, 0.9)
event(buf, int(SR * 0.68), 1.0, 760, 0.045, 1.0)
write("reload_pistol", buf, 0.75)

buf = np.zeros(int(SR * 1.1))
event(buf, int(SR * 0.05), 0.7, 260, 0.02, 0.7)
event(buf, int(SR * 0.30), 1.0, 200, 0.03, 0.9)
event(buf, int(SR * 0.60), 0.8, 340, 0.025, 0.8)
event(buf, int(SR * 0.85), 1.0, 520, 0.04, 0.95)
write("reload_smg", buf, 0.75)

# Grenade launcher.
buf = np.zeros(int(SR * 0.7))
t = np.arange(len(buf)) / SR
rng = np.random.default_rng(51)
thump = np.sin(2 * math.pi * 72 * t * (1 - 0.25 * t / 0.7)) * np.exp(-t / 0.11)
whoosh = lowpass(noise(len(buf), rng), 700.0) * np.exp(-t / 0.16) * 1.4
crack = noise(len(buf), rng) * np.exp(-t / 0.006) * 0.7
write("launcher_fire", thump * 1.2 + whoosh + crack)

buf = np.zeros(int(SR * 0.8))
event(buf, int(SR * 0.08), 1.0, 130, 0.045, 1.0)
event(buf, int(SR * 0.45), 1.0, 190, 0.05, 0.9)
write("launcher_reload", buf, 0.75)

# M203: sharper, lighter 40mm pop than the grenade launcher.
gunshot("gun_m203", 0.32, 150.0, 0.045, 0.028, 1.1, 61, 0.9)

buf = np.zeros(int(SR * 0.75))
event(buf, int(SR * 0.05), 0.8, 520, 0.02, 0.8)     # breech latch
event(buf, int(SR * 0.30), 1.0, 240, 0.03, 0.9)     # shell seats
event(buf, int(SR * 0.55), 1.0, 680, 0.04, 1.0)     # breech locks
write("reload_m203", buf, 0.75)

# Shared launcher explosion: sharp crack, deep thump, low rumble and debris tail.
n = int(SR * 1.25)
t = np.arange(n) / SR
rng = np.random.default_rng(131)
raw = noise(n, rng)
crack = raw * np.exp(-t / 0.007) * 1.1
boom = np.sin(2 * math.pi * 58 * t * (1 - 0.2 * t / 1.25)) * np.exp(-t / 0.28) * 1.5
body = lowpass(raw, 1100.0) * np.exp(-t / 0.22) * 1.6
rumble = lowpass(raw, 140.0) * np.exp(-t / 0.5) * 1.4
env = 1 - np.exp(-t / 0.0015)
write("explosion", env * (crack + boom + body + rumble), 0.95)

# Flamethrower: ignition burst, seamless-ish 1 s loop and refuel.
n = int(SR * 0.6)
t = np.arange(n) / SR
rng = np.random.default_rng(71)
whoom = lowpass(noise(n, rng), 520.0) * (1 - np.exp(-t / 0.04)) * np.exp(-t / 0.18)
roar = lowpass(noise(n, rng), 180.0) * np.exp(-t / 0.3)
write("flame_ignite", whoom * 1.8 + roar * 0.8, 0.8)

n = int(SR * 1.0)
t = np.arange(n) / SR
rng = np.random.default_rng(83)
roar = lowpass(noise(n, rng), 380.0)
# Periodic 3 Hz flutter + circular edge blend so repeat is quiet at the seam.
env = 0.78 + 0.22 * np.sin(2 * math.pi * 3 * t)
roar = roar * env * 1.6
seam = int(SR * 0.02)
ramp = np.linspace(0, 1, seam)
roar[:seam] = roar[:seam] * ramp + roar[-seam:] * (1 - ramp)
write("flame_loop", roar, 0.55)

buf = np.zeros(int(SR * 0.9))
n = len(buf)
t = np.arange(n) / SR
rng = np.random.default_rng(97)
hiss = (noise(n, rng) - lowpass(noise(n, rng), 1500.0)) * np.exp(-t / 0.16) * 0.7
buf += hiss
event(buf, int(SR * 0.62), 1.0, 380, 0.03, 0.9)
write("refuel", buf, 0.7)

sounds = {}
for name, cat in [("gun_m9", "player"), ("gun_m1911", "player"), ("gun_skorpion", "player"),
                  ("reload_pistol", "player"), ("reload_smg", "player"),
                  ("launcher_fire", "player"), ("launcher_reload", "player"),
                  ("gun_m203", "player"), ("reload_m203", "player"), ("explosion", "player"),
                  ("flame_ignite", "player"), ("flame_loop", "player"), ("refuel", "player")]:
    sounds[name] = {"category": cat, "sounds": [{"name": "laststand:" + name, "stream": False}]}
with open(os.path.join(ROOT, "sounds.json"), "w", newline="\n") as f:
    json.dump(sounds, f, indent=1)
    f.write("\n")
print("sounds ok")
