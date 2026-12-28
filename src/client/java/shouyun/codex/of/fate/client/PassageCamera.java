package shouyun.codex.of.fate.client;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import shouyun.codex.of.fate.Passage;
import shouyun.codex.of.fate.TearTimeline;
import shouyun.codex.of.fate.Threshold;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** Both doors cut on the same outward hand movement, then follow the shoulder through the opening. */
public final class PassageCamera {
	private PassageCamera() {}

	public record Shot(Vec3 position, float yaw, float pitch, float roll, boolean showPlayer) {
		public void bank(Camera camera) {
			if (roll == 0) return;
			var rotation = camera.rotation().rotateZ(roll * Mth.DEG_TO_RAD);
			camera.getUpVector().set(0,1,0).rotate(rotation);
			camera.getLeftVector().set(-1,0,0).rotate(rotation);
		}
	}

	private static float pull(float t) {
		if (t < TearTimeline.CUT) return 0;
		// A player waiting at the open gate regains their ordinary viewpoint.
		return 1 - ease(Passage.HANDS + 10, Passage.HANDS + 26, t);
	}

	private static float weight(Player p, Passage path, float t) {
		return switch (path.phase()) {
			case OPEN, EXIT -> pull(t);
			case ENTER -> {
				float start = pull(PassageMotion.gripAge(p, path, 0));
				yield Mth.lerp(ease(0, 8, t), start, 1);
			}
			case WALK, ARRIVE -> 1 - ease(19, Passage.EMERGE, t);
		};
	}

	static float strength(Minecraft mc) {
		return mc.options.hideLightningFlash().get() ? 0 : mc.options.screenEffectScale().get().floatValue();
	}

	public static double fov(float partial, double original) {
		var mc = Minecraft.getInstance();
		var p = mc.player;
		if (p == null || mc.getCameraEntity() != p || !p.isAlive() || p.isSpectator()) return original;
		var path = Passage.of(p);
		float power = mc.options.screenEffectScale().get().floatValue();
		if (path == null || power <= 0) return original;
		float t = PassageMotion.renderAge(p, path, partial);
		float grip = PassageMotion.gripAge(p,path,t);
		float push = -4*TearTimeline.reach(grip) - 4*TearTimeline.strain(grip);
		float framing = path.emerging() ? 57 + 4*ease(0, 16, t) : 59 - 4*ease(4, 21, path.step(t));
		double base = Mth.lerp(weight(p,path,t), original + power*push, framing);
		return base + strength(mc)*(6*TearTimeline.kick(grip) + 3*TearTimeline.recoil(grip));
	}

	// Apply the same damped angular motion on either side of the cut. Never rotate the player.
	private static Shot impulse(Vec3 eye, float yaw, float pitch, boolean show, float t, float power) {
		if (t < 0 || t >= Passage.HANDS || power == 0) return new Shot(eye,yaw,pitch,0,show);
		float catchHand = ease(TearTimeline.CONTACT-1, TearTimeline.CONTACT, t)
				* (1 - ease(TearTimeline.CONTACT, TearTimeline.CONTACT+4, t));
		float strain = TearTimeline.strain(t);
		float hit = TearTimeline.kick(t);
		float dt = t - TearTimeline.SNAP;
		pitch += power*(1.03f*catchHand + strain*(.55f+.24f*Mth.sin(t*2.41f))
				- hit*(4.3f*Mth.cos(dt*1.86f)+1.15f));
		yaw += power*(strain*.23f*Mth.sin(t*2.97f) + hit*2.66f*Mth.sin(dt*2.26f+.21f));
		float roll = power*(.82f*strain - 3.05f*hit*Mth.cos(dt*1.53f));
		return new Shot(eye,yaw,pitch,roll,show);
	}

