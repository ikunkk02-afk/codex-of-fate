"""Legacy 1.11.1 masks for reference. For current textures run node art/spellbook.mjs."""
from math import cos, sin, pi, radians
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageChops

OUT = Path(__file__).resolve().parents[1] / 'build/legacy-restoration'
OUT.mkdir(exist_ok=True, parents=True)
N = 768
atlas = Image.new('RGBA', (N*2, N*2))

# Each tile is a 512 unit square. Red and green hold the two inks, blue and
# alpha store the two blur radii. Colour and animation are applied in game.
def start():
    global canvas, mint, gold
    canvas = [Image.new('L', (1536,1536)) for _ in range(2)]
    mint, gold = map(ImageDraw.Draw,canvas)


def tile(x,y):
    a,b = [c.resize((N,N), Image.Resampling.LANCZOS) for c in canvas]
    ink = ImageChops.lighter(a,b)
    atlas.paste(Image.merge('RGBA', (a,b,ink.filter(ImageFilter.GaussianBlur(5)),
                                    ink.filter(ImageFilter.GaussianBlur(21)))), (N*x,N*y))


def at(a, x, y):
    return 768+3*(cos(a)*x-sin(a)*y),768+3*(cos(a)*y+sin(a)*x)


def line(p, points, width=2, a=0, value=255):
    points = [at(a,*q) for q in points]
    if width:
        p.line(points, value, round(width*3), joint='curve')
    else:
        p.polygon(points, value)


def ring(p,r,w=2,x=0,y=0,value=255):
    p.ellipse([at(0,x-r,y-r),at(0,x+r,y+r)],outline=value,width=round(w*3))


def gem(p,x,y,w,h,a=0,l=0):
    line(p,[(x,y-h),(x+w,y),(x,y+h),(x-w,y),(x,y-h)],l,a)


def arc(p,r,a,span,w=2,v=255):
    line(p,[(r*sin(i*span/36),-r*cos(i*span/36)) for i in range(-36,37)],w,a,v)


def curve(p,points,w=0):
    xy = [points[0]]
    for k in range(0,len(points)-1,3):
        for i in range(1,25):
            t = i/24
            xy.append(tuple(sum(q*f for q,f in zip(axis,[(1-t)**3,3*t*(1-t)**2,3*t*t*(1-t),t**3]))
                            for axis in zip(*points[k:k+4])))
    line(p,xy,w)


# The tree is an illuminated initial. Leave the gap between the limbs open
# around the suspended seed, and echo the canopy in the taproot.
start()
for s in (1,-1):
    def branch(pts, w=0, pen=None):
        curve(pen or mint,[(s*x,y) for x,y in pts],w)

    branch([(0,19),(2,-7),(35,1),(39,-46),(31,-16),(10,-19),(0,1),
            (-11,25),(22,38),(50,43),(22,31),(7,31),(0,19)])
    branch([(3,5),(4,33),(31,11),(71,20),(39,15),(31,2),(50,-7),
            (37,-8),(17,10),(3,5)])
    branch([(14,-11),(34,-39),(71,-12),(83,-50),(65,-25),(32,-51),(14,-11)])
    branch([(50,-31),(55,-45),(50,-61),(36,-70),(48,-53),(41,-39),(50,-31)])
    branch([(57,-8),(78,-12),(86,-18),(89,-31),(79,-21),(66,-30),(57,-8)])
    branch([(2,20),(9,41),(2,54),(25,66),(11,51),(25,39),(2,20)])
    branch([(11,34),(21,47),(49,39),(55,57),(60,43),(32,32),(11,34)])
    branch([(30,39),(28,58),(44,54),(42,66)],2.7,gold)
    branch([(33,17),(38,30),(60,22),(74,38)],2.5)
    for x,y,dx,dy in [(17,-53,3,-23),(25,-38,6,-19),(56,-46,3,-18),
                      (59,-39,15,-20),(73,-16,20,-2),(62,4,23,-8),
                      (44,1,14,-12),(60,8,17,6),(28,-55,2,-13)]:
        branch([(x,y),(x+dx*.3-dy*.38,y+dy*.3+dx*.38),(x+dx*.85,y+dy*.77),
                (x+dx,y+dy),(x+dx*.75+dy*.28,y+dy*.75-dx*.28),
                (x+dx*.18+dy*.24,y+dy*.18-dx*.24),(x,y)],0,gold if x in (17,59,44) else mint)
    for x,y,r in [(8,-64,2),(42,-38,2),(32,53,2),(61,32,2.7),(93,-5,1.8),(13,67,1.9)]:
        gem(gold,s*x,y,r,r*1.5)
gem(gold,0,-32,12,21,l=2.8)
gem(gold,0,-32,5,11)
gem(mint,0,-75,5,13)
gem(gold,0,64,5,22)
gem(mint,0,10,4,8)
tile(0,0)

