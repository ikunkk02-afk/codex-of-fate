const float TAU = 6.2831853;
const vec3 ICE = vec3(.24,.83,1.);
const vec3 GOLD = vec3(1.,.57,.22);
const vec3 IRIS = vec3(.42,.23,1.);

float hash(vec2 p) {
    vec3 q = fract(p.xyx * vec3(.1031,.1030,.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.x+q.y)*q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),
               mix(hash(i+vec2(0,1)),hash(i+1.),f.x),f.y);
}

float dust(vec2 p, float cells, float size) {
    p.x *= cells;
    vec2 i = floor(p), d = fract(p);
    i.x = mod(i.x,cells);
    d -= .18 + .64*vec2(hash(i+3.45),hash(i-9.3));
    return smoothstep(.57,1.,hash(i))*exp(-dot(d,d)*size);
}
