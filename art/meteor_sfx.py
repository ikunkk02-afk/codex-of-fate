"""Synthesize the three Meteor Fall sound effects with numpy and ffmpeg."""

from pathlib import Path
import subprocess
import sys

import numpy as np


RATE = 48000
DEST = Path(__file__).resolve().parents[1] / 'src/client/resources/assets/codex-of-fate/sounds/meteor'
RNG = np.random.default_rng(795381)


def times(seconds):
    return np.arange(round(RATE * seconds)) / RATE


def ramp(x):
    v = np.clip(x, 0, 1)
    return v * v * (3 - 2 * v)


def noise(n, lo, hi):
    # Shaped random pressure in a band. Round up to a fast FFT size for short bursts.
    size = 1 << (n - 1).bit_length()
    f = np.fft.rfftfreq(size, 1 / RATE)
    curve = (1 + (lo / np.maximum(f, 1)) ** 8) * (1 + (f / hi) ** 8)
    a = np.fft.irfft(np.fft.rfft(RNG.standard_normal(size)) / np.sqrt(curve))[:n]
    return a / a.std()


def turbulence(t, hz):
    points = np.arange(0, t[-1] + 1/hz, 1/hz)
    return np.interp(t, points, RNG.uniform(.42, 1.15, len(points)))


def bed(out, envelope, lo, hi, width=.5):
    # Keep the deepest part in phase even when the listener is using mono.
    center = noise(len(out), lo, hi)
    side = width * noise(len(out), lo, hi)
    out[:, 0] += envelope * (center + side)
    out[:, 1] += envelope * (center - side)


def burst(out, when, pan, sound):
    for channel, direction in enumerate((-1, 1)):
        start = round(when * RATE + max(0, -direction * pan) * 26)
        length = min(len(sound), len(out) - start)
        if length > 0:
            out[start:start+length, channel] += sound[:length] * np.sqrt(1 + direction * pan)


def debris(out, when, gain, scale, pan):
    # A hard edge followed by stone-on-stone rasp and smaller, uneven rebounds.
    t = times(.20 * scale)
    tap = (noise(len(t), 2500, 7900) * np.exp(-t / (.005 * scale))
           + 1.4 * noise(len(t), 360 / scale, 1700 / scale) * np.exp(-t / (.025 * scale))
           + 1.8 * noise(len(t), 130 / scale, 440 / scale) * np.exp(-t / (.038 * scale)))
    tap *= ramp(t / .0006) * gain
    for _ in range(3):
        burst(out, when, pan, tap)
        when += RNG.uniform(.027, .085) * scale
        tap *= RNG.uniform(.18, .48)


def crack(out, when, gain, scale, pan):
    t = times(1.8 * scale)
    x = t / scale
    fracture = (noise(len(t), 670, 4600) * np.exp(-x * 29)
                + 1.35 * noise(len(t), 150, 800) * np.exp(-x * 9.2)
                + 1.75 * noise(len(t), 41, 135) * np.exp(-x * 3.7))
    burst(out, when, pan, gain * fracture * ramp(x / .002) * turbulence(t, 28))


def echoes(out):
    # Scattered reflections off the floor and distant cliffs.
    dry = out.copy()
    for delay, strength in ((.068, .17), (.115, .13), (.195, .11), (.336, .095),
                            (.43, .08), (.578, .067), (.77, .04), (1.12, .033)):
        k = round(RATE * delay)
        out[k:, 0] += strength * dry[:-k, 1]
        out[k+337:, 1] += strength * dry[:-k-337, 0]


def descent():
    # One continuous gust crosses the casting boundary at six seconds.
    t = times(9)
    out = np.zeros((len(t), 2))
    wind = ramp(t / 3.3)
    opening = ramp((t - 2.3) / 2.6)
    fall = np.clip((t - 6) / 2.9, 0, 1)
    speed = fall ** 3
    bed(out, (.17 + .25*opening + .68*speed) * turbulence(t, 3.5), 32, 88, .12)
    bed(out, (.08 + .13*wind + .54*speed) * turbulence(t, 9), 85, 245, .4)
    bed(out, (.035 + .11*wind + .42*speed) * turbulence(t, 5), 235, 650, .55)
    bed(out, (.012 + .05*wind + .36*speed) * turbulence(t, 11), 660, 2200)
    bed(out, (.018*wind + .25*speed**2) * turbulence(t, 37), 2100, 7800, .75)
    # Staggered rock fissures, then fragments spilling from the cloud opening.
    for when, gain, scale, pan in ((.38, .20, 1.4, .12), (1.93, .23, 1.55, -.18),
                                   (2.81, .53, 1.2, -.32), (3.05, .42, .8, .25),
                                   (3.27, .31, 1.6, .5), (4.41, .34, 1.15, -.55),
                                   (5.37, .33, 1.4, .24), (6.03, .53, 1.3, 0)):
        crack(out, when, gain, scale, pan)
    for _ in range(55):
        debris(out, RNG.uniform(2.88, 6.35), RNG.uniform(.016, .071),
               RNG.uniform(.7, 2.9), RNG.uniform(-.88, .88))
    # Turbulent bow shock sweeps from low roar to a broad, searing rush.
    for i in range(9):
        mid = 155 * 1.52**i
        swell = np.exp(-((fall**2 - i/8) / .19)**2)
        bed(out, (.15 + .20*fall) * swell * ramp((t-5.65)/.9), mid*.74, mid*1.25, .38)
    for _ in range(24):
        at = RNG.uniform(5.8, 8.8)
        u = times(RNG.uniform(.16, .7))
        passby = np.sin(np.pi*u / u[-1]) ** 4 * RNG.uniform(.04, .19)
        burst(out, at, RNG.uniform(-.94, .94), passby * noise(len(u), 650, 2800))
    echoes(out)
    # Leave a full tenth of a second of silence before the floor gives way.
    return out * (ramp(t / .65) * ramp((8.9 - t) / .069))[:, None]


