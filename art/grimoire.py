"""Build the 16 x 20 book faces and the GeckoLib model. Requires Python 3 and mc-asset."""
import json
import shutil
import subprocess
from pathlib import Path

ART = Path(__file__).resolve().parent
OUT = ART.parent / 'src/main/resources/assets/codex-of-fate'
NAME = 'watching_grimoire'
UNIT = .75  # 16 texels across the 12-unit book
SIZE = 64

# Purple leather, antique gold and luminous turquoise share the darkest shade.
palette = """[palette]
. = transparent
D = #21152F role=outline
V = #39234E role=shadow
P = #563172 role=base
H = #8653A4 role=light
B = #6E3630 role=outline
G = #C47837 role=base
Y = #FFCD67 role=light
W = #FFF1A0 role=highlight
T = #14536B role=dark
C = #29D6C6 role=accent
A = #AEFFF1 role=highlight
R = #CF082D role=base
S = #7B0D2B role=shadow
E = #FF3841 role=light
F = #FFE4D3 role=highlight"""

tiles = {}
def tile(name, art):
    rows = art.split()
    assert all(len(r) == len(rows[0]) for r in rows), (name, rows)
    tiles[name] = rows

tile('front', """
YYGPPHHHHHHPPGYY
YGHPPPPPPPPPPPGG
GPPPPVVPPPVPVPPG
HPVVPVVDVDVVPVPV
HPVPPVDVVDVPPVPV
PPVPPVVVVVPPVPPV
PPVPPVDDDDVVPPVV
PPVPVDDDDDDVVPPV
PVVVDDDDDDDDVVVV
PVVVDDDDDDDDDVVV
PVVVDDDDDDDDVVVV
PPVVVDDDDDDVVVPV
PPVPVVDDDDVVPVPV
VPVPVVVVVVVVPVPV
VPVPPVVDVDVVPVVV
VPVVPVVDVDVVPVVV
VPVVVPPVVVPPVVVD
GVVVPVVPPPVVVVVG
YGVVVVVVVVVVVDGB
GGBDDDDDDDDDDBGB
""")
tile('back', """
YYGPPHHHHHHPPGYY
YGHPPPPPPPPPPPGG
GPPPPPPPPPPPVVPG
HPPPPPPYYPPPPVPV
HPVPPPYPPYPPPVPV
PPVPPYPPPPYPPVPV
PPVPYPPHHPPYPVPV
PPVYPPHYYHPPYVPV
PPYPPHYACYHPPYPV
PYPPHYACCTYHPPYV
PVYPPHYCTYHPPYVV
PPVYPPHGGHPPYVVV
VPVPYPPHHPPYVVVV
VPVPPYPPPPYPPVVV
VPVVPPYPPYPPVVVV
VPVVPVPYGPVVPVVD
VPVVVPPVVVPPVVVD
GVVVPVVPPPVVVVVG
YGVVVVVVVVVVVDGB
GGBDDDDDDDDDDBGB
""")
tile('binding', """
HPPV HPPV HPPV HPPV HPPV HPPV HPPV
HYGP HYGP HPPV HPPV HGGP HGGP
HPPV HPPV HPPV HPPV HPPV HPPV HPPV
""")
tile('paper', ' '.join(['YWYG']*4+['GYYG']*3+['YWWG']*5+['YWYG']*5+['GYYB']))
tile('ends','GGYYYYYYYYGGGG YWWWWYYYYYYGGG WWWYYYYYYYGYYG GGGGGGGGGGGGBB')
tile('edge','PHHHHHPPPPPVVVVD')
tile('band','WYGB')
tile('brass','Y')
tile('shadow','G')
tile('dark','V')
tile('clasp','YY GG')
tile('silk','T T C C Y')
tile('ribbon','V P H G')
tile('stone','A C')
tile('spark','.A. AFA .A.')
tile('corner','WYYG YGB. YB.. G...')
for suffix in ['r','b','rb']:
    rows=tiles['corner']
    if 'b' in suffix: rows=rows[::-1]
    tiles['corner'+suffix]=[r[::-1] if 'r' in suffix else r for r in rows]

