package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import shouyun.codex.of.fate.Meteor;

import static shouyun.codex.of.fate.client.RiteScene.ease;
import static shouyun.codex.of.fate.client.RiteWeather.noise;

/** Analytic trajectories, in blocks and ticks relative to contact. No client entities,
 *  terrain edits or per-frame particle spawns. A late observer sees the same explosion. */
final class MeteorImpact {
	private final VertexConsumer out;
	private final ClientLevel world;
	private final Vec3 origin, eye, left, up;
	private final float t, power;
	private final int seed, detail;

	static void render(VertexConsumer out, float t, long seed, float motion, Vec3 target,
			boolean meshPlume) {
		if (t < 0 || t >= Meteor.END-Meteor.IMPACT) return;
		var fx = new MeteorImpact(out, t, seed, motion, target);
		fx.scorch();
		fx.wave(t/Meteor.WAVE_TICKS, (float)Meteor.shockRadius(t), 1);
		float u=(t-5)/35;
		fx.wave(u, 4+39*u*(1.76f-.76f*u), .55f);
		if (meshPlume) fx.plume();
		fx.ejecta();
		fx.embers();
	}

	private MeteorImpact(VertexConsumer out, float t, long seed, float motion, Vec3 target) {
		var mc = Minecraft.getInstance();
		var camera = mc.gameRenderer.getMainCamera();
		this.out = out;
		this.t = t;
		this.seed = Long.hashCode(seed);
		power = .52f + .48f * motion;
		world = mc.level;
		origin = target;
		eye = camera.getPosition().subtract(target);
		left = new Vec3(camera.getLeftVector());
		up = new Vec3(camera.getUpVector());
		detail = eye.lengthSqr() > 235*235 ? 1 : switch (mc.options.particles().get()) {
			case ALL -> 3;
			case DECREASED -> 2;
			case MINIMAL -> 1;
		};
	}

	private static int tint(int rgb, float a) {
		return rgb | (int)(255*Math.clamp(a, 0, 1)) << 24;
	}

	private void vertex(double x, double y, double z, int color) {
		out.addVertex((float)x, (float)y, (float)z).setColor(color);
	}

	private void vertex(Vec3 p, int color) {
		vertex(p.x, p.y, p.z, color);
	}

