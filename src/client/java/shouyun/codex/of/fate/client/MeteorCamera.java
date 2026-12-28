package shouyun.codex.of.fate.client;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import shouyun.codex.of.fate.Meteor;
import shouyun.codex.of.fate.StarfallPath;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** The shot clock is the server cast clock. The player and their settings never move. */
public final class MeteorCamera {
	private static final double ASPECT = 1600.0 / 720;
	private final float initialYaw, initialPitch;
	private final CameraType initialView;
	float angle, bank;
	private int rail = -1;
	private double lift, floor;

	MeteorCamera(Minecraft mc) {
		initialView = mc.options.getCameraType();
		initialYaw = mc.player.getYRot();
		initialPitch = mc.player.getXRot();
	}

	boolean update(Minecraft mc) {
		var p = mc.player;
		return p != null && p.isAlive() && !p.isSpectator() && mc.screen == null && p.hurtTime == 0
				&& mc.options.getCameraType() == initialView && mc.getCameraEntity() == p
				&& mc.options.screenEffectScale().get() > 0 && RiteScene.current == null
				&& Math.abs(p.getXRot()-initialPitch) < 4 && Math.abs(Mth.wrapDegrees(p.getYRot()-initialYaw)) < 4;
	}

	public static boolean active() {
		return lens() != null;
	}

	private static MeteorCamera lens() {
		var f = MeteorEffects.guided();
		return f == null ? RewindScene.lens() : f.guide;
	}

	// Once the field of view returns to the valley, all remaining camera positions lie
	// inside its section grid. Stop recycling the same sections on every aerial move.
	public static Vec3 gridCenter() {
		var f = MeteorEffects.guided();
		if (f == null) return RewindScene.remote() ? RewindScene.current.focus : null;
		int view = Minecraft.getInstance().options.getEffectiveRenderDistance();
		if ((f.age >= 157 && view >= 9) || (f.age >= 189 && view >= 7)) return f.target;
		return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
	}

	public static double fov(Camera camera, float partial, double original) {
		var guide = lens();
		if (guide == null || camera.getEntity() != Minecraft.getInstance().player || guide.angle == 0) return original;
		var window = Minecraft.getInstance().getWindow();
		// The bars crop part of the vertical field. Preserve the film's horizontal composition.
		double aspect = (double)window.getWidth()/Math.max(1,window.getHeight());
		double zoom = Math.clamp(ASPECT / aspect, 1, 1.55);
		return Math.min(112, 2*Math.toDegrees(Math.atan(Math.tan(Math.toRadians(guide.angle*.5))*zoom)));
	}

	public static void roll(Camera camera) {
		var guide = lens();
		if (guide == null || guide.bank == 0) return;
		var q = camera.rotation().rotateZ(-guide.bank*Mth.DEG_TO_RAD);
		camera.getUpVector().set(0,1,0).rotate(q);
		camera.getLeftVector().set(-1,0,0).rotate(q);
	}

