"""Sintetiza os sons originais do app (notificações e toques) em OGG."""
import os, subprocess, sys, tempfile
import numpy as np
from scipy.io import wavfile

SR = 44100
OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)


def t(d):
    return np.arange(int(SR * d)) / SR


def env(n, a=0.005, r=None, d=None):
    """Envelope ataque rápido + decaimento exponencial."""
    x = np.arange(n) / SR
    e = np.minimum(1, x / max(a, 1e-4))
    if d:
        e = e * np.exp(-x / d)
    if r:
        rn = int(SR * r)
        if rn < n:
            e[-rn:] *= np.linspace(1, 0, rn)
    return e


def tone(f, d, kind="sine", decay=0.3, a=0.005, harm=None, vib=0):
    x = t(d)
    ph = 2 * np.pi * f * x + (vib * np.sin(2 * np.pi * 5 * x) if vib else 0)
    if kind == "sine":
        w = np.sin(ph)
    elif kind == "square":
        w = np.sign(np.sin(ph)) * 0.5
    elif kind == "tri":
        w = 2 / np.pi * np.arcsin(np.sin(ph))
    elif kind == "saw":
        w = 2 * ((f * x) % 1) - 1
        w *= 0.5
    if harm:
        for k, amp in harm:
            w = w + amp * np.sin(k * ph)
    return w * env(len(x), a=a, d=decay, r=0.01)


def bell(f, d=1.5, decay=0.5):
    # parciais inarmônicos de sino
    return tone(f, d, decay=decay, harm=[(2.0, 0.5), (2.76, 0.35), (5.4, 0.2), (8.93, 0.1)])


def marimba(f, d=0.5):
    return tone(f, d, decay=0.12, harm=[(4.0, 0.3), (10.0, 0.05)])


def pluck(f, d=0.8):
    # Karplus-Strong
    n = int(SR * d)
    p = int(SR / f)
    buf = np.random.uniform(-1, 1, p)
    out = np.zeros(n)
    for i in range(n):
        out[i] = buf[i % p]
        buf[i % p] = 0.5 * (buf[i % p] + buf[(i + 1) % p]) * 0.996
    return out * env(n, a=0.001, r=0.02)


def sweep(f0, f1, d, kind="sine", decay=None):
    x = t(d)
    f = np.linspace(f0, f1, len(x))
    ph = 2 * np.pi * np.cumsum(f) / SR
    w = np.sin(ph) if kind == "sine" else np.sign(np.sin(ph)) * 0.5
    return w * env(len(x), a=0.003, d=decay, r=0.02)


def silence(d):
    return np.zeros(int(SR * d))


def seq(*parts):
    return np.concatenate(parts)


def mix(base, add, at):
    i = int(SR * at)
    n = i + len(add)
    if n > len(base):
        base = np.concatenate([base, np.zeros(n - len(base))])
    base = base.copy()
    base[i:n] += add
    return base


def notes(fn, freqs, step, tail=0.6, **kw):
    out = np.zeros(1)
    for i, f in enumerate(freqs):
        out = mix(out, fn(f, **kw) if kw else fn(f), i * step)
    return out


def noise_burst(d, decay=0.02, lp=0.2):
    n = np.random.uniform(-1, 1, int(SR * d))
    # passa-baixa simples
    y = np.zeros_like(n)
    for i in range(1, len(n)):
        y[i] = y[i - 1] + lp * (n[i] - y[i - 1])
    return y * env(len(n), a=0.001, d=decay)


def reverb(x, amt=0.25):
    out = x.copy()
    for dl, g in [(0.031, 0.5), (0.047, 0.4), (0.071, 0.3), (0.113, 0.2), (0.167, 0.12)]:
        out = mix(out, x * g * amt * 2, dl)
    return out


N = lambda m: 440 * 2 ** ((m - 69) / 12)  # nota MIDI -> Hz

np.random.seed(7)
sounds = {}

