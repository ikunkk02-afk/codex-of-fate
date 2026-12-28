"""Render a 24-second, effects-only stereo track for the Starfall storyboard.

Run with Python and NumPy. No recordings or other assets are needed.
All cue positions below are in seconds on the picture timeline.
"""
from pathlib import Path
import wave

import numpy as np


RATE = 48_000
LENGTH = 24
PATH = Path(__file__).resolve().parents[2] / "build/starfall/foley.wav"
RNG = np.random.default_rng(81027)


def clock(length):
    return np.arange(round(length * RATE)) / RATE


def step(x):
    s = np.clip(x, 0., 1.)
    return s * s * (3 - 2 * s)


def band(t, low, high):
    """Finite, pressure-normalized burst of band-limited turbulence."""
    n = 1 << (len(t) - 1).bit_length()
    f = np.fft.rfftfreq(n, 1 / RATE)
    spectrum = np.fft.rfft(RNG.standard_normal(n))
    spectrum /= np.sqrt((1 + (low / np.maximum(1, f))**10) * (1 + (f / high)**10))
    x = np.fft.irfft(spectrum, n)[:len(t)]
    return x / x.std()


def gust(t, rate):
    samples = np.arange(0, t[-1] + 1/rate, 1/rate)
    return np.interp(t, samples, RNG.uniform(.48, 1.23, len(samples)))


def place(mix, at, sound, pan=0., width=0.):
    # One-sided interaural delay is applied only to fixed-position sources.
    for ch, sign in enumerate((-1, 1)):
        delay = 0 if np.ndim(pan) else round(max(0, -pan*sign) * 27)
        a = round(at*RATE) + delay
        count = min(len(mix) - a, len(sound))
        if count > 0:
            signal = (sound + sign*width) * np.sqrt(1 + sign*pan)
            mix[a:a+count, ch] += signal[:count]


def wash(mix, at, t, env, low, high, spread=.45):
    # A coherent center for the subwoofer, separate turbulence at the ears.
    place(mix, at, env * band(t, low, high), width=spread*env*band(t, low, high))


def fracture(mix, at, level, size, pan):
    t = clock(size * 1.9)
    u = t / size
    splinter = band(t, 1000, 6500) * np.exp(-u*34)
    grind = band(t, 165, 890) * np.exp(-u*10.5) * gust(t, 36)
    collapse = band(t, 46, 140) * np.exp(-u*3.7) * gust(t, 12)
    place(mix, at, level*step(u/.0016)*(.68*splinter + grind + 1.4*collapse), pan)


def stone(mix, at, gain, pan, size):
    t = clock(.15 * size)
    # Small rock edge -> body -> a few successively shorter hops on rubble.
    edge = band(t, 2150, 8200) * np.exp(-t*245/size)
    body = band(t, 210/size, 1050/size) * np.exp(-t*32/size)
    signal = gain * step(t/.00042) * (edge + 1.2*body)
    for hop in range(3):
        place(mix, at, signal, pan)
        at += size * RNG.uniform(.045, .12) * .63**hop
        signal *= RNG.uniform(.23, .56)


def strike(mix, at, level, pan, size):
    # A sharp change in air pressure, a ground pulse, then a short gravel tail.
    t = clock(2.2*size)
    u = t / size
    thump = np.sin(2*np.pi*(33*u + 5.4*(1 - np.exp(-u*19)))) * np.exp(-u*9)
    low = band(t, 36/size, 113/size) * np.exp(-u*3.75)
    crunch = band(t, 200, 1700) * np.exp(-u*9)
    snap = band(t, 1700, 9700) * np.exp(-u*55)
    place(mix, at, level * step(u/.00085) * (1.9*thump + low + .85*crunch + .75*snap), pan)