# Four identical quadrants keep the last and first keyframes continuous.
tile('dial',"""
....GG.GG....
..YB.....BY..
.YC.......CY.
.B.........B.
G...........G
G...........G
.............
G...........G
G...........G
.B.........B.
.YC.......CY.
..YB.....BY..
....GG.GG....
""")
tile('crown',"""
..Y..
.YAY.
..C..
..G..
""")
tile('pendant','..G.. ..C.. .YAY. ..Y..')
tile('blood',"""
SSRRRRRSS
SRREEERRS
REEEEEEER
SREEEEERS
SSRRRRRSS
""")
tile('iris',"""
.SDS.
SFDRS
REDER
SRDRS
.SDS.
""")
tile('upper','PPHHHPPPV VVPPPPVVV DDDDDDDDD')
tile('lower','GGYYYYYGG VVVPPPVVV VVVVVVVVV')
tile('setting',"""
.......Y.......
.....WYYYB.....
...WYY...YYG...
..YY.......GYB.
GYD.........DYG
..GB.......BG..
...BGG...GGB...
.....BGGGB.....
.......G.......
""")

tile('parchment','''
GGGGGGGGGGGGGG
GYBYYYYYYYYBYG
GBYYYYBYYYYYBG
GYWWWWWWWWWWYG
GYWWWWWWWWWWYG
GYWWWWWWWWWWYG
GYWWWWWWWWWWYG
GYWWWWWWWWWWYG
GYWWWWWWWWWWYG
GYWWWWWWWWWWYG
GYWWWWWWWWWWYG
GYWWWWWWWWWWYG
GYBBBWBWBBBBYG
GYWWWWWWWWWWYG
GYBWBBBWBBWWYG
GBYYYYGYYYYYBG
GYBYYYYYYYYBYG
GGGGGGGGGGGGGG
''')
tile('seal_eye', '''
....B....
..BBRBB..
.BSRDRSB.
BSFEDERSB
.BSRDRSB.
..BBRBB..
....B....
''')
tile('seal_star', '''
....T....
.B..C..B.
..BTCTB..
...CAC...
TTCAAACTT
...CAC...
..BTCTB..
.B..C..B.
....T....
''')
# Pack the individual drawings into one editable mc-asset grid, without resampling.
atlas = [['.']*SIZE for _ in range(SIZE)]
uv = {}
x=y=height=0
for name,rows in sorted(tiles.items(),key=lambda kv:-len(kv[1])):
    w,h=len(rows[0]),len(rows)
    if x+w>SIZE:
        x,y,height=0,y+height+1,0
    assert y+h<=SIZE, name
    for j,row in enumerate(rows):
        atlas[y+j][x:x+w]=row
    uv[name]={'uv':[x,y],'uv_size':[w,h]}
    x+=w+1
    height=max(height,h)

def output(folder,ext):
    path=OUT/folder/'item'/(NAME+ext)
    path.parent.mkdir(exist_ok=True,parents=True)
    return path

def save(data,folder,ext):
    output(folder,ext).write_text(json.dumps(data,indent=2)+'\n',encoding='utf8')

def render(suffix):
    tool = ART.parent/'build/mc-tools/node_modules/mc-asset/bin/mc-asset.js'
    cmd = ['node',str(tool)] if tool.exists() else [shutil.which('mc-asset') or 'mc-asset']
    subprocess.run([*cmd,'render',str(ART/(NAME+suffix+'.grid')),
                    '--output',str(output('textures',suffix+'.png')),'--force'],check=True)

(ART/(NAME+'.grid')).write_bytes((palette+'\n\n[grid]\n' +
        ''.join(''.join(row)+'\n' for row in atlas)).encode())
render('')
render('_icon')


bones=[]
def bone(name,pivot=(0,0,0),parent='book'):
    b=dict(name=name,pivot=list(pivot),cubes=[])
    if parent: b['parent']=parent
    bones.append(b)
    return b['cubes']

def box(b,center,size,texture,**faces):
    mapping={f:uv[faces.get(f,texture)] for f in ['north','south','up','down','east','west']}
    b.append(dict(origin=[round(c-s/2,5) for c,s in zip(center,size)],size=list(size),uv=mapping))

