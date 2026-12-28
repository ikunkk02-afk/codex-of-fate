"""Positional blade impacts and a finishing blast. Run python art/deathmark_sfx.py to rebuild."""
from pathlib import Path
import subprocess

import numpy as np
from meteor_sfx import RATE, noise, times, ramp, turbulence, RNG

DEST = Path(__file__).resolve().parents[1] / 'src/client/resources/assets/codex-of-fate/sounds/deathmark'


def blade(name, duration, weight, pitch):
    t = times(duration)
    # Air displaced immediately before the edge makes contact, then a downward sweep.
    u = np.maximum(t - .010, 0)
    x = u * pitch
    air = ramp(t / .012) * np.exp(-x * 30)
    whoosh = .48 * noise(len(t), 1080, 5300) + .18 * noise(len(t), 290, 990)
    whistle = np.sin(2*np.pi*(760*x + 32*(1-np.exp(-76*x))))
    out = air * (whoosh + .22 * whistle)

    # A brittle attack, an inharmonic steel ring and a short, lower body impact.
    start = ramp(u/.0008)
    snap = noise(len(t), 2450, 11200) * np.exp(-x*156)
    rough = noise(len(t), 690, 4800) * np.exp(-x*57)
    body = .53*noise(len(t), 160, 650) * np.exp(-x*38)
    thump = np.sin(2*np.pi*((108-22*weight)*x + 3.4*(1-np.exp(-75*x))))
    impact = .68*snap + .52*rough + (.48 if weight==0 else 1)*body
    impact += (.32+.54*weight)*thump*np.exp(-x*(35-8*weight))
    for freq, amp in [(948,.09),(1847,.19),(2950,.16),(4913,.086)]:
        freq *= RNG.uniform(.96,1.06)
        impact += amp*np.sin(2*np.pi*freq*x)*np.exp(-x*(21-6*weight))
    out += start * impact
    if weight:
        # The heavy blade has a deeper fracture and a few reflections.
        out += start * weight * .37 * noise(len(t), 47, 145) * np.exp(-x*14)
        for delay, gain in [(.031,.23),(.061,.11),(.122,.075),(.187,.05)]:
            offset = round(delay*RATE)
            out[offset:] += gain * weight * out[:-offset]
    env = ramp((t[-1]-t)/(.026+.045*weight))
    save(name, .78*np.tanh(1.12*out)*env)


def explosion():
    # Strike immediately on the flash. A short air slap gives way to a much lower
    # pressure wave, with enough midrange to carry the blast on small speakers.
    t = times(1.48)
    n = len(t)
    slap = .80 * noise(n, 1800, 9200) * np.exp(-t*81)
    rip = turbulence(t, 82) * noise(n, 470, 3100) * np.exp(-t*18)
    front = np.sin(2*np.pi*(45*t + 3.8*(1-np.exp(-t*37))))
    out = slap + .85*rip + 1.14*front*np.exp(-t*10)
    out += 1.03 * noise(n, 112, 490) * turbulence(t, 39) * np.exp(-t*8.8)
    out += 1.13 * noise(n, 36, 128) * turbulence(t, 19) * np.exp(-t*4.9)
    out *= ramp(t/.0006)

    # Short, irregular returns, then the rolling low end. Keep it mono so the
    # game can pan the explosion towards the victim.
    dry = out.copy()
    for delay, gain in [(.024,.36),(.059,.27),(.094,.21),(.164,.14),(.283,.075),(.46,.035)]:
        k = round(delay*RATE)
        out[k:] += dry[:-k]*gain
    tail = .55*noise(n, 32, 95) + .27*noise(n, 98, 340) + .093*noise(n, 400, 1760)
    out += tail * ramp(t/.13) * turbulence(t, 10) * np.exp(-t*2.82)
    for _ in range(23):
        at = .075 + .83*RNG.random()**1.7
        k = round(at*RATE)
        u = times(.11)
        chip = noise(len(u), 840, 5700)*np.exp(-u*220) + noise(len(u), 210, 1200)*np.exp(-u*53)
        out[k:k+len(u)] += chip*ramp(u/.0005)*RNG.uniform(.04,.22)*np.exp(-1.9*at)
    save('cleave', .80*np.tanh(.96*out)*ramp((t[-1]-t)/.29))


def save(name, signal):
    pcm = signal.astype('<f4')
    print(name, 'duration', len(pcm)/RATE, 'rms dBFS', round(10*np.log10(np.mean(pcm**2)),1))
    subprocess.run(['ffmpeg','-nostdin','-v','error','-y','-f','f32le','-ar',str(RATE),
                    '-ac','1','-i','pipe:0','-c:a','libvorbis','-q:a','6',str(DEST/(name+'.ogg'))],
                   input=pcm.tobytes(), check=True)


if __name__ == '__main__':
    DEST.mkdir(exist_ok=True, parents=True)
    for i, scale in enumerate([1.0,1.14,.89]):
        blade(f'slice{i+1}', .15, 0, scale)
    blade('crush1', .29, 1, .89)
    blade('crush2', .29, 1, .81)
    explosion()