def passing(mix, at, length, level, start, end, speed):
    """Motion through stereo space, wind compression in front and a duller wake."""
    t = clock(length)
    u = t / length
    peak = np.sin(np.pi*u)**3
    front = band(t, 740*speed, 2120*speed) * (1 - step((u-.39)/.19))
    wake = band(t, 130*speed, 590*speed) * step((u-.32)/.24)
    grain = band(t, 2050, 6800) * gust(t, 58)
    pan = start + (end - start)*step((u-.18)/.67)
    place(mix, at, level * peak*(.64*front + wake + .21*grain), pan)


def rush(mix, start, duration, strength):
    # Each octave of moving air arrives faster than the last.
    t = clock(duration)
    u = t / duration
    v = u**2
    gate = step(u/.12) * step((1-u)/.046)
    for i in range(9):
        mid = 118 * 1.54**i
        env = np.exp(-((v - i / 8) / .155)**2) * (.3 + .8*v)
        wash(mix, start, t, strength*env*gate*gust(t, 14), .67*mid, 1.31*mid, .53)
    wash(mix, start, t, strength*(.15+.94*v)*gate*gust(t, 7), 64, 340, .27)
    wash(mix, start, t, strength*(.22+.43*v)*gate*gust(t, 32), 420, 2100, .53)


def sky(mix):
    t = clock(11.8)
    dusk = 1 - step((t-.79)/.085)
    wash(mix, 0, t, .018*dusk*gust(t, 6), 120, 460, .56)
    wash(mix, 0, t, .009*dusk*gust(t, 17), 1350, 6200, .82)
    # The first shadow interrupts the wind. Six bright cracks run around the seal.
    strike(mix, .8, .123, 0, 1.24)
    passing(mix, .64, .57, .045, -.68, .65, .73)
    for at, pan, scale in ((1.60, -.21, 1.6), (1.93, -.73, .64), (2.19, -.47, .77),
                           (2.53, .39, .82), (3.06, .88, 1.13), (3.70, .23, 1.38)):
        fracture(mix, at, .11, scale, pan)
        for _ in range(13):
            stone(mix, at + RNG.uniform(.02, .43), RNG.uniform(.006, .021),
                  pan + RNG.uniform(-.08, .08), RNG.uniform(.32, .79))
    opening = step((t-.82)/3.1)
    emerge = step((t-3.6)/3.9)
    speed = np.clip((t-8)/3.8, 0, 1)**3
    wash(mix, 0, t, (.05*opening+.049*emerge+.072*speed)*gust(t, 5), 32, 92, .12)
    wash(mix, 0, t, (.026*opening+.032*emerge)*gust(t, 9), 101, 324, .38)
    wash(mix, 0, t, (.009*opening+.018*emerge)*gust(t, 13), 465, 1280, .66)
    wash(mix, 0, t, (.009*emerge+.029*speed)*gust(t, 34), 2400, 6750, .7)
    fracture(mix, 4.06, .148, 2.4, -.09)
    for at, pan in ((4.45, -.67), (5.11, .53), (5.35, -.32),
                    (6.02, .72), (6.56, -.8), (7.12, .28)):
        passing(mix, at-.24, .79, .044, pan*.43, pan, RNG.uniform(.67, 1.22))
        fracture(mix, at, .058, RNG.uniform(.7, 1.7), pan)
    rush(mix, 7.97, 3.89, .095)
    for at, pan, scale in ((10.50, -.78, .73), (11.05, .79, .88), (11.55, -.43, .65)):
        passing(mix, at-.68, .77, .107, -.28*pan, pan, 1.13/scale)
        strike(mix, at, .156, pan, scale)
        for _ in range(17):
            stone(mix, at+RNG.uniform(.01, .34), RNG.uniform(.012, .04), pan, RNG.uniform(.61, 1.43))


