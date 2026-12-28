"""Original stereo restoration foley. Generate with python art/rewind_sfx.py."""
from pathlib import Path
import subprocess
import numpy as np
from meteor_sfx import RATE, RNG, times, ramp, noise, turbulence, burst, bed, debris, crack

DEST = Path(__file__).resolve().parents[1] / 'src/client/resources/assets/codex-of-fate/sounds/rewind'


def toll(t, f):
    # Inharmonic metal modes, loose clapper and the sound of the empty shell.
    a = np.zeros(len(t))
    for ratio, amp, decay in [(1, .56, 1.6), (2.09, .52, 2.1), (2.72, .4, 2.8),
                              (4.18, .25, 2.3), (5.43, .17, 2.6), (7.14, .16, 5), (12.6, .09, 8)]:
        a += amp * np.exp(-t*decay) * np.sin(2*np.pi*f*ratio*t)
    a += .7*noise(len(t), 460, 5700)*np.exp(-58*t)
    return a*ramp(t/.003)*ramp((t[-1]-t)/.08)


def save(name, data):
    # Early reflections without delaying the main clack.
    for ms in (44, 79, 157, 273, 443):
        n = round(ms*RATE*.001)
        data[n:] += (.19-.00026*ms)*data[:-n, ::-1]
    t = times(len(data)/RATE)
    env = ramp(t/.008)*ramp((t[-1]-t)/.09)
    gain = .118/np.sqrt(np.mean(data*data))
    pcm = (.77*np.tanh(data*gain/.77)*env[:, None]).astype('<f4')
    print(name, len(pcm)/RATE, 'peak dBFS', 20*np.log10(np.abs(pcm).max()), 'rms dBFS', 10*np.log10(np.mean(pcm**2)))
    subprocess.run(['ffmpeg', '-nostdin', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(RATE),
                    '-ac', '2', '-i', 'pipe:0', '-c:a', 'libvorbis', '-q:a', '6', str(DEST/(name+'.ogg'))],
                   input=pcm.tobytes(), check=True)


def rewind(duration, full):
    t = times(duration)
    out = np.zeros((len(t),2))
    reverse = np.zeros_like(out)
    hit = 2.6 if full else 1.64
    last = 13.7 if full else 3.64
    # A watch running backwards, with a perceptible silence between the first two catches.
    t0 = .18
    while t0 < last-.2:
        h = times(.16)
        k = RNG.uniform(.83, 1.16)
        esc = (noise(len(h), 1400, 4800)*np.exp(-84*h)+np.cos(h*6740*k)*np.exp(-50*h))*ramp(h/.0006)
        pan = RNG.uniform(-.32,.32)
        burst(out,t0,pan,.32*esc)
        burst(out,t0+.05,pan,.28*esc[::-1])
        t0 += .67/(1+.25*t0)
    burst(out,.03,0,toll(times(2.1),144)*.60)
    burst(out,hit-1.43,0,.68*toll(times(1.43),144)[::-1])
    burst(out,hit,-.04,.7*toll(times(1.8),89))
    # The interval between flying debris collapses towards the final landing.
    rise = ramp((t-hit*.66)/2.1)
    sustain = rise*(1-ramp((t-last+.62)/.58))
    bed(out,(.054+.089*sustain)*turbulence(t,7),31,92,.22)
    bed(out,sustain*.059*turbulence(t,3),115,624)
    bed(out,sustain*.021*turbulence(t,9),1180,5300,.82)
    for i in range(432 if full else 78):
        end = RNG.uniform(hit*.55,last-.12)
        pan = RNG.uniform(-1,1)
        debris(reverse, duration-end, RNG.uniform(.028,.12), RNG.uniform(.48,2), pan)
        if i%4==0:
            debris(out, end, RNG.uniform(.033,.12), RNG.uniform(.7,1.8), -pan)
    for end in ([hit,5.3,7.7,10.25,12.96] if full else [hit,2.48]):
        width = min(end-.1,RNG.uniform(1.22,2.37))
        h = times(width)
        u = h/width
        crack(reverse,duration-end,.31,1.03,RNG.uniform(-.84,.84))
        swell = noise(len(h),85,1400)*u**3
        swell += np.sin(2*np.pi*(50*h+33*h**2/width))*.91*ramp(u)
        burst(out,end-width,.4,.18*swell*ramp((1-u)*26))
    if full:
        # The tracking shot passes a fast slab from right to left.
        for pan,when in [(1,5.63),(-1,6.09),(.68,8.57),(-.8,9.46)]:
            h=times(1.28)
            gust=noise(len(h),63,456)+.37*noise(len(h),640,2750)
            burst(out,when,pan,.24*gust*np.exp(-((h-.55)**2)/.047))
    save('reverse' if full else 'tick',out+reverse[::-1])


def resolve():
    t=times(2.8)
    out=np.zeros((len(t),2))
    crack(out,.02,.37,.87,0)
    burst(out,.023,0,.62*toll(t,176))
    burst(out,.02,0,.65*np.sin(2*np.pi*(42*t+10*(1-np.exp(-7*t))))*np.exp(-3*t))
    bed(out,.092*np.exp(-1.4*t),300,3450,.84)
    for _ in range(41):
        debris(out,RNG.uniform(.05,1.28),.061,RNG.uniform(.48,1.18),RNG.uniform(-1,1))
    save('seal',out)


if __name__=='__main__':
    DEST.mkdir(parents=True,exist_ok=True)
    rewind(13.7,True)
    rewind(4.18,False)
    resolve()
