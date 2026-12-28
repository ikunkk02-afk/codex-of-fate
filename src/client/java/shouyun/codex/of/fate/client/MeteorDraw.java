package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import shouyun.codex.of.fate.StarfallPath;

import static shouyun.codex.of.fate.client.RiteScene.ease;
import static shouyun.codex.of.fate.client.RiteWeather.noise;

/** The smaller, parallax-rich pieces of the spell. All fragments are render only. */
final class MeteorDraw {
	private final VertexConsumer out;

	private MeteorDraw(VertexConsumer out) {
		this.out = out;
	}

	static void summon(WorldRenderContext ctx, VertexConsumer out, MeteorEffects.Fall event, float t, float partial) {
		var draw = new MeteorDraw(out);
		var player = ctx.world().getEntity(event.owner);
		float fade = ease(0, 18, t)*(1-ease(119, 135, t));
		if (player != null && fade > 0) {
			var base = player.getPosition(partial).subtract(event.target);
			for (int i = 0; i < 3; ++i) {
				float r = (2.3f+i*1.24f)*(.65f+.35f*fade);
				float angle = (i==1 ? .027f : -.019f)*t;
				draw.seal(base.add(0, .065+.23*i*fade, 0), r, angle, fade, i);
			}
			for (int i = 0; i < 51; ++i) {
				float u = (t*.012f+noise(45+i))%1;
				float angle = i*2.4f+t*.027f;
				float r = 2.8f+1.55f*noise(i+13);
				float size = (.04f+noise(i+27)*.15f)*fade*Mth.sin(u*Mth.PI);
				var p = base.add(Mth.cos(angle)*r, u*(3+3*noise(i+20)), Mth.sin(angle)*r);
				draw.shard(p, size, angle, i%3 == 0);
			}
		}
		var eye = ctx.camera().getPosition().subtract(event.target);
		if (player != null && t < 65) {
			Vec3 p = player.getPosition(partial).subtract(event.target)
					.add(event.forward.scale(.52)).add(0, 1.3 + MeteorEffects.levitation(player, partial), 0);
			float rise = ease(10, 45, t);
			for (int i=0; i<103; i++) {
				float u = rise-i*.005f;
				if (u<0) break;
				float a = u*11+t*.13f;
				Vec3 next = p.add(Mth.cos(a)*u*.87, 7*u, Mth.sin(a)*u*.87);
				draw.streak(eye, next, next.add(0,.06,0), .025*(1-ease(41,63,t)), 0xfffffed2, 0xffff8c11);
			}
		}
		if (t < 82) return;
		int count = switch (Minecraft.getInstance().options.particles().get()) {
			case ALL -> 170;
			case DECREASED -> 94;
			case MINIMAL -> 32;
		};
		for (int i=0; i<7; i++) {
			float born = StarfallPath.start(i);
			if (t < born + 9 || t >= StarfallPath.hit(i)) continue;
			float radius = StarfallPath.radius(i);
			float burn = ease(born + 9, born + 37, t);
			int n = i == 0 ? count : count / 6;
			for (int k=0; k<n; k++) {
				int seed = k*31 + Long.hashCode(event.start) + i*107;
				float u = (noise(seed+1)+t*(.019f+.018f*noise(seed+3)))%1;
				float a = k*2.4f+u*.29f;
				float age = u*22;
				Vec3 origin = StarfallPath.position(event.target,event.forward,event.sites,i,t-age).subtract(event.target);
				float r = radius*(.92f+.22f*u+.22f*noise(seed+2));
				float size = burn*Mth.sin(u*Mth.PI)*(.09f+.53f*noise(seed+4))*(i==0?1:.54f);
				Vec3 p = origin.add(Mth.cos(a)*r, radius*(u-.3)-.03*age*age, Mth.sin(a)*r);
				Vec3 tail = p.add(0,1+u*3,0).subtract(event.forward.scale(.18+u*2));
				draw.streak(eye,p,tail,size*.45,k%4==0?0xffffef8e:0xffff6923,0x00ff2505);
				if (k%8==0) draw.shard(p,size,a+t*.11f,true);
			}
		}
	}

	private void vertex(Vec3 p, int color) {
		out.addVertex((float)p.x,(float)p.y,(float)p.z).setColor(color);
	}

	private void streak(Vec3 eye, Vec3 a, Vec3 b, double width, int head, int tail) {
		if (width < .004) return;
		Vec3 side = b.subtract(a).cross(eye.subtract(a)).normalize().scale(width);
		vertex(a.subtract(side),head); vertex(a.add(side),head);
		vertex(b.add(side),tail); vertex(b.subtract(side),tail);
	}

	private void shard(Vec3 p, float s, float angle, boolean hot) {
		Vec3 top = p.add(s*.31, s*1.19, 0), bottom = p.add(0,-s,-.24*s);
		Vec3 last = p.add(s*Mth.cos(angle),0,s*Mth.sin(angle));
		for (int k=1; k<=5; k++) {
			float a = angle+k*Mth.TWO_PI/5;
			Vec3 next = p.add(s*Mth.cos(a),0,s*Mth.sin(a));
			int tint = k%2 == 0 ? 0xff473139 : 0xff241d2a;
			vertex(top,hot ? 0xffffa83c : 0xff7b6263);
			vertex(last,tint); vertex(bottom,hot ? 0xffbf3911 : 0xff3c2e2f); vertex(next,tint);
			last=next;
		}
	}

	private static Vec3 polar(Vec3 base, float r, float a) {
		return base.add(r*Mth.cos(a), 0, r*Mth.sin(a));
	}

	private void seal(Vec3 base, float radius, float angle, float fade, int layer) {
		int light = (int)(241*fade)<<24 | (layer==1 ? 0xffce68 : 0xff5826);
		int gold = (int)(230*fade)<<24 | 0xffdc85;
		for (int i=0; i<120; i++) {
			float a=angle+Mth.TWO_PI*i/120, b=a+Mth.TWO_PI/120;
			float r=radius-(i%5==0 ? .24f : .052f);
			vertex(polar(base,r,a),light); vertex(polar(base,radius,a),gold);
			vertex(polar(base,radius,b),gold); vertex(polar(base,r,b),light);
			if (i%10 != 0) continue;
			vertex(polar(base,radius+.02f,a),light); vertex(polar(base,radius+.16f,a-.023f),gold);
			vertex(polar(base,radius+.39f,a),gold); vertex(polar(base,radius+.16f,a+.023f),gold);
			float c=a+Mth.TWO_PI/3;
			vertex(polar(base,radius-.39f,a),light); vertex(polar(base,radius-.44f,a),gold);
			vertex(polar(base,radius-.44f,c),gold); vertex(polar(base,radius-.39f,c),light);
		}
	}
}