def ground(mix):
    strike(mix, 12., .227, 0, .53)
    strike(mix, 12.18, .43, .02, 1.27)
    t = clock(7.4)
    blast = step(t/.041) * np.exp(-t*.55)
    wash(mix, 12.18, t, .275*blast*gust(t, 8), 34, 114, .16)
    wash(mix, 12.18, t, .159*blast*gust(t, 17), 144, 880, .57)
    wash(mix, 12.18, t, .080*blast*gust(t, 41), 1020, 5600, .71)
    for at, volume in ((12.37, .16), (12.77, .138), (13.29, .10), (14.17, .107),
                       (14.83, .075), (15.44, .07), (16.23, .055)):
        fracture(mix, at, volume, RNG.uniform(1.2, 2.65), RNG.uniform(-.86, .85))
    passing(mix, 13.28, .65, .17, -.93, .94, 1.05)
    strike(mix, 13.60, .20, .05, 1.22)
    for _ in range(194):
        offset = RNG.exponential(1.42)
        if offset < 4:
            stone(mix, 13.54+offset, RNG.uniform(.014, .069)*np.exp(-offset*.28),
                  RNG.uniform(-.96, .96), RNG.uniform(.64, 2.52))


def chasm(mix):
    rush(mix, 15.95, 4.86, .057)
    for at, pan in ((16.19, -.77), (16.89, .72), (18.25, .88), (19.05, -.83), (19.98, .65)):
        passing(mix, at, RNG.uniform(.34, .72), .052, -.08*pan, pan, RNG.uniform(.44, .92))
    t = clock(8)
    heat = step((t-.67)/3.0) * (1 - .64*step((t-4.6)/1.32))
    wash(mix, 16, t, .048*heat*gust(t, 6), 78, 231, .34)
    wash(mix, 16, t, .019*heat*gust(t, 18), 280, 1040, .45)
    wash(mix, 16, t, .011*heat*gust(t, 41), 1880, 6980, .67)
    for _ in range(95):
        stone(mix, RNG.uniform(16.5, 22.62), RNG.uniform(.005, .028),
              RNG.uniform(-.93, .93), RNG.uniform(.56, 2.79))
    # Viscous pockets burst at random below the camera. Each vents a soft hiss.
    for _ in range(110):
        u = clock(RNG.uniform(.088, .34))
        v = u / u[-1]
        steam = .29*band(u, 980, 4500)*step(v/.08)*np.exp(-4.5*v)
        pop = band(u, 110, 410)*step(v/.035)*np.exp(-9*v)
        place(mix, RNG.uniform(18, 23.45), (pop+steam)*RNG.uniform(.019, .071), RNG.uniform(-.91, .9))
    wash(mix, 16, t, .087*step((t-4.8)/.58)*gust(t, 4), 29, 93, .17)
    fracture(mix, 21.03, .132, 2.61, -.13)
    fracture(mix, 22.56, .058, 1.32, .13)


def render():
    mix = np.zeros((RATE*LENGTH, 2))
    sky(mix[:round(11.8*RATE)])
    ground(mix)
    chasm(mix)
    # Reflections stay within the same shot. Never echo a pre-impact sound
    # into the two tenths of a second of absolute quiet before first contact.
    for src in (mix[:round(11.8*RATE)], mix[12*RATE:]):
        dry = src.copy()
        for lag, gain in ((.072, .167), (.153, .13), (.277, .096), (.42, .066),
                          (.69, .054), (1.12, .032), (1.47, .024)):
            k = round(lag*RATE)
            src[k:, 0] += dry[:-k, 1] * gain
            src[k+403:, 1] += dry[:-k-403, 0] * gain
    t = clock(LENGTH)
    gain = step(t/.10)*step((24-t)/.40)
    gain *= step((11.8-t)/.027) + (t >= 12)
    gain *= 1 - .53*step((t-13.77)/.067)*step((14.31-t)/.39)
    return .73*np.tanh(1.38*gain[:, None]*mix)


if __name__ == "__main__":
    track = render()
    assert np.isfinite(track).all() and not track[round(RATE*11.8):RATE*12].any()
    PATH.parent.mkdir(parents=True, exist_ok=True)
    with wave.open(str(PATH), "wb") as wav:
        wav.setparams((2, 2, RATE, len(track), "NONE", ""))
        wav.writeframes(np.rint(track*32767).astype("<i2").tobytes())