# Interlaced orbital filigree, rotating separately from the root.
start()
for i in range(8):
    a = i*pi/4
    line(mint,[(0,-156),(51,-102),(111,-111)],2,a,210)
    line(gold,[(0,-152),(17,-126),(0,-111),(-17,-126),(0,-152)],1.8,a)
    gem(mint,0,-127,5,12,a)
    for s in (1,-1):
        line(mint,[(0,-160),(s*12,-149),(s*35,-145),(s*44,-138)],2.3,a)
    arc(gold,139,a+pi/8,.156,1.7)
    gem(gold,0,-139,4,6,a+pi/8)
    arc(mint,100,a+pi/8,.31,2.7)
ring(gold,106,1.7)
ring(mint,161,2.6)
tile(1,0)

# A ring of 32 angular runes. Draw each as strokes in local coordinates.
start()
letters = ('ce ca,ac ca ec,ae cc ee','aa cc ea,ce cc','ae aa ec ac','ca ce,aa cc ea,ac ce ec',
           'aa ca ae,ac ec,ea ee','ac ca ec ce ac,ca aa','aa ae ec aa,ca ea','ca ce,ac ec,ad ca ed',
           'aa ce ea,ac ec','ae ca ee,ad ed,ca ce','aa ce ec aa,ea ec','aa ce ea,ca ce',
           'ae ac ca ec ee,bc dc','ca ce,aa ac cc ea','ae ca ee,aa ce ea','ae ea aa ee')
for i in range(40):
    a = i*pi/20
    if i%5==0:
        gem(gold,0,-180,7,14,a,2.4)
        gem(mint,0,-180,2.8,6,a)
    else:
        for stroke in letters[(i-i//5-1)%16].split(','):
            line(mint,[((ord(x)-99)*3.7,-180+(ord(y)-99)*4.8) for x,y in stroke.split()],2.7,a)
    line(gold,[(0,-178),(0,-182)],2.4,a+pi/40)
ring(gold,165,1.8)
ring(mint,196,3.2)
ring(mint,201,1.4)
tile(0,1)

start()
for i in range(8):
    a = i*pi/4
    arc(mint,211,a+pi/8,.264,2.1)
    arc(gold,218,a+pi/8,.19,1.7)
    for j in range(-3,4):
        line(mint,[(0,-215),(0,-226+abs(j)*2.4)],2,a+pi/8+j*.031)
    length = 246 if i%2==0 else 233
    gem(gold,0,-207,12,length-207,a,2.8)
    gem(mint,0,-207,6,14,a)
    for s in (1,-1):
        line(gold,[(s*9,-217),(s*28,-203),(s*48,-203)],2.5,a)
        line(mint,[(s*15,-221),(s*31,-212),(s*42,-212),(s*26,-218)],0,a)
        gem(gold,s*49,-203,3,4,a)
tile(1,1)
atlas.save(OUT/'engraving.png')
(OUT/'engraving.png.mcmeta').write_text('{"texture":{"blur":true,"clamp":true}}\n')

# A pair of pixel illuminated manuscripts, one on each face of the leaf.
paper = Image.new('RGB',(112,72),'#183033')
for side in range(2):
    page = Image.new('RGB',(56,72),'#0e4d50')
    pen = ImageDraw.Draw(page)
    pale, warm, green = '#e5fff1','#ffdc83','#4fffd4'
    for y in range(72):
        for x in range(56):
            f = max(0,1-((x-27)/30)**2-((y-31)/39)**2)
            pen.point((x,y),(14+int(f*5),47+int(f*87),51+int(f*69)))
    for k,c in [(0,'#b27838'),(1,warm),(2,'#724836'),(5,'#51c7aa')]:
        pen.rectangle((k,k,55-k,71-k),outline=c)
    for x in [5,50]:
        for y in [5,66]:
            pen.polygon([(x,y-3),(x+3,y),(x,y+3),(x-3,y)],fill=warm)
            pen.point((x,y),pale)
    pen.ellipse((10,13,45,48),outline=green)
    pen.ellipse((13,16,42,45),outline=warm)
    for x,y in [(28,13),(28,48),(10,31),(45,31)]:
        pen.polygon([(x,y-3),(x+2,y),(x,y+3),(x-2,y)],fill=pale)
    if side:
        pen.line([(18,31),(28,23),(37,31),(28,39),(18,31)],warm,2)
        pen.polygon([(28,18),(32,31),(28,43),(24,31)],fill=pale)
        pen.line((28,28,28,34),green,2)
    else:
        pen.line([(28,21),(28,37),(23,41),(28,37),(33,41)],warm,2)
        for s in (-1,1):
            for x,y in [(6,26),(10,32)]:
                pen.line([(28,y+4),(28+s*x,y-1)],pale,2)
                pen.polygon([(28+s*x,y-4),(28+s*(x-5),y-2),(28+s*(x-6),y+2),(28+s*x,y)],fill=green)
    for y in (9,53,57,61):
        for i in range(9):
            x = 10+4*i
            if (i+y+side)%5: pen.line((x,y,x+1+(i+y)%2,y),warm if y==9 else green,2)
    paper.paste(page,(56*side,0))
paper.save(OUT/'leaves.png')