	public static Shot shot(Camera camera, float partial) {
		var mc = Minecraft.getInstance();
		var p = mc.player;
		if (p == null || camera.getEntity() != p || !p.isAlive() || p.isSpectator()) return null;
		var path = Passage.of(p);
		if (path == null || mc.options.screenEffectScale().get() == 0) return null;
		float t = PassageMotion.renderAge(p, path, partial);
		float tear = PassageMotion.gripAge(p, path, t);
		// In front-facing F5 the seal sits directly between the lens and the hands.
		// Stay on the front side, but frame both the caster and the rim in profile.
		boolean front = camera.isDetached() && mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT
				&& tear >= 0 && tear < TearTimeline.CUT;
		float w = front ? ease(0, TearTimeline.CONTACT+3, tear) : weight(p,path,t);
		if (w <= 0) {
			if (tear < 0 || tear >= TearTimeline.CUT) return null;
			if (camera.isDetached())
				return impulse(camera.getPosition(), camera.getYRot(), camera.getXRot(), true, tear, strength(mc));
			float align = TearTimeline.reach(tear)*mc.options.screenEffectScale().get().floatValue();
			Vec3 offset = PassageMotion.feet(p,path,partial,null).subtract(p.getPosition(partial));
			return impulse(camera.getPosition().add(offset), Mth.rotLerp(align, camera.getYRot(), path.yaw()),
					Mth.lerp(align, camera.getXRot(), 2.2f), false, tear, strength(mc));
		}

		Vec3 actor = PassageMotion.feet(p,path,partial,Threshold.sample(path,t));
		Vec3 forward = path.direction(), right = PassageMotion.right(forward);
		Vec3 head = p.getPosition(partial).add(0, p.getEyeHeight(), 0);
		boolean emerging = path.emerging();
		float release = tear < 0 ? 1 : TearTimeline.pullback(tear);
		float move = ease(0, 13, path.step(t));
		float follow = ease(11, 24, path.step(t));
		// Start outside the player's head with both wrists in frame. The last part
		// of the pullback carries into the side step, on the same side of the action axis.
		float angle = emerging ? 131 - 74*ease(10, 28, t) : 21 + 24*release + 8*move - 39*follow;
		float radius = emerging ? 3.43f - .42f*ease(6, 21, t) : 1.91f + .95f*release + .12f*move - .57f*follow;
		float height = emerging ? 1.29f + .48f*ease(9, 27, t) : 2.52f - .94f*release - .36f*move + .25f*follow;
		float framing = emerging ? 1.13f : 1.34f - .21f*release;
		if (front) {
			angle = 125;
			radius = 3.32f;
			height = 1.42f;
			framing = 1.16f;
		}
		Vec3 focus = actor.add(0, framing, 0).add(forward.scale(emerging ?
				-.38 + .86*ease(9, 25, t) : .48 - .39*move));
		float rad = angle*Mth.DEG_TO_RAD;
		Vec3 eye = actor.add(0, height, 0).add(right.scale(radius*Mth.sin(rad)))
				.subtract(forward.scale(radius*Mth.cos(rad)));
		if (w < 1 && camera.isDetached()) {
			// Orbit back to either F5 view without crossing the head.
			Vec3 a = camera.getPosition().subtract(head), b = eye.subtract(head);
			float az = (float)Math.atan2(a.x,a.z);
			float arc = (float)Math.atan2(b.x,b.z) - az;
			float bearing = az + w*(float)Math.atan2(Math.sin(arc), Math.cos(arc));
			double range = Mth.lerp(w, a.horizontalDistance(), b.horizontalDistance());
			eye = head.add(range*Mth.sin(bearing), Mth.lerp(w,a.y,b.y), range*Mth.cos(bearing));
			focus = head.lerp(focus,w);
		} else if (w < 1) {
			eye = camera.getPosition().lerp(eye,w).add(right.scale(.65*Mth.sin(Mth.PI*w)));
		}
		double clear = PassageMotion.clearance(p, head, eye, .13);
		if (clear < 1) eye = head.lerp(eye, clear);
		Vec3 look = focus.subtract(eye);
		float yaw = (float)Math.toDegrees(Math.atan2(-look.x, look.z));
		float pitch = (float)-Math.toDegrees(Math.atan2(look.y, look.horizontalDistance()));
		float aim = camera.isDetached() ? 1 : ease(.19f,.98f,w);
		boolean show = eye.subtract(actor).horizontalDistanceSqr() > .84*.84;
		return impulse(eye, Mth.rotLerp(aim,camera.getYRot(),yaw), Mth.lerp(aim,camera.getXRot(),pitch),
				show, tear, strength(mc));
	}
}
