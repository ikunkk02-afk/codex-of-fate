package shouyun.codex.of.fate.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import shouyun.codex.of.fate.Rewind;
import shouyun.codex.of.fate.StarfallPath;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** The camera follows one of the actual stones, then climbs out of the last
 * open column. All offsets are relative to the impact or the caster. */
final class RewindCamera {
	private static float ramp(float a,float b,float t) { return Math.clamp((t-a)/(b-a),0,1); }

	private static Vec3 orbit(RewindScene s,double radius,double azimuth,double height) {
		return StarfallPath.local(s.focus,s.forward,radius*Math.sin(azimuth),height,radius*Math.cos(azimuth));
	}

	private static Vec3 clear(Minecraft mc,Vec3 p, double fallback) {
		int y = MeteorCamera.surface(mc,p);
		double min = y == Integer.MIN_VALUE ? fallback : y+4;
		return p.y < min ? p.add(0,min-p.y,0) : p;
	}

	static RiteCamera.Shot shot(Camera camera,float partial,RewindScene s) {
		var mc = Minecraft.getInstance();
		var guide = s.guide;
		float t = s.time(partial);
		float motion = mc.options.hideLightningFlash().get() ? 0 : mc.options.screenEffectScale().get().floatValue();
		Vec3 eye, aim;
		float bank=0, fov;
		boolean actor = true;
		if (!s.crater || t < RewindScene.CUT) {
			// Sweep from the open book to a high view of the dial under the caster.
			Vec3 p = mc.player.getPosition(partial);
			float u = ease(0,s.crater ? 54 : 79,t);
			float w = ease(0,12,t)*(s.crater ? 1 : 1-ease(68,RewindScene.LOCAL_END,t));
			double radius = s.crater ? 2.75+3*u : 2.5+2*u;
			double a = s.crater ? 1.05-1.73*u : -.75+1.18*u;
			var head = p.add(0,1.54,0);
			var boom = StarfallPath.local(p,s.forward,radius*Math.sin(a),
					s.crater ? 2.1+8.6*u : 2.0+2.2*u,radius*Math.cos(a));
			var hit = mc.level.clip(new ClipContext(head,boom,ClipContext.Block.VISUAL,ClipContext.Fluid.ANY,mc.player));
			if (hit.getType()!=HitResult.Type.MISS)
				boom = head.add(boom.subtract(head).normalize().scale(Math.max(.01,head.distanceTo(hit.getLocation())-.38)));
			eye = camera.getPosition().lerp(boom,w);
			actor = eye.distanceToSqr(head)>1.6;
			Vec3 target = s.crater ? p.add(0,1.25-u,0).add(s.forward.scale(.6*(1-u))) : s.focus;
			if (!actor && s.crater && w>.9) target = head.add(s.forward);
			var d = target.subtract(eye);
			float yaw = camera.getYRot()+w*Mth.wrapDegrees((float)Math.toDegrees(Math.atan2(-d.x,d.z))-camera.getYRot());
			float pitch = Mth.lerp(w,camera.getXRot(),(float)Math.toDegrees(Math.atan2(-d.y,Math.max(.05,d.horizontalDistance()))));
			guide.bank = motion*w*Mth.sin(u*Mth.PI)*-3;
			guide.angle = Mth.lerp(w,mc.options.fov().get()*.82f,s.crater ? 46+9*u : 60-10*u);
			return new RiteCamera.Shot(eye,yaw,pitch,actor);
		}
		if (t < 106) {
			float u = ramp(52,106,t);
			eye = orbit(s,53+46*u,-.96+.91*u,225-120*u*u);
			aim = s.focus.add(0,18-9*u,0);
			bank = -5+6*u;
			fov = 61+8*u;
		} else if (t < 154 && s.stones.hero != null) {
			// Match the rotation of a tumbling cluster, then brake before it locks into place.
			float u = ramp(106,154,t);
			Vec3 rock = s.focus.add(s.stones.hero.position(t));
			Vec3 radial = rock.subtract(s.focus).multiply(1,0,1).normalize();
			double a = 1.25-1.68*u, radius = 20-7*Math.sin(Math.PI*u)+11*u*u;
			eye = rock.add(radial.yRot((float)a).scale(radius)).add(0,4+13*u*u,0);
			aim = rock.subtract(radial.scale(3+7*u*u)).add(0,-1.8,0);
			fov = 50+19*u;
			bank = 7-14*u;
		} else if (t < 154) {
			float u = ramp(106,154,t);
			eye = orbit(s,96-45*u,.19+u,84-40*u);
			aim = s.focus.add(0,16,0);
			fov = 69;
		} else if (t < 205) {
			// A reverse plunge. A protected or missing centre is a high orbit instead.
			if (Double.isNaN(s.floor)) {
				int bottom = MeteorCamera.surface(mc,s.focus);
				s.floor = bottom == Integer.MIN_VALUE ? s.focus.y : bottom;
			}
			float u = ramp(154,205,t);
			double depth = Math.max(0,s.focus.y-s.floor);
			if (depth>38) {
				eye = orbit(s,11-5*u,1.2+u*1.38,10-depth+(depth+26)*u*u);
				aim = orbit(s,23+12*u,3.64+1.14*u,2-depth*.49*(1-u)+42*u);
			} else {
				eye = orbit(s,45,1.2+u,72);
				aim = s.focus;
			}
			bank = -8*Mth.sin(u*Mth.PI);
			fov = 64+14*ease(0,.74f,u);
		} else if (t < Rewind.LAST) {
			float u = ramp(205,Rewind.LAST,t);
			double spin = 2.0+1.27*u;
			eye = orbit(s,78-57*u,spin,113+33*ease(0,.66f,u));
			aim = s.focus.add(0,-13*(1-u),0);
			fov = 70-27*ease(0,.98f,u);
			bank = 6*Mth.sin(u*Mth.PI);
		} else {
			// Let the restored landscape hold in sunlight before relinquishing the view.
			float u = ramp(Rewind.LAST,Rewind.LAST+Rewind.REVEAL,t);
			float pull = 1-(1-u)*(1-u)*(1-u);
			eye = orbit(s,21+63*pull,3.27+.51*u,146+81*pull);
			aim = s.focus;
			bank = -2.2f*Mth.sin(u*Mth.PI);
			fov = 43+14*pull;
		}
		eye = clear(mc,eye,s.focus.y+42);
		Vec3 d = aim.subtract(eye);
		float yaw = (float)Math.toDegrees(Math.atan2(-d.x,d.z));
		float pitch = (float)Math.toDegrees(Math.atan2(-d.y,Math.max(.01,d.horizontalDistance())));
		guide.angle = fov;
		guide.bank = motion*bank;
		return new RiteCamera.Shot(eye,yaw,pitch,actor);
	}

	static void frame(GuiGraphics gui,float partial) {
		var s = RewindScene.current;
		if (s == null || s.guide == null) return;
		float t=s.time(partial);
		int w=gui.guiWidth(),h=gui.guiHeight();
		float end = s.crater ? Rewind.LAST+Rewind.REVEAL : RewindScene.LOCAL_END;
		float fade = ease(end-9,end,t);
		int bar = Math.round(Math.clamp((h-w*.45f)*.5f,0,h*.12f)*ease(0,10,t)*(1-fade));
		if (bar>0) {
			gui.fill(0,0,w,bar,0xff02060b);
			gui.fill(0,h-bar,w,h,0xff02060b);
		}
		if (s.crater && fade>0) gui.fill(0,0,w,h,Math.round(255*fade)<<24 | 0x04141b);
	}
}