# ---------------- Notificações ----------------
sounds["n_sininho"] = reverb(notes(lambda f: bell(f, 1.2, 0.35), [N(88), N(84)], 0.12))
sounds["n_gota"] = reverb(sweep(1400, 500, 0.12, decay=0.05))
sounds["n_pop"] = seq(sweep(300, 900, 0.06, decay=0.03), silence(0.05))
sounds["n_bolhas"] = reverb(seq(sweep(500, 1200, 0.05, decay=0.03), silence(0.03), sweep(650, 1500, 0.05, decay=0.03), silence(0.03), sweep(800, 1800, 0.05, decay=0.03)))
sounds["n_cristal"] = reverb(notes(lambda f: tone(f, 1.0, decay=0.3, harm=[(3, 0.2)]), [N(96), N(100), N(103)], 0.07), 0.4)
sounds["n_marimba"] = notes(marimba, [N(72), N(76), N(79)], 0.11)
sounds["n_harpa"] = reverb(notes(pluck, [N(67), N(71), N(74), N(79)], 0.07))
sounds["n_moeda"] = seq(tone(N(83), 0.08, "square", decay=1), tone(N(88), 0.35, "square", decay=0.12))
sounds["n_pulo_8bit"] = sweep(300, 1200, 0.18, kind="square", decay=0.15)
sounds["n_duplo_bip"] = seq(tone(1800, 0.07, decay=1), silence(0.06), tone(1800, 0.07, decay=1))
sounds["n_campainha"] = reverb(seq(bell(N(79), 0.5, 0.25)[: int(SR * 0.28)], bell(N(75), 1.0, 0.35)))
sounds["n_sino_de_vento"] = reverb(notes(lambda f: bell(f, 1.5, 0.5) * 0.6, [N(91), N(86), N(93), N(88), N(95)], 0.09), 0.5)
sounds["n_xilofone"] = notes(lambda f: tone(f, 0.4, decay=0.08, harm=[(3, 0.15)]), [N(84), N(88), N(91), N(96)], 0.08)
sounds["n_assobio"] = seq(sweep(1200, 2200, 0.18, decay=None), sweep(2200, 1500, 0.25, decay=0.2))
sounds["n_digital"] = seq(*[seq(tone(f, 0.05, "square", decay=1), silence(0.02)) for f in [1320, 1760, 2093]])
sounds["n_alerta_suave"] = reverb(notes(lambda f: tone(f, 0.9, decay=0.3, a=0.03), [N(69), N(76)], 0.18))
sounds["n_toc_toc"] = seq(noise_burst(0.08, 0.015, 0.15), silence(0.1), noise_burst(0.08, 0.015, 0.15))
sounds["n_piano_subindo"] = reverb(notes(lambda f: tone(f, 0.8, decay=0.25, harm=[(2, 0.4), (3, 0.2), (4, 0.1)]), [N(60), N(64), N(67), N(72)], 0.09))
sounds["n_brilho"] = reverb(notes(lambda f: tone(f, 0.5, decay=0.12), [N(100), N(103), N(107), N(103), N(108)], 0.045), 0.5)
sounds["n_zen"] = reverb(tone(N(57), 3.0, decay=1.2, a=0.01, harm=[(2.71, 0.4), (5.15, 0.2)], vib=0.3), 0.3)
sounds["n_laser"] = sweep(2500, 300, 0.25, kind="square", decay=0.2)
sounds["n_radar"] = reverb(seq(tone(1000, 0.25, decay=0.08), silence(0.15), tone(1000, 0.25, decay=0.08)), 0.5)
sounds["n_acorde_feliz"] = reverb(notes(lambda f: tone(f, 1.0, decay=0.35, harm=[(2, 0.3)]), [N(72), N(76), N(79)], 0.0 + 0.001))
sounds["n_ding_dong"] = reverb(seq(bell(N(76), 0.6, 0.3)[: int(SR * 0.45)], bell(N(72), 1.4, 0.45)))
sounds["n_recado"] = notes(marimba, [N(79), N(74)], 0.13)
sounds["n_uau"] = sweep(400, 900, 0.35, decay=None) * 0.9