	public static RiteCamera.Shot shot(Camera camera, float partial) {
		var f = MeteorEffects.guided();
		var mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || camera.getEntity() != mc.player) return null;
		if (f == null) return RewindScene.lens() == null ? null : RewindCamera.shot(camera,partial,RewindScene.current);
		return f.guide.compose(mc, f, partial);
	}

	// Distance fog uses max(horizontal, vertical). Keep the bottom in view during the aerial cuts.
	public static float fogDistance(float original) {
		var f = MeteorEffects.guided();
		if ((f == null || f.age < 156) && !RewindScene.remote()) return original;
		var mc = Minecraft.getInstance();
		double height = mc.gameRenderer.getMainCamera().getPosition().y - mc.level.getMinBuildHeight();
		return Math.max(Math.max(310,original), (float)(height * 1.13 + 24));
	}

	private static float ramp(float a, float b, float t) {
		return Math.clamp((t-a)/(b-a), 0, 1);
	}

	static int surface(Minecraft mc, Vec3 p) {
		int x = Mth.floor(p.x), z = Mth.floor(p.z);
		var chunk = mc.level.getChunkSource().getChunkNow(x >> 4, z >> 4);
		if (chunk == null) return Integer.MIN_VALUE;
		int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
		return y < mc.level.getMinBuildHeight() ? Integer.MIN_VALUE : y+1;
	}

	// Lift a whole tracking rail over treetops once per cut. Following the exact local
	// heightmap every frame would make the horizon bob at each step or tree.
	private Vec3 track(Minecraft mc, int id, Vec3 a, Vec3 b, Vec3 look, float u) {
		if (rail != id) {
			rail = id;
			lift = 0;
			for (int i=0; i<=32; i++) {
				Vec3 eye = a.lerp(b, i/32.0);
				lift = Math.max(lift, surface(mc, eye)+6.0-eye.y);
				if (look == null) continue;
				for (int j=1; j<=12; j++) {
					double ratio = j/16.0;
					Vec3 ray = eye.lerp(look,ratio);
					lift = Math.max(lift, (surface(mc,ray)+4.0-ray.y)/(1-ratio));
				}
			}
			lift = Math.min(92, lift);
		}
		Vec3 p = a.lerp(b,u);
		return p.add(0, Math.max(lift, surface(mc,p)+1.5-p.y), 0);
	}

	private RiteCamera.Shot compose(Minecraft mc, MeteorEffects.Fall f, float partial) {
		float ticks = f.time(partial), t = ticks/20;
		var center = f.target;
		var dir = f.forward;
		var gate = StarfallPath.breach(center,dir,0);
		Vec3 eye, aim;
		boolean show = true;
		bank = 0;
		double reach = Math.max(52, mc.options.getEffectiveRenderDistance()*16.0 - 26);
		if (t < 3.92f) {
			// Start at the book. Back under the rising caster and hold their silhouette
			// against the aperture long enough to establish how far away the seal is.
			float u = ease(.36f,3.9f,t);
			Vec3 actor = mc.player.getPosition(partial).add(0,MeteorEffects.levitation(mc.player,partial),0);
			Vec3 head = actor.add(0,1.5,0);
			eye = StarfallPath.local(actor,dir,1.86-3.21*u,1.68-1.04*u,1.93+4.14*u);
			var hit = mc.level.clip(new ClipContext(head,eye,ClipContext.Block.VISUAL,ClipContext.Fluid.ANY,mc.player));
			if (hit.getType() != HitResult.Type.MISS)
				eye = head.add(eye.subtract(head).normalize().scale(Math.max(0, head.distanceTo(hit.getLocation())-.36)));
			show = eye.distanceToSqr(head) > .9;
			Vec3 book = StarfallPath.local(actor,dir,.36,1.20,-.63);
			Vec3 start = show ? book.subtract(eye).normalize() : dir;
			aim = eye.add(start.lerp(gate.subtract(eye).normalize(),ease(.60f,3.25f,t)));
			angle = 41+25*ease(.7f,2.5f,t)-10*ease(2.55f,3.92f,t);
			bank = -3*Mth.sin(u*Mth.PI);
		} else if (t < 7.84f) {
			float u = ramp(3.92f,7.84f,t);
			eye = track(mc,1,StarfallPath.local(center,dir,-106,14,162),
					StarfallPath.local(center,dir,24,39,102),gate,u*(.47f+.53f*u));
			aim = gate.lerp(StarfallPath.position(center,dir,f.sites,0,ticks),ease(4,6.8f,t));
			// Push into the breach, then release the zoom on the cast confirmation.
			angle = 44-21*ease(3.92f,5.96f,t)+30*ease(6,6.94f,t)-5*ease(7,7.84f,t);
			bank = 3.2f*Mth.sin(u*Mth.PI);
		} else if (t < 9.45f) {
			// Skim the illuminated crust on the side away from the outgoing satellites,
			// then crest the shoulder. The ground enters behind the receding limb.
			float u = ramp(7.84f,9.45f,t);
			var rock = StarfallPath.position(center,dir,f.sites,0,ticks);
			// Leave room for raised plates and keep clear of the second companion
			// even if the ground under its landing site is much higher than ours.
			double a = .38+1.13*u, radius = 95-25*Math.sin(u*Math.PI);
			eye = StarfallPath.local(rock,dir,radius*Math.sin(a),-18+111*u*u,radius*Math.cos(a));
			int top = surface(mc,eye);
			eye = eye.add(0,Math.max(0,top+6-eye.y),0);
			aim = StarfallPath.local(rock,dir,-18+36*u,-5-25*u,8+33*u*u);
			bank = 8-18*ease(0,1,u);
			angle = 51+24*u;
		} else if (t < 12.08f) {
			// A companion cuts across the lens. Truck sideways so the main body's
			// path turns from a dot in the distance into a diagonal over the ridge.
			float u = ramp(9.45f,12,t);
			double scale = Math.clamp(reach/120,.87,1);
			eye = track(mc,2,StarfallPath.local(center,dir,-96*scale,22,78*scale),
					StarfallPath.local(center,dir,-113*scale,9,-12*scale),center.add(0,37,0),u);
			var rock = StarfallPath.position(center,dir,f.sites,0,ticks);
			float pass = ease(9.45f,10.44f,t);
			aim = StarfallPath.local(rock,dir,-23*(1-pass),-27+17*pass,35-30*pass);
			bank = -7+9*ease(9.5f,11.41f,t);
			angle = (float)((65-11*pass+9*ease(11,11.79f,t)-6*ease(11.79f,12,t))/Math.sqrt(scale));
		} else if (t < 14.65f) {
			// Hide a cut in the first contact flash. The air slap and the later
			// pressure front each drive a distinct pullback, in time with the audio.
			float u = ramp(12.08f,14.65f,t);
			float blast = 1-(float)Math.exp(-3.9*(t-12.08));
			float front = ease(13.48f,13.88f,t);
			double scale = Math.clamp(reach/173,.61,1);
			eye = track(mc,3,StarfallPath.local(center,dir,82*scale,17,92*scale),
					StarfallPath.local(center,dir,98*scale,40,143*scale),center.add(0,23,0),.53f*blast+.25f*u+.22f*front);
			aim = center.add(0,32+56*ease(12.12f,14.39f,t),0);
			angle = (float)((51+12*blast+6*front)/Math.sqrt(scale));
			bank = -2.3f*blast+4.5f*front;
		} else if (t < 17.50f) {
			float u = ramp(14.65f,17.50f,t);
			float rise = ease(0,1,u);
			double a = 1.53-1.28*u, r = Math.min(137,reach)*(1-.54*rise);
			eye = StarfallPath.local(center,dir,r*Math.sin(a),102+101*rise,r*Math.cos(a));
			eye = eye.add(0,Math.max(0,surface(mc,eye)+7-eye.y),0);
			aim = center.add(0,54-85*ease(14.82f,16.96f,t),0);
			angle = 69-17*rise;
			bank = 8*Mth.sin(Mth.PI*u);
		} else if (t < 21.65f) {
			// Only descend into a confirmed opening. A disabled crater, slow chunk delivery or
			// a protected floor turns this shot into a low orbit instead of clipping through rock.
			float u = ramp(17.50f,21.65f,t), e = ease(0,1,u);
			if (rail != 5) {
				rail = 5;
				int surface = surface(mc,center);
				floor = f.crater && surface != Integer.MIN_VALUE ? Math.min(center.y,surface) : center.y;
			}
			double depth = center.y-floor;
			double a = .25+1.74*u, r = Math.min(96,reach)*(1-e)+12*e;
			eye = StarfallPath.local(center,dir,r*Math.sin(a),59-(51+depth)*e,r*Math.cos(a));
			int ground = surface(mc,eye);
			double limit = ground == Integer.MIN_VALUE ? center.y+18 : ground+5;
			if (eye.y < limit) eye = eye.add(0,limit-eye.y,0);
			float level = ease(.72f,1,u);
			aim = StarfallPath.local(center,dir,-2-10*level,-depth*(.38+.62*ease(0,.79f,u))+level*14,-4);
			angle = 58+24*ease(0,.56f,u)-14*level;
			bank = -10*Mth.sin(Mth.PI*u);
		} else {
			float u = ramp(21.65f,24,t);
			eye = track(mc,6,StarfallPath.local(center,dir,-5,145,17),
					StarfallPath.local(center,dir,-48,322,47),null,u*(2-u));
			aim = center.add(0,-25,0);
			angle = 42+10*ease(0,1,u);
			bank = 6*(1-u);
		}
		var d = aim.subtract(eye);
		float yaw = (float)Math.toDegrees(Math.atan2(-d.x,d.z));
		float pitch = (float)Math.toDegrees(Math.atan2(-d.y,Math.max(.001,d.horizontalDistance())));
		float strength = mc.options.hideLightningFlash().get() ? 0 : mc.options.screenEffectScale().get().floatValue();
		bank *= strength;
		float shake = .11f*ease(4,9,t)*(1-ease(11.66f,11.81f,t));
		shake += .40f*ease(10.02f,10.29f,t)*(1-ease(10.29f,10.65f,t));
		for (int i=0; i<7; i++) {
			float since = (ticks-StarfallPath.hit(i))/20;
			if (since >= 0 && since < 2) shake += (i==0 ? 1.85 : .18)*Math.exp(-4.8*since);
		}
		if (t >= 12.18f) shake += 1.21*Math.exp(-3.6*(t-12.18f));
		if (t >= 13.58f) shake += 1.38*Math.exp(-4.2*(t-13.58f));
		pitch -= strength*(3.2f*recoil(t-12.18f)+2.1f*recoil(t-13.58f));
		shake *= strength;
		yaw += shake*(.66f*Mth.sin(49*t)+.28f*Mth.cos(73*t));
		pitch += shake*(Mth.sin(53*t)+.27f*Mth.cos(92*t));
		return new RiteCamera.Shot(eye,yaw,pitch,show);
	}

	private static float recoil(float seconds) {
		return seconds < 0 || seconds > 1 ? 0 : (float)(Math.sin(16*seconds)*Math.exp(-5*seconds));
	}

	/** Seven notches fill during the hold, all turning gold when the server commits. */
	public static void frame(GuiGraphics gui, float partial) {
		var f = MeteorEffects.guided();
		if (f == null) {
			RewindCamera.frame(gui,partial);
			return;
		}
		float t = f.time(partial);
		int w = gui.guiWidth(), h = gui.guiHeight();
		int bar = (int)Math.round(Math.clamp((h-w/ASPECT)*.5,0,h*.125)*ease(0,10,t));
		gui.fill(0,0,w,bar,0xff000000);
		gui.fill(0,h-bar,w,h,0xff000000);
		int fade = Math.round(255*ease(Meteor.END-11,Meteor.END,t));
		if (fade > 0) gui.fill(0,0,w,h,fade<<24);
		var mc = Minecraft.getInstance();
		if (t >= Meteor.CAST+16 || mc.options.hideGui) return;
		int opacity = Math.round(255*ease(2,11,t)*(1-ease(Meteor.CAST+5,Meteor.CAST+16,t)));
		if (opacity < 4) return;
		int alpha = opacity<<24;
		int y = h-Math.max(bar/2,10);
		String cue = f.phase == Meteor.LOCK ? "locked" : f.crater ? "warning" : "visual";
		var message = Component.translatable("spell.codex-of-fate.meteor." + cue,
				Mth.floor(f.target.x), Mth.floor(f.target.z));
		float size = Math.min(1f, (w-20f)/Math.max(1,mc.font.width(message)));
		gui.pose().pushPose();
		gui.pose().translate(w*.5, h-Math.max(bar,9)-13, 0);
		gui.pose().scale(size,size,1);
		int half = mc.font.width(message)/2+4;
		gui.fill(-half,-2,half,mc.font.lineHeight+1,(opacity/2)<<24);
		gui.drawCenteredString(mc.font,message,0,0,alpha | (f.crater ? 0xffb26b : 0xffdfab));
		gui.pose().popPose();
		for (int i=0; i<7; i++) {
			int x = w/2+(i-3)*16;
			float progress = Math.clamp(t*7/Meteor.CAST-i,0,1);
			gui.fill(x-7,y-1,x+7,y+1,alpha|0x492932);
			gui.fill(x-7,y-1,x-7+Math.round(14*progress),y+1,alpha|0xff8336);
			int color = alpha | (f.phase == Meteor.LOCK ? 0xffeda4 : progress >= 1 ? 0xffbf52 : 0x81402e);
			gui.fill(x-2,y-1,x+2,y+1,color);
			gui.fill(x-1,y-2,x+1,y+2,color);
		}
	}
}