	private float ground(double x, double z) {
		// This heightmap is synchronized to clients and matches server targeting.
		int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING,
				Mth.floor(origin.x + x), Mth.floor(origin.z + z));
		return (float)(y - origin.y);
	}

	// Two shells of compressed air. A bright leading lip rolls out along the
	// terrain, then folds up and back into an increasingly thin wall of dust.
	private void wave(float u, float radius, float strength) {
		if (u < 0 || u >= 1) return;
		float opacity = power*strength*(1-ease(.51f,1,u));
		int edge = tint(0xfff9cc, opacity), red = tint(0xff6325, .49f*opacity);
		Vec3 a = null, b = null, c = null, d = null;
		int segments = 64+24*detail;
		for (int i=0; i<=segments; i++) {
			float angle = Mth.TWO_PI*(i%segments)/segments;
			double x = Mth.cos(angle), z = Mth.sin(angle);
			float y = Math.clamp(ground(radius*x, radius*z), -8, 8);
			float h = strength*(4+6*noise(seed+i%segments))*u*(2-u);
			var foot = new Vec3(x*radius, y-.8, z*radius);
			var lip = new Vec3(x*radius, y+1+h*.12, z*radius);
			var crest = new Vec3(x*(radius-1), y+1.32+h*.15, z*(radius-1));
			var mist = new Vec3(x*(radius-h), y+2+h, z*(radius-h));
			if (i>0) {
				vertex(a,0xff4d14); vertex(b,red); vertex(lip,red); vertex(foot,0xff4d14);
				vertex(b,edge); vertex(c,edge); vertex(crest,edge); vertex(lip,edge);
				vertex(c,red); vertex(d,0xffce9b); vertex(mist,0xffce9b); vertex(crest,red);
			}
			a=foot; b=lip; c=crest; d=mist;
		}
	}

	// A fixed mesh shared by all the convection cells. Animate temperature across
	// its surface, not the topology, so the fire cools to soot without popping.
	private static final float A=.5257311f, B=.8506508f;
	private static final float[][] NORMAL = {
			{-A,B,0},{A,B,0},{-A,-B,0},{A,-B,0},{0,-A,B},{0,A,B},
			{0,-A,-B},{0,A,-B},{B,0,-A},{B,0,A},{-B,0,-A},{-B,0,A}
	};
	private static final int[] FACES = {
			0,11,5, 0,5,1, 0,1,7, 0,7,10, 0,10,11, 1,5,9, 5,11,4, 11,10,2, 10,7,6, 7,1,8,
			3,9,4, 3,4,2, 3,2,6, 3,6,8, 3,8,9, 4,9,5, 2,4,11, 6,2,10, 8,6,7, 9,8,1
	};
	private static final int[] HEAT = {
			0x211c25,0x413742,0x65504e,0x9a4a31,0xe04419,0xff7316,0xffbd3c,0xffec94,0xfffbde
	};
	private final float[] px = new float[12], py = new float[12], pz = new float[12];
	private final int[] color = new int[12];

	private void puff(int id, float x, float y, float z, float r, float h, float hot, float alpha) {
		if (r < .06f || alpha < .01f) return;
		float dist = (float)eye.distanceToSqr(x,y,z);
		alpha *= .18f+.82f*ease(0, 3*r*r, dist);
		float spin = noise(id+17)*Mth.TWO_PI + t*(r<1.5f?.15f:.011f);
		float s = Mth.sin(spin), c = Mth.cos(spin);
		for (int i=0; i<12; i++) {
			float[] n = NORMAL[i];
			float dx = n[0]*c-n[2]*s, dz = n[2]*c+n[0]*s;
			float turbulence = noise(id*17+i);
			float l = .79f+.37f*turbulence;
			px[i]=x+r*l*dx; py[i]=y+h*l*n[1]; pz[i]=z+r*l*dz;
			// Cool ash is skylit. Hot cells radiate from the lower, inner face.
			float flame = hot*(.94f-.26f*n[1]+.29f*Mth.sin(t*.12f+spin+5*turbulence));
			float shade = .11f+.065f*n[1]-.051f*dx+.105f*(turbulence-.5f);
			float v = Math.clamp((shade+flame)*8,0,7.999f);
			int k = (int)v;
			color[i]=tint(mix(HEAT[k],HEAT[k+1],v-k),alpha);
		}
		for (int i=0; i<FACES.length; i+=3) {
			for (int j=0; j<4; j++) {
				int k = FACES[i+Math.min(2,j)];
				vertex(px[k],py[k],pz[k],color[k]);
			}
		}
	}

	private static int mix(int a, int b, float u) {
		int w=(int)(256*u);
		int rb=((a&0xff00ff)*(256-w)+(b&0xff00ff)*w) >>> 8;
		int g=((a&0xff00)*(256-w)+(b&0xff00)*w) >>> 8;
		return (rb&0xff00ff)|(g&0xff00);
	}

	private void plume() {
		float growth=1-(float)Math.exp(-t*.19);
		float lift=19+112*(1-(float)Math.exp(-t*.023))+.18f*t;
		float heat=power*(1-ease(5,78,t));
		float fade=1-ease(48,92,t);
		if (fade<=0) return;
		float drift=.0054f*t*t;
		// The first fireball expands from the meteor's footprint. The vortex
		// carries its surface up the axis, over the crown and down the outside.
		puff(seed,drift,lift,0,17+12*growth,18+6*growth,1.15f*heat,.88f*fade);
		for (int i=0; i<22+detail*17; i++) {
			int id = seed+i*43+1;
			float a=i*2.39996f, f=noise(id);
			float curl=f*4.3f-1.28f+t*.018f;
			float r=(14+17*growth+12*Mth.sin(curl))*(.5f+.5f*growth)+.19f*t;
			float y=lift+13*Mth.cos(curl)+11*(noise(id+1)-.5f);
			float size=(6+10*noise(id+2))*(.4f+.6f*growth);
			float temp=heat*(.23f+.7f*noise(id+3)-.1f*Mth.cos(curl));
			float life=fade*(1-ease(40+24*f,86,t));
			puff(id,drift+r*Mth.cos(a),y,r*Mth.sin(a),size,size*.89f,temp,.83f*life);
			// Small pockets of cooler material roll around the outer skin.
			if (detail>1 && i%3!=0) {
				float reach=r+size*.85f;
				float lobe=size*(.34f+.28f*noise(id+4));
				puff(id+7,drift+reach*Mth.cos(a),y+lobe*Mth.sin(t*.06f+i),reach*Mth.sin(a),
						lobe,lobe,temp*.73f,.68f*life);
			}
		}
		// A tapering column of rising secondary detonations feeds the cap.
		for (int i=0; i<42; i++) {
			int id=seed+i*29+89;
			float f=(i+noise(id))/42, a=i*2.4f+t*.009f;
			float life=fade*(1-ease(29+26*f,62+26*f,t));
			float r=(4+11*(1-f)*(1-f)+5*noise(id+1))*growth;
			float size=(6+7*noise(id+2))*growth;
			float y=f*lift+3*Mth.sin(a+t*.06f);
			float temp=power*(.53f+.43f*noise(id+3))*(1-ease(4+19*f,59+42*f,t));
			puff(id,drift*f*f+r*Mth.cos(a),y,r*Mth.sin(a),size,1.45f*size,temp,.82f*life);
		}
		// A separate low rolling dust front trails the shock. Leave breaks in
		// the skirt so the caster can still see the incandescent stem at ground level.
		if (t<90) for (int i=0; i<32+detail*8; i++) {
			int id=seed+i*37+93;
			float a=i*2.4f, f=noise(id);
			float r=12+(78+21*f)*(1-(float)Math.exp(-t*.049));
			float size=(6+9*noise(id+1))*growth;
			float x=r*Mth.cos(a), z=r*Mth.sin(a);
			float y=Math.clamp(ground(x,z),-8,8)+.035f*t+size*.21f;
			puff(id,x,y,z,size,size*(.45f+.52f*f),heat*(.27f+.32f*f),.49f*(1-ease(18,55+35*f,t)));
		}
	}

	// A slash with a hot leading edge. Its plane follows the camera,
	// but the two endpoints follow the actual three-dimensional flight path.
	private void streak(Vec3 start, Vec3 end, double width, int tail, int head) {
		var side = end.subtract(start).cross(eye.subtract(start)).normalize().scale(width);
		vertex(start.subtract(side),tail); vertex(start.add(side),tail);
		vertex(end.add(side),head); vertex(end.subtract(side),head);
	}

	private void ejecta() {
		if (t>108) return;
		// Fast incandescent jets lead the slower boulders. Drag quickly
		// unravels each jet, leaving a spray of smaller descending fragments.
		if (t<38) for (int i=0; i<32; i++) {
			int id=seed+179*i+17;
			float u=t/(21+17*noise(id));
			if (u>=1) continue;
			float a=i*2.39996f, x=Mth.cos(a), z=Mth.sin(a);
			float f=u*(2-u), r=15+f*(44+59*noise(id+1));
			float h=2+f*(23+74*noise(id+2))-14*u*u;
			var tip=new Vec3(x*r,h,z*r);
			var root=new Vec3(x*15,1,z*15).lerp(tip,u*u);
			var side=tip.subtract(root).cross(eye.subtract(root)).normalize();
			float alpha=power*ease(0,.16f,u)*(1-ease(.35f,1,u));
			for (int j=0; j<2; j++) {
				var w=side.scale((j==0?3.4:.89)*(1+noise(id+3))*(1-u));
				int base=tint(j==0?0xff5317:0xfff098,alpha*(j==0?.64f:1));
				int end=tint(j==0?0xff7726:0xffe77a,.38f*alpha);
				var point = j==0 ? root : root.lerp(eye,.004);
				var apex = j==0 ? tip : tip.lerp(eye,.004);
				vertex(point.subtract(w),base); vertex(point.add(w),base);
				vertex(apex,end); vertex(apex,end);
			}
		}
		for (int i=0; i<80+detail*51; i++) {
			int id=seed+791+i*19;
			float age=t-8*noise(id);
			if (age<0) continue;
			// Break each jet into a family of fragments with a shared direction
			// and different ballistic arcs, leaving open sky between the sprays.
			float a=(i%32)*2.39996f+(noise(id+1)-.5f)*.15f;
			boolean chunk=(i+i/32)%4==0;
			float life=(chunk?60:35)+40*noise(id+2);
			float reach=57+86*noise(id+3);
			// Drag is strongest on the outward leg. Send the debris past the
			// rolling cap before letting it rain down around the crater lip.
			float speed=reach/life;
			float launch=13+12*noise(id+4);
			float u=age/life;
			if (u>=1) continue;
			float x=Mth.cos(a), z=Mth.sin(a), r=launch+speed*age*(1.64f-.64f*u);
			float h=1+.055f*age*(life-age);
			if (u>.5f && h<ground(x*r,z*r)) continue;
			float opacity=power*(1-ease(.78f,1,u));
			float size=(chunk?.53f+1.57f*noise(id+5):.12f+.27f*noise(id+5));
			var head=new Vec3(x*r,h,z*r);
			if (head.distanceToSqr(eye)<1) continue;
			if (chunk) {
				// The fastest stones punch out of the fireball with a crust of
				// black basalt. Exposed faces cool from orange to charcoal.
				puff(id,x*r,h,z*r,size,size*.77f,.42f*(1-ease(0,.6f,u)),opacity);
			}
			// Sample successive points on the same parabola. Long tails bend
			// through the apex instead of flipping direction at the top.
			float trail=.065f+.16f*(1-u);
			int count=chunk?6:3;
			var prev=head;
			for (int j=1; j<=count; j++) {
				float f=(float)j/count, at=Math.max(0,age-f*trail*life);
				float rr=launch+speed*at*(1.64f-.64f*at/life);
				var back=new Vec3(x*rr,1+.055f*at*(life-at),z*rr);
				int color=chunk?0xff5321:0xff9827;
				float w=size*(chunk?.51f:1)*(1-.68f*f);
				float light=opacity*(chunk?.74f:.97f)*(1-ease(.43f,.79f,u));
				if (chunk && j%2==0 && u<.73f && at>1) {
					float radius=size*(.7f+1.28f*f);
					float haze=(1-ease(.34f,.73f,u))*(1-.66f*f);
					puff(id+j,x*rr,(float)back.y,z*rr,radius,radius*1.09f,.26f*(1-f),.51f*haze);
				}
				streak(back,prev,w*2.6,tint(0xff4610,.24f*light*(1-f)),
						tint(0xff751a,.24f*light*(1-f+1f/count)));
				streak(back.lerp(eye,.004),prev.lerp(eye,.004),w,tint(color,light*(1-f)),
						tint(j==1?0xfff39a:color,light*(1-f+1f/count)));
				if (at==0) break;
				prev=back;
			}
		}
	}

	private void embers() {
		float fall=ease(26,99,t);
		float fade=ease(2,19,t)*(1-ease(158,220,t));
		if (fade<=0) return;
		// A real excavation continues far below the old surface. Use the
		// measured depth so motes stream past the lens on the dive, with no
		// underground fountain at protected sites or in visual-only casts.
		var center=world.getChunkSource().getChunkNow(Mth.floor(origin.x)>>4,Mth.floor(origin.z)>>4);
		float depth=t>74 && center!=null ? Math.max(0,-ground(0,0)) : 0;
		float draft=ease(74,111,t)*ease(20,60,depth);
		for (int i=0; i<74+92*detail; i++) {
			int id=seed+8017+i*19;
			float f=noise(id);
			float age=(f+t/(63+65*noise(id+1)))%1;
			float a=i*2.39996f+age*.87f;
			float r=5+53*noise(id+2)+7*age;
			float x=r*Mth.cos(a), z=r*Mth.sin(a);
			float y=2+age*(1-age)*62+fall*(1-age)*31;
			if (draft>0 && i%4!=0) {
				float floor=depth*(1-ease(18,72,r));
				y=Mth.lerp(draft,y,3-floor*(1-age)+age*25);
			}
			float alpha=fade*ease(0,.1f,age)*(1-ease(.84f,1,age));
			float s=(.105f+.23f*noise(id+3))*(1-.56f*fall);
			var p=new Vec3(x,y,z);
			float distance=(float)p.distanceToSqr(eye);
			if (distance<1) continue;
			alpha*=ease(1,28,distance);
			float spin=t*(.03f+.07f*f)+a;
			var side=left.scale(Mth.cos(spin)*s).add(up.scale(Mth.sin(spin)*s));
			var tip=up.scale(Mth.cos(spin)*s*1.73).subtract(left.scale(Mth.sin(spin)*s*1.73));
			int color=tint(f<.46f*fall?0x53474a:i%3==0?0xff6e21:0xffda63,alpha);
			if (f>.46f*fall) {
				int glow=tint(0xff6821,.19f*alpha);
				vertex(p.add(side.scale(2.4)),glow); vertex(p.add(tip.scale(2.4)),glow);
				vertex(p.subtract(side.scale(2.4)),glow); vertex(p.subtract(tip.scale(2.4)),glow);
			}
			vertex(p.add(side),color); vertex(p.add(tip),color);
			vertex(p.subtract(side),color); vertex(p.subtract(tip),color);
		}
	}

	// Project onto the actual current block tops, including a crater that is
	// still being excavated. Neither the ash nor the seams place fluid or fire.
	private void scorch() {
		float fade=1-ease(147,220,t);
		float radius=4+13*ease(0,12,t);
		if (eye.lengthSqr()<150*150) {
			int extent=Mth.ceil(radius);
			double ox=Mth.floor(origin.x)-origin.x, oz=Mth.floor(origin.z)-origin.z;
			for (int i=-extent; i<=extent; i++) for (int j=-extent; j<=extent; j++) {
				int id=seed+i*53+j;
				float d=Mth.sqrt(i*i+j*j)/radius;
				float a=(1-ease(.37f,.72f+.28f*noise(id),d))*fade;
				if (a<.03f) continue;
				double x=ox+i, z=oz+j;
				float y=ground(x+.5,z+.5)+.014f;
				if (y<-18 || y>6) continue;
				int col=tint(noise(id+673)<.7f?0x1d1321:0x31161b,a*.81f);
				vertex(x,y,z,col); vertex(x+1,y,z,col);
				vertex(x+1,y,z+1,col); vertex(x,y,z+1,col);
			}
		}
		float heat=power*(1-ease(49,194,t));
		if (heat<=0) return;
		for (int i=0; i<17; i++) {
			int id=seed+i*131;
			float a=i*2.39996f, length=13+17*noise(id);
			float x=0, z=0;
			for (int j=0; j<17; j++) {
				float r=(j+1)*length/17;
				if (r>3+t*2) break;
				float bend=1.48f*(noise(id+j+3)-.5f);
				float nx=r*Mth.cos(a)-bend*Mth.sin(a), nz=r*Mth.sin(a)+bend*Mth.cos(a);
				float strength=(1-r/length)*heat;
				float width=.08f+.36f*strength;
				float y=ground((x+nx)*.5,(z+nz)*.5)+.041f;
				if (y>-18 && y<6) {
					float dx=width*Mth.sin(a), dz=-width*Mth.cos(a);
					int col=tint(0xff5619,strength);
					int core=tint(0xffdb58,strength*(.84f+.16f*Mth.sin(r-t*.12f)));
					for (int side=-1; side<=1; side+=2) {
						vertex(x,y,z,core); vertex(nx,y,nz,core);
						vertex(nx+side*dx,y,nz+side*dz,col); vertex(x+side*dx,y,z+side*dz,col);
						vertex(x+side*dx,y,z+side*dz,col); vertex(nx+side*dx,y,nz+side*dz,col);
						vertex(nx+side*dx*3,y,nz+side*dz*3,0xff2812); vertex(x+side*dx*3,y,z+side*dz*3,0xff2812);
					}
					if (j%4==2 && noise(id+j+32)>.21f) vent(nx,y,nz,id+j,strength);
				}
				x=nx; z=nz;
			}
		}
	}

	private void vent(float x, float y, float z, int id, float intensity) {
		float heat=intensity*ease(11,29,t)*(1-ease(113,175,t));
		if (heat<.04f) return;
		float height=(2.2f+6*noise(id+28))*heat;
		for (int i=0; i<4; i++) {
			float phase=(t*.052f+noise(id+12)+i*.25f)%1;
			float a=phase*4+noise(id+35)*Mth.TWO_PI;
			float r=height*.16f*phase;
			var base=new Vec3(x+r*Mth.cos(a),y+phase*height,z+r*Mth.sin(a));
			var tip=base.add(.15f*Mth.sin(a),height*.42f,.15f*Mth.cos(a));
			float width=.23f*height*(1-phase);
			int col=tint(i%2==0?0xffce41:0xff721e,.81f*heat*(1-phase));
			streak(tip,base,width,0xff321a,col);
		}
	}
}