def overlay(b,x,y,z,texture,w=None,h=None,face='north'):
    w=w or len(tiles[texture][0])*UNIT
    h=h or len(tiles[texture])*UNIT
    b.append(dict(origin=[round(x-w/2,5),round(y-h/2,5),z],size=[w,h,0],uv={face:uv[texture]}))


b=bone('book',parent=None)
for z,cover in [(-1.625,'front'),(1.625,'back')]:
    box(b,(0,0,z),(12,15,.75),'edge',north=cover,south=cover,east='dark',west='dark')
# Split the binding hardware with the two halves so nothing bridges the open spread.
front=bone('cover',(-5.1,0,0))
front.append(b.pop(0))
for side,sign,part in [(front,-1,'north'),(b,1,'south')]:
    box(side,(.375,0,.70*sign),(10.5,13.5,1.12),'paper',up='ends',down='ends')
    for y in (-7.125,-3.375,3.375,7.125):
        box(side,(-5.62,y,sign*1.02),(.96,.75,2.04),'band',up='brass',down='shadow',north='brass',south='shadow')
    for sy in (-1,1):
        for sx in (-1,1):
            suffix=('r' if -sign*sx>0 else '')+('b' if sy<0 else '')
            overlay(side,sx*4.5,sy*6,sign*2.1,'corner'+suffix,face=part)
            box(side,(sx*5.625,sy*7.125,sign*1.03),(.85,.85,2.06),'band',up='brass',down='shadow',north='brass',south='shadow')
        box(side,(5.625,sy*3,sign*1.04),(.84,1.5,2.07),'band',up='brass',down='shadow',north='clasp',south='clasp')
        if sign<0: overlay(side,4.875,sy*3,-2.11,'stone')
box(b,(-5.625,0,0),(.76,14.98,3.74),'binding',up='brass',down='shadow',north='dark',south='dark')
for i in range(3):
    leaf=bone('leaf'+str(i),(-5.1,0,0))
    ink=bone('luminous_seal'+str(i),parent='leaf'+str(i))
    z=(i-1)*.08
    box(leaf,(.375,0,z),(10.5,13.5,.05),'ends',north='parchment',south='parchment')
    for face,d in [('north',-1),('south',1)]:
        overlay(ink,.375,1,z+d*.031,'dial',6,6,face)
        overlay(ink,.375,1,z+d*.034,'seal_eye' if d<0 else 'seal_star',4,3.5,face)
for name,x,z,h in [('silk',-3.375,-.64,3.75),('ribbon',-1.875,.52,3)]:
    tab=bone(name,(x,-6.75,z))
    box(tab,(x,-6.75-h/2,z),(.75,h,.12),'dark',north=name,south=name)

X,Y=.375,.375
overlay(bone('luminous_dial',(X,Y,-2.07)),X,Y,-2.07,'dial')
overlay(bone('luminous_crown'),X,Y+5.625,-2.12,'crown')
overlay(bone('luminous_pendant'),X,Y-5.625,-2.12,'pendant')
overlay(bone('luminous_sclera',(X,Y,-2.16)),X,Y,-2.16,'blood')
overlay(bone('luminous_iris',(X,Y,-2.19)),X,Y,-2.19,'iris')
overlay(bone('lower_lid',(X,Y-2.25,-2.22)),X,Y-.75,-2.22,'lower')
overlay(bone('upper_lid',(X,Y+2.25,-2.25)),X,Y+.75,-2.25,'upper')
overlay(bone('bezel'),X,Y,-2.29,'setting')
for i,(dx,dy) in enumerate([(-3,3),(3,-3),(-2.25,-3.75),(2.25,3.75)]):
    spark=bone('luminous_spark'+str(i),(X+dx,Y+dy,-2.36))
    overlay(spark,X+dx,Y+dy,-2.36,'spark')
wisps=[(-6.8,1.7), (6.65,-1.7),(-5.5,6.9),(4.8,6.5),(-6.34,-3.8),(6.7,2.85)]
for i,(x,y) in enumerate(wisps):
    overlay(bone('luminous_wisp'+str(i),(x,y,-2.4)),x,y,-2.4,'spark')

