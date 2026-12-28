package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import static shouyun.codex.of.fate.client.JudgmentEffects.ease;

/** A falling sword in the seal's local coordinates. The point is y=0 and the pommel y=1. */
final class JudgmentBlade {
	static final int END = 17;
	private final BufferBuilder out;
	private final float x, y, z, age, height, drop;
	private final float sideX, sideZ;

	JudgmentBlade(BufferBuilder out, float x, float y, float z, float radius, float top, float bearing, float age) {
		this.out = out;
		this.x = x;
		this.y = y;
		this.z = z;
		this.age = age;
		this.height = top*.89f;
		float fall = Math.clamp(age/4.1f, 0f, 1f);
		// Accelerate into the ground, rebound slightly, then hold through the return to colour.
		drop = .78f*(1-fall*fall)-.067f*ease(3.6f,4.1f,age)+.057f*ease(4.1f,5.6f,age);
		float angle = bearing+.16f+.72f*(1-fall);
		sideX = radius*(float)Math.cos(angle);
		sideZ = radius*(float)Math.sin(angle);
	}

	void draw(boolean solid) {
		if (solid) {
			// Point, long fuller and shoulders. Give the two bevels different values
			// so the cutting edge stays legible against the blood sky.
			section(0, 0, .17f, .125f, false);
			section(.17f, .125f, .51f, .158f, false);
			section(.51f, .158f, .59f, .096f, false);
			section(.59f, .096f, .65f, .12f, true);
			section(.64f, .064f, .86f, .046f, true);
			section(.86f, .046f, .91f, .096f, true);
			section(.91f, .096f, 1, 0, true);
			for (int side = -1; side <= 1; side += 2) {
				wing(0, .635f, .057f, side*.29f, .598f, .046f);
				wing(side*.29f, .598f, .046f, side*.57f, .646f, .026f);
				wing(side*.57f, .646f, .026f, side*.78f, .724f, 0);
				wing(side*.24f, .613f, .026f, side*.43f, .539f, 0);
			}
			// Raised lozenge over the guard, with a dark vertical pupil on both faces.
			gem(.634f,.175f,.093f,.125f,.96f);
			gem(.634f,.143f,.072f,.132f,.28f);
			gem(.634f,.058f,.053f,.139f,.03f);
			gem(.634f,.016f,.037f,.146f,1);
			gem(.464f,.027f,.079f,.102f,.86f);
			gem(.342f,.041f,.038f,.101f,.74f);
			gem(.342f,.020f,.021f,.104f,.13f);
			gem(.226f,.016f,.063f,.093f,.78f);
		} else {
			halo();
			sweep(1, age-1.1f);
			sweep(-1, age-3.2f);
		}
	}

	// UV bands select metal, the cutting trail, or the halo in judgment_seal.fsh.
	private void vertex(float u, float v, float depth, float s, float t) {
		out.addVertex(x+sideX*u+sideZ*depth, y+height*v, z+sideZ*u-sideX*depth).setUv(s,t);
	}

	private void metal(float u, float v, float depth, float heat) {
		vertex(u, v+drop, depth, 20+heat, v);
	}

	private void section(float y0, float w0, float y1, float w1, boolean gold) {
		for (int face = -1; face <= 1; face += 2) {
			for (int side = -1; side <= 1; side += 2) {
				float bevel = gold ? .63f : side > 0 ? .38f : .18f;
				float ridge = gold ? .12f : .05f;
				metal(0,y0,face*w0*.62f,ridge);
				metal(side*w0*.72f,y0,face*w0*.29f,bevel);
				metal(side*w1*.72f,y1,face*w1*.29f,bevel);
				metal(0,y1,face*w1*.62f,ridge);
				metal(side*w0*.72f,y0,face*w0*.29f,.54f);
				metal(side*w0,y0,0,1);
				metal(side*w1,y1,0,1);
				metal(side*w1*.72f,y1,face*w1*.29f,.54f);
			}
		}
	}

	private void wing(float u0, float v0, float h0, float u1, float v1, float h1) {
		for (int face = -1; face <= 1; face += 2) {
			for (int side = -1; side <= 1; side += 2) {
				float edge = side == 1 ? .94f : .39f;
				metal(u0,v0+side*h0,0,edge);
				metal(u1,v1+side*h1,0,edge);
				metal(u1,v1,h1*face*1.8f,.23f);
				metal(u0,v0,h0*face*1.8f,.23f);
			}
		}
	}

	private void gem(float v, float w, float h, float d, float heat) {
		for (int face = -1; face <= 1; face += 2) {
			metal(-w,v,d*face,heat);
			metal(0,v+h,d*face,heat);
			metal(w,v,d*face,heat);
			metal(0,v-h,d*face,heat);
		}
	}

	private void halo() {
		vertex(-1,drop,0,27,0);
		vertex(-1,drop+1.1f,0,27,1.1f);
		vertex(1,drop+1.1f,0,29,1.1f);
		vertex(1,drop,0,29,0);
	}

	// Two offset cuts wrap around the target. The edge advances before its tail
	// catches up, keeping the opening and closing positions continuous.
	private void sweep(int side, float time) {
		if (time <= 0 || time >= 9.5f) return;
		float head = ease(0,3.3f,time), tail = ease(5,9.5f,time);
		for (int i = 0; i < 24; i++) {
			float a = i/24f, b = (i+1)/24f;
			edge(side,tail,head,a,-1);
			edge(side,tail,head,a,1);
			edge(side,tail,head,b,1);
			edge(side,tail,head,b,-1);
		}
	}

	private void edge(int side, float tail, float head, float along, int across) {
		float t = tail+(head-tail)*along;
		float arc = 4*t*(1-t);
		float w = across*.055f*(head-tail)*4*along*(1-along);
		float u = side*((2*t-1)*1.38f+w*1.95f);
		float v = .025f+.53f*(1-t)+(.052f+side*.017f)*arc+w;
		vertex(u,v,.85f*arc-.19f,24+across,along);
	}
}