# ---------------- Toques de chamada (loops) ----------------
def ring_loop(pattern, total=6.0):
    out = np.zeros(1)
    pos = 0.0
    while pos < total:
        out = mix(out, pattern, pos)
        pos += len(pattern) / SR
    return out


def classic_ring():
    x = t(1.6)
    w = (np.sin(2 * np.pi * 440 * x) + np.sin(2 * np.pi * 480 * x)) * 0.5
    w *= (np.sin(2 * np.pi * 20 * x) > 0) * 1.0
    w *= env(len(x), a=0.01, r=0.05)
    return seq(w, silence(1.4))


def old_bell():
    x = t(1.2)
    hammer = (np.sin(2 * np.pi * 25 * x) > 0.3).astype(float)
    b = bell(N(84), 1.2, 0.08) * 0 + np.sin(2 * np.pi * 2350 * x) * 0.5 + np.sin(2 * np.pi * 3100 * x) * 0.3
    w = b * hammer * env(len(x), a=0.002, r=0.05)
    return seq(w, silence(1.0))


sounds["r_classico"] = ring_loop(classic_ring())
sounds["r_telefone_antigo"] = ring_loop(old_bell())
sounds["r_marimba_alegre"] = ring_loop(seq(notes(marimba, [N(72), N(76), N(79), N(84), N(79), N(76)], 0.14), silence(0.3)))
sounds["r_digital_retro"] = ring_loop(seq(*[seq(tone(f, 0.08, "square", decay=1), silence(0.03)) for f in [1568, 1319, 1568, 1319, 1568, 1319]], silence(0.6)))
sounds["r_sinos"] = ring_loop(reverb(seq(notes(lambda f: bell(f, 1.2, 0.4) * 0.7, [N(84), N(79), N(81), N(76)], 0.35), silence(0.3))))
sounds["r_arpejo"] = ring_loop(reverb(seq(notes(pluck, [N(60), N(64), N(67), N(72), N(76), N(72), N(67), N(64)], 0.12), silence(0.2))))
sounds["r_despertador"] = ring_loop(seq(*[seq(tone(2000, 0.06, "square", decay=1), silence(0.04)) for _ in range(4)], silence(0.4)))
sounds["r_pulsar"] = ring_loop(seq(tone(N(69), 0.35, decay=0.2, a=0.03), tone(N(76), 0.35, decay=0.2, a=0.03), silence(0.5)))
sounds["r_elegante"] = ring_loop(reverb(seq(notes(lambda f: tone(f, 1.0, decay=0.4, harm=[(2, 0.4), (3, 0.15)]), [N(67), N(71), N(74), N(79), N(74), N(71)], 0.22), silence(0.4))))
sounds["r_galope"] = ring_loop(seq(notes(marimba, [N(67), N(67), N(74), N(67), N(67), N(74), N(72), N(71)], 0.12), silence(0.25)))
sounds["r_brilhante"] = ring_loop(reverb(seq(notes(lambda f: tone(f, 0.6, decay=0.15), [N(88), N(91), N(95), N(100), N(95), N(91)], 0.1), silence(0.4)), 0.4))
sounds["r_suave"] = ring_loop(reverb(seq(notes(lambda f: tone(f, 1.4, decay=0.6, a=0.08), [N(60), N(67), N(64), N(72)], 0.5), silence(0.3)), 0.4), total=7)

for name, w in sounds.items():
    w = np.asarray(w, dtype=float)
    peak = np.max(np.abs(w)) or 1
    w = w / peak * 0.85
    fade = int(SR * 0.01)
    w[-fade:] *= np.linspace(1, 0, fade)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
        wavfile.write(f.name, SR, (w * 32767).astype(np.int16))
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", f.name, "-c:a", "libvorbis", "-q:a", "4",
                        os.path.join(OUT, name + ".ogg")], check=True)
        os.unlink(f.name)
    print(name, round(len(w) / SR, 2), "s")