def impact():
    t = times(9)
    out = np.zeros((len(t), 2))
    # Initial air slap and a short, heavily damped ground impulse.
    bed(out, 2.0 * np.exp(-t*29), 1100, 9500, .28)
    bed(out, 1.65 * np.exp(-t*6.3), 195, 1800, .31)
    bed(out, 2.3 * np.exp(-t*2.45), 39, 150, .14)
    shock = np.sin(2*np.pi * (32*t + 6*(1 - np.exp(-t*18))))
    out += (2.2 * shock * np.exp(-t*7))[:, None]
    # Raised dirt, distant thunder rolling back and scattered embers.
    roar = turbulence(t, 5) * ramp(t/.14) * np.exp(-t*.48)
    bed(out, 1.15*roar, 30, 84, .2)
    bed(out, .53*roar, 95, 450, .5)
    bed(out, .18*roar, 450, 3200, .7)
    bed(out, .056*turbulence(t, 7)*np.exp(-t*.25), 2300, 8800, .7)
    for at, level in ((.08, .94), (.21, .63), (.54, .54), (.97, .33), (1.82, .24),
                      (2.17, .23), (3.33, .115), (4.35, .085)):
        crack(out, at, level, RNG.uniform(1.45, 2.7), RNG.uniform(-.6, .6))
    for _ in range(164):
        at = .26 + 6.5 * RNG.random()**1.7
        debris(out, at, RNG.uniform(.035, .22) * np.exp(-at*.33),
               RNG.uniform(.48, 2.88), RNG.uniform(-.95, .95))
    for _ in range(198):
        at = RNG.uniform(1.1, 8.6)
        u = times(RNG.uniform(.007, .042))
        spark = np.exp(-u*6/u[-1]) * noise(len(u), 1650, 7500)
        burst(out, at, RNG.uniform(-.98, .98), spark * RNG.uniform(.01, .085) * np.exp(-at*.2))
    echoes(out)
    return out * (ramp(t / .0012) * ramp((9 - t) / 1.7))[:, None]


def save(name, pcm):
    subprocess.run(['ffmpeg', '-nostdin', '-loglevel', 'error', '-y', '-f', 'f32le',
                    '-ar', str(RATE), '-ac', '2', '-i', 'pipe:0', '-c:a', 'libvorbis',
                    '-q:a', '6', str(DEST / (name + '.ogg'))],
                   input=pcm.astype('<f4').tobytes(), check=True)


def legacy():
    air = .55 * np.tanh(.35 * descent())
    cut = RATE * 6
    fade = ramp(times(.006) / .006)[:, None]
    air[cut-len(fade):cut] *= fade[::-1]
    air[cut:cut+len(fade)] *= fade
    save('gather', air[:cut])
    save('fall', air[cut:])
    save('impact', .66 * np.tanh(.28 * impact()))


def starfall():
    # Use the same clock as the director's preview. A cancelled charge never plays a later cue.
    script = Path(__file__).resolve().parents[1] / 'design/starfall/foley.py'
    subprocess.run([sys.executable, str(script)], check=True)
    master = script.parents[2] / 'build/starfall/foley.wav'
    encode = ['-c:a', 'libvorbis', '-q:a', '6']
    subprocess.run(['ffmpeg', '-nostdin', '-v', 'error', '-y', '-i', str(master),
                    '-t', '6', '-af', 'afade=t=out:st=5.97:d=0.03', *encode, str(DEST/'gather.ogg'),
                    '-ss', '6', '-t', '6', '-af', 'afade=t=in:st=0:d=0.03', *encode, str(DEST/'fall.ogg'),
                    '-ss', '12', '-t', '12', *encode, str(DEST/'impact.ogg')], check=True)


if __name__ == '__main__':
    DEST.mkdir(parents=True, exist_ok=True)
    if '--legacy' in sys.argv:
        legacy()
    else:
        starfall()
