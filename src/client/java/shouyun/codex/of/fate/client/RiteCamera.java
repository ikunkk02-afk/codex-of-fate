package shouyun.codex.of.fate.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** Evaluated at render time. Neither the player's rotation nor the user's FOV is written. */
public final class RiteCamera {
	public record Shot(Vec3 position, float yaw, float pitch, boolean showPlayer) {}

	// Each multiple of 45 degrees looks through a gap between two braziers.
	// Check the pupil and both corners once, before committing to that axis.
	static float chooseBearing(Vec3 altar,float approach) {
		var mc=Minecraft.getInstance();
		float nearest=45*Math.round(approach/45);
		float best=nearest, bestCost=Float.MAX_VALUE;
		for (int i=-1;i<=1;i++) {
			float yaw=nearest+45*i;
			float cost=Math.abs(yaw-approach)/45;
			if (cost>1.32f) continue;
			Vec3 from=altar.add(0,3.03,0).add(Vec3.directionFromRotation(0,yaw).scale(-1.42));
			for (int side=-2;side<=2;side++) {
				Vec3 to=from.add(Vec3.directionFromRotation(side==0?-27:-22,yaw+side*12).scale(54));
				var hit=mc.level.clip(new ClipContext(from,to,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,mc.player));
				if (hit.getType()!=HitResult.Type.MISS) cost+=side==0?7:Math.abs(side)==1?1.5f:.69f;
			}
			if (cost<bestCost) { bestCost=cost; best=yaw; }
		}
		return best;
	}

	private static boolean active(Camera camera) {
		return RiteScene.current!=null && RiteScene.current.guide && camera.getEntity()==Minecraft.getInstance().player;
	}

	private static float weight(float t) {
		return ease(0,10,t)*(1-ease(520,536,t));
	}

	public static double fov(Camera camera, float partial, double original) {
		if (!active(camera)) return original;
		float t=RiteScene.current.time(partial);
		float angle=RiteDirection.fov(t);
		var window=Minecraft.getInstance().getWindow();
		double aspect=(double)window.getWidth()/Math.max(1,window.getHeight());
		// Keep the full spread in frame on narrow windows.
		if (aspect<1.4) angle=(float)Math.min(94,2*Math.toDegrees(Math.atan(Math.tan(Math.toRadians(angle*.5))*1.4/aspect)));
		return Mth.lerp(weight(t),original,angle);
	}

	public static Shot shot(Camera camera, float partial) {
		if (!active(camera)) return null;
		var scene=RiteScene.current;
		float t=scene.time(partial);
		float w=weight(t);
		if (w<=0) return null;
		var mc=Minecraft.getInstance();
		Vec3 eye=camera.getPosition();
		float yaw=scene.yaw*Mth.DEG_TO_RAD;
		Vec3 localEye=eye.subtract(scene.altar).yRot(yaw);
		Vec3 feet=RiteOffering.stage(t,mc.player.getPosition(partial).subtract(scene.altar).yRot(yaw));
		var rig=RiteDirection.compose(t,localEye,feet,scene);
		float handoff=ease(504,521,t);
		Vec3 lens=rig.lens().lerp(localEye,handoff);
		Vec3 world=scene.altar.add(lens.yRot(-yaw));
		Vec3 origin=scene.altar.add(0,1.5,0);
		// The boom pivots above the stone, inside the ring of pillars.
		var hit=mc.level.clip(new ClipContext(origin,world,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,mc.player));
		if (hit.getType()!=HitResult.Type.MISS) {
			double reach=Math.max(.01,origin.distanceTo(world));
			Vec3 safe=origin.lerp(world, Math.max(0,(origin.distanceTo(hit.getLocation())-.32)/reach));
			world=safe.lerp(world,handoff);
			lens=world.subtract(scene.altar).yRot(yaw);
		}

		Vec3 delta=rig.focus().subtract(lens);
		float pan=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
		float tilt=(float)Math.toDegrees(Math.atan2(-delta.y,Math.max(.25,delta.horizontalDistance())));
		if (!mc.options.hideLightningFlash().get()) {
			float kick=.51f*kick(t-12)+.55f*kick(t-22)+.7f*kick(t-32)+kick(t-42)
					+.77f*kick(t-282)+.34f*kick(t-352)+.81f*kick(t-406)+.66f*kick(t-443);
			kick*=.47f*mc.options.screenEffectScale().get().floatValue();
			pan+=kick*.46f*Mth.sin(t*1.29f);
			tilt+=kick*1.18f*Mth.cos(t*1.65f);
		}
		boolean detached=RiteDirection.showsActor(t) && eye.distanceToSqr(world)>2.25;
		return new Shot(eye.lerp(world,w), camera.getYRot()+w*Mth.wrapDegrees(scene.yaw+pan-camera.getYRot()),
				Mth.lerp(w,camera.getXRot(),tilt),detached);
	}

	private static float kick(float age) {
		return ease(-.6f,.5f,age)*(1-ease(.5f,9,age));
	}

}
