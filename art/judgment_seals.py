"""Bake two wrapping polar bands. R: engraving, G: penumbra, B: jewels."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageChops

OUT = Path(__file__).resolve().parents[1] / 'src/client/resources/assets/codex-of-fate/textures/judgment'
W, H, AA = 4096, 192, 3
PAD = 160
ink, jewels = [Image.new('L', ((W+2*PAD)*AA, 2*H*AA)) for _ in range(2)]
pen, gem = ImageDraw.Draw(ink), ImageDraw.Draw(jewels)


def line(x, y, points, weight=4, value=255, brush=pen):
    coords = [((x+dx+PAD)*AA, (y+dy)*AA) for dx, dy in points]
    brush.line(coords, fill=value, width=round(weight*AA), joint='curve')


def diamond(x, y, w, h, weight=4, value=255, brush=pen):
    line(x, y, [(0,-h), (w,0), (0,h), (-w,0), (0,-h)], weight, value, brush)


def jewel(x, y, size):
    diamond(x,y,size*.69,size,5)
    diamond(x,y,size*.38,size*.62,6,255,gem)
    line(x,y,[(0,-size*.55),(0,size*.55)],5,255,gem)


# Strokes on a five-column grid. Each inscription has a distinct silhouette.
SIGILS = [
    'ca ce,ab cc eb,ad cc ed', 'aa ac ce ec ea,ca cc,bb db',
    'ae ca ee,ac ec,cc ce', 'ab ca eb cc ab,cc ce,ad ce ed',
    'aa ce ea,ab eb,cc ee', 'ca ae cc ee ca,cb cd',
    'ae aa ec ae,ca ce', 'ba be,da de,ab dc ed,ad db',
    'aa ec ae,ea ac ee', 'ae ac ca ec ee,ac ec,cc ce',
    'ca ce,aa cc ea,ab cd eb,be de', 'aa ae ee,ea ec ac,ca ce',
    'ac ca ec ce ac,aa ce ea', 'aa cc ae,cc ec,ea ee',
    'ca ce,aa ac cc,ee ec cc,ad eb', 'ae ac ec ea,aa ce ea,cd ee',
]


def glyph(x, index):
    for stroke in SIGILS[index % len(SIGILS)].split(','):
        pts = [((ord(u)-99)*8, (ord(v)-99)*12) for u,v in stroke.split()]
        line(x, H+92, pts, 5.5)


def track(y, weight, value=255):
    line(-PAD, y, [(0,0),(W+2*PAD,0)], weight, value)


# Inner wheel: overlapping lancets with chain links and sixteen suspended rubies.
for args in [(35,5),(43,2,195),(129,3),(146,6),(154,2,165)]:
    track(*args)
for i in range(-1,18):
    x = i*256
    for side in (-1,1):
        def arc(points, width, value=255):
            line(x,0,[(side*a,b) for a,b in points],width,value)
        arc([(0,14),(36,82),(128,129),(220,82),(256,14)],4)
        arc([(0,118),(42,70),(128,48),(202,69)],3,195)
        arc([(15,78),(53,105),(95,93),(128,58)],4)
        arc([(48,128),(89,112),(128,77)],2,205)
        arc([(14,126),(30,109),(46,126)],3)
    diamond(x,80,41,57,3)
    jewel(x,80,30)
    jewel(x+128,76,15)
    for j in range(8):
        line(x+j*32,133,[(0,0),(0,9)],4,205)
    if i%4 == 0:
        diamond(x,82,59,73,5)
        line(x,80,[(0,-72),(0,78)],3,255,gem)

# Outer wheel: inscribed brass, minute marks and eight compass reliquaries.
for args in [(34,2),(43,6),(57,2),(128,3),(143,5),(151,2,170)]:
    track(H+args[0], *args[1:])
for i in range(-1,10):
    x = i*512
    for j in range(1,8):
        glyph(x+j*64, (i*7+j*5)%16)
        if j<7:
            diamond(x+j*64+32,H+92,3,6,3,185)
    for j in range(1,32):
        length = 19 if j%4==0 else 9
        line(x+j*16,H+140,[(0,-9),(0,length)],3 if j%4 else 5,220)
    for side in (-1,1):
        line(x,H,[(side*u,v) for u,v in [(0,12),(36,65),(36,112),(0,182)]],5)
        line(x,H,[(side*u,v) for u,v in [(0,172),(65,146),(148,144)]],4)
        line(x,H,[(side*u,v) for u,v in [(0,19),(82,43),(178,43)]],3,190)
    diamond(x,H+92,33,58,10,0)
    diamond(x,H+92,33,58,4)
    jewel(x,H+92,35 if i%2==0 else 24)
    jewel(x+256,H+147,12)


def crop(layer):
    return layer.resize((W+2*PAD,2*H), Image.Resampling.LANCZOS).crop((PAD,0,PAD+W,2*H))


lines = crop(ink)
stones = crop(jewels)
glow = crop(ImageChops.lighter(ink,jewels).filter(ImageFilter.GaussianBlur(6*AA)))
OUT.mkdir(parents=True, exist_ok=True)
Image.merge('RGB', (lines,glow,stones)).save(OUT / 'seals.png')