description=dict(identifier='geometry.'+NAME,texture_width=SIZE,texture_height=SIZE,
                 visible_bounds_width=2,visible_bounds_height=2,visible_bounds_offset=[0,0,0])
for part in bones:
    if part.get('parent')=='book' and part['name'] not in ('cover','leaf0','leaf1','leaf2','ribbon'):
        part['parent']='cover'
save({'format_version':'1.12.0','minecraft:geometry':[dict(description=description,bones=bones)]},'geo','.geo.json')

# Time in seconds. Eyes start at rest, focus briefly, dart left and right, then fall asleep.
def keys(*pairs):
    return {str(round(t,3)):value for t,value in pairs}

def lid(*pairs):
    return {'scale':keys(*[(t,[1,s,1]) for t,s in pairs])}

def swing(a,b):
    return {'rotation':keys(*[(i*.75,[0,0,angle]) for i,angle in enumerate([a,0,b,0,a,0,b,0,a])])}

closed=[(0,1),(.42,1)]
rest=[(4.25,1),(6,1)]
watch={
    'upper_lid':lid(*closed,(.57,.76),(.81,.05),(.99,.105),(1.32,.1),(1.55,.17),(1.81,.1),
                    (2.28,.1),(2.5,.18),(2.78,.085),(3.38,.09),(3.7,.13),(3.93,.12),(4.09,.65),*rest),
    'lower_lid':lid(*closed,(.62,.71),(.86,.045),(1.14,.08),(1.68,.1),(2.15,.08),(2.6,.12),
                    (3.26,.07),(3.93,.1),(4.16,.8),*rest),
    'luminous_iris':{'position':keys((0,[0,0,0]),(1.24,[0,0,0]),(1.32,[-.1,.015,0]),
                        (1.5,[-1.43,.08,0]),(1.68,[-1.35,.04,0]),(2.22,[-1.35,.04,0]),
                        (2.32,[-1.18,.04,0]),(2.55,[1.43,-.09,0]),(2.74,[1.35,-.045,0]),
                        (3.35,[1.35,-.045,0]),(3.59,[-.07,0,0]),(3.75,[0,0,0]),(6,[0,0,0])),
                      'scale':keys((0,[.01,.01,1]),(.4,[.01,.01,1]),(.57,[1,1,1]),(1.28,[1,1,1]),
                                   (1.5,[.89,.99,1]),(2.25,[.89,.99,1]),(2.43,[1,1,1]),
                                   (2.56,[.89,.99,1]),(3.35,[.89,.99,1]),(3.6,[1,1,1]),
                                   (4.1,[1,1,1]),(4.24,[.01,.01,1]),(6,[.01,.01,1]))},
    'luminous_sclera':lid((0,.01),(.4,.01),(.54,1),(4.14,1),(4.24,.01),(6,.01)),
    'luminous_dial':{'rotation':keys((0,[0,0,0]),(.4,[0,0,1]),(1,[0,0,20]),(3.92,[0,0,78]),
                                     (4.36,[0,0,86]),(6,[0,0,90]))},
    'silk':swing(-7,5),'ribbon':swing(4,-5)
}
for i,t in enumerate([.64,1.32,2.3,3.04]):
    watch['luminous_spark'+str(i)]={'scale':keys((0,[.01,.01,1]),(t,[.01,.01,1]),
            (t+.24,[1,1,1]),(t+.38,[.72,.72,1]),(t+.86,[.01,.01,1]),(6,[.01,.01,1]))}
for i,(x,y) in enumerate(wisps):
    t=.48+i*.51
    s=.8 if i%3==0 else .51
    outward=.65 if x>0 else -.65
    watch['luminous_wisp'+str(i)]={
        'position':keys((0,[0,0,0]),(t,[0,0,0]),(t+1.32,[outward,2.28,-.24]),(6,[0,0,0])),
        'scale':keys((0,[.001,.001,1]),(t,[.001,.001,1]),(t+.41,[s,s,1]),
                     (t+.75,[s*.67,s*.67,1]),(t+1.32,[.001,.001,1]),(6,[.001,.001,1]))}
save({'format_version':'1.8.0','animations':{
    'animation.grimoire.watch':dict(loop=True,animation_length=6,bones=watch)
}},'animations','.animation.json')
