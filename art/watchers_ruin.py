"""Build the single-piece, rotatable vanilla-block sanctuary using nbtlib."""
from pathlib import Path
import json, gzip
from nbtlib import Compound, List, Int, String, File

root = Path(__file__).resolve().parents[1]/'src/main/resources/data/codex-of-fate'
def write(kind,obj):
    p = root/'worldgen'/kind/'watchers_ruin.json'
    p.parent.mkdir(parents=True,exist_ok=True)
    p.write_text(json.dumps(obj,indent=2)+'\n',encoding='utf8')
name = 'codex-of-fate:watchers_ruin'
write('structure',dict(type='minecraft:jigsaw',
    biomes=['minecraft:plains','minecraft:sunflower_plains','minecraft:savanna','minecraft:snowy_plains',
            'minecraft:meadow','minecraft:desert','minecraft:taiga','minecraft:birch_forest','minecraft:forest'],
    step='surface_structures', terrain_adaptation='beard_thin', spawn_overrides={},
    start_pool=name,size=1,start_height={'absolute':-2},project_start_to_heightmap='WORLD_SURFACE_WG',
    max_distance_from_center=32,use_expansion_hack=False))
write('structure_set',dict(structures=[dict(structure=name,weight=1)],
    placement=dict(type='minecraft:random_spread',spacing=30,separation=13,salt=76124197)))
write('template_pool',dict(name=name,fallback='minecraft:empty',elements=[dict(weight=1,element=dict(
    element_type='minecraft:single_pool_element',location=name,processors='minecraft:empty',projection='rigid'))]))
blocks={}
def place(x,y,z,block,**props):
    blocks[x+10,y,z+10]=(block,tuple(sorted(props.items())))
stone=['deepslate_tiles','polished_deepslate','cracked_deepslate_tiles','deepslate_bricks']
for x in range(-10,11):
    for z in range(-10,11):
        a,b=sorted((abs(x),abs(z)))
        if a+b>15: continue
        r=x*x+z*z
        place(x,0,z,'deepslate_bricks')
        tile=stone[(x*x+3*x+5*z+2*x*z)%11%4]
        if b in (5,9) or a==b or a==0: tile='polished_blackstone_bricks'
        if 57<=r<=71 or 12<=r<=17: tile='chiseled_polished_blackstone'
        if (a==0 and 2<=b<=8) or (a==b and b in (2,3,4,5)): tile='red_nether_bricks'
        if (a,b) in [(2,2),(0,6),(4,7),(5,5)]:tile='magma_block' if b==7 else 'gilded_blackstone'
        place(x,1,z,tile)
        for y in range(2,10):place(x,y,z,'air')
        if b==10 and a>1:place(x,2,z,'polished_blackstone_brick_slab',type='bottom',waterlogged='false')
        if b==9 and a==5:place(x,2,z,'cracked_deepslate_bricks')
for sx in [-1,1]:
    for sz in [-1,1]:
        for x,z in [(sx*3,sz*8),(sx*8,sz*3)]:
            place(x,2,z,'chiseled_polished_blackstone')
            place(x,3,z,'polished_basalt',axis='y')
            place(x,4,z,'gilded_blackstone')
            place(x,5,z,'crying_obsidian')
            place(x,6,z,'chiseled_polished_blackstone')
            for dx,dz in [(-1,0),(1,0),(0,-1),(0,1)]:
                place(x+dx,2,z+dz,'polished_blackstone_brick_slab',type='bottom',waterlogged='false')
        place(sx*7,2,sz*7,'cracked_deepslate_bricks')
        place(sx,2,sz,'red_candle',candles='3',lit='true',waterlogged='false')
        place(sx,1,sz,'shroomlight')
for x,z in [(1,0),(-1,0),(0,1),(0,-1)]:
    place(x,1,z,'chiseled_polished_blackstone')
place(0,1,0,'crying_obsidian')
place(0,2,0,'lodestone')
palette={}
states=List[Compound]()
entries=List[Compound]()
for pos,key in sorted(blocks.items(),key=lambda p:p[0][1]):
    if key not in palette:
        palette[key]=len(states)
        block,props=key
        state=Compound(Name=String('minecraft:'+block))
        if props:state['Properties']=Compound({k:String(v) for k,v in props})
        states.append(state)
    entries.append(Compound(pos=List[Int](pos),state=Int(palette[key])))
tag=File(dict(DataVersion=Int(3955),size=List[Int]([21,10,21]),palette=states,blocks=entries,entities=List[Compound]()))
(root/'structure').mkdir(parents=True,exist_ok=True)
with (root/'structure/watchers_ruin.nbt').open('wb') as out:
    with gzip.GzipFile(filename='',mode='wb',fileobj=out,mtime=0) as buf:tag.write(buf)
print(len(entries),'blocks,',len(states),'states')
