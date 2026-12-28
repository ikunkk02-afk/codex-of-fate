package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.WeakHashMap;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import shouyun.codex.of.fate.Passage;
import shouyun.codex.of.fate.Shadow;
import shouyun.codex.of.fate.TearTimeline;
import shouyun.codex.of.fate.Threshold;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** Move the skin, equipment and camera together without moving the player's hitbox off a ledge. */
public final class PassageMotion {
	// Enter starts a new server clock. Keep the preceding opening for the short hand-off,
	// including observers who can see several travellers at once.
	private static final WeakHashMap<Player, Passage> openings = new WeakHashMap<>();
	private static Passage lastTear;
	private static float lastAge;

	private PassageMotion() {}

	// A world-time sync can repeat part of a tick. Never play the flash or the cut
	// backwards. Only the local pose, lens and gate use this visual clock.
	static float renderAge(Player p, Passage path, float partial) {
		float t = path.age(p) + partial;
		if (!(p instanceof LocalPlayer) || path.phase() != Passage.Phase.OPEN && path.phase() != Passage.Phase.EXIT)
			return t;
		lastAge = path == lastTear ? Math.max(t, lastAge) : t;
		lastTear = path;
		return lastAge;
	}

	static float gripAge(Player p, Passage path, float age) {
		switch (path.phase()) {
			case OPEN -> openings.put(p, path);
			case ENTER -> {
				var previous = openings.get(p);
				if (previous == null || !previous.origin().equals(path.origin()) || !previous.landing().equals(path.landing()))
					return -1;
				long elapsed = path.since() - previous.since();
				return elapsed >= Passage.RIP && elapsed < Passage.WINDOW ? elapsed + age : -1;
			}
			case EXIT -> { }
			default -> { return -1; }
		}
		return age;
	}

	static void reset() {
		openings.clear();
		lastTear = null;
	}

	static Vec3 right(Vec3 d) { return new Vec3(-d.z, 0, d.x); }

	static float setback(float t) {
		float distance = .71f + .086f*TearTimeline.strain(t) + .12f*TearTimeline.recoil(t);
		return Mth.lerp(ease(0, TearTimeline.CONTACT+2, t), 1.55f, distance);
	}

	// Leave room for the near plane, including when the camera passes alongside a wall.
	static double clearance(Player p, Vec3 from, Vec3 to, double radius) {
		double distance = from.distanceTo(to);
		if (distance < 1e-5) return 1;
		double free = distance;
		Vec3 delta = to.subtract(from);
		for (int i = 0; i < 8; i++) {
			Vec3 start = from.add((2*(i&1)-1)*radius, ((i&2)-1)*radius, ((i&4)*.5-1)*radius);
			Vec3 end = start.add(delta);
			var hit = p.level().clip(new ClipContext(start, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
			if (hit.getType() != HitResult.Type.MISS)
				free = Math.min(free, Math.max(0, start.distanceTo(hit.getLocation()) - .09));
		}
		return free / distance;
	}

	// The rock face behind a safe landing is not necessarily clear. Shorten the last step there.
	static Vec3 rearGate(Player p, Passage path, float partial) {
		if (path.phase() == Passage.Phase.WALK) return path.start().subtract(path.direction().scale(1.19));
		Vec3 feet = p.getPosition(partial);
		Vec3 back = path.direction().scale(-1.19);
		Vec3 high = feet.add(0, 1.42, 0), low = feet.add(0, .38, 0);
		double free = Math.min(clearance(p, high, high.add(back), .18), clearance(p, low, low.add(back), .18));
		return feet.add(back.scale(free));
	}

	static Vec3 feet(Player p, Passage path, float partial, Threshold step) {
		Vec3 actual = p.getPosition(partial);
		Vec3 d = path.direction();
		float age = renderAge(p, path, partial);
		// A traveller may reach the far end to either side of the seal, still carrying momentum.
		if (path.phase() == Passage.Phase.EXIT) {
			actual = actual.lerp(path.start().add(d.scale(path.length())), ease(0, 8, age));
		}
		Vec3 door = path.phase() == Passage.Phase.EXIT ?
				path.start().add(d.scale(path.length() + Passage.EXIT_LIP)) : path.gate();
		float grip = gripAge(p, path, age);
		if (grip >= 0 && grip < Passage.HANDS) {
			// Plant the lead foot in reach of the seam. W can then catch up with the
			// displayed body without adding the same step a second time.
			float plant = ease(0,TearTimeline.CONTACT-1,grip) * TearTimeline.reach(grip);
			actual = actual.lerp(door.subtract(d.scale(setback(grip))), plant);
			double sink = .024 + .038*TearTimeline.strain(grip) + .029*TearTimeline.recoil(grip);
			actual = actual.add(0,-sink*plant*(step == null ? 1 : 1-step.weight()),0);
		}
		if (step == null) return actual;
		float u = step.advance();
		Vec3 foot;
		if (path.emerging()) {
			foot = rearGate(p, path, partial).lerp(actual, u);
		} else {
			Vec3 approach = door.subtract(d.scale(.71));
			foot = actual.lerp(approach, step.weight()).lerp(door.add(d.scale(.70)), u);
		}
		return foot.add(right(d).scale(.105*step.turn()*Mth.sin(u*Mth.PI)))
				.add(0, .061*step.lift() - .038*step.turn(), 0);
	}

	// Called before vanilla's body rotation, so offsets are in world axes.
	public static void transform(Player p, PoseStack pose, float yaw, float partial, float scale) {
		if (Shadow.active(p)) {
			float sink = TravelView.depth(p, partial);
			pose.translate(0, -.12*sink, 0);
			pose.scale(1-.78f*sink, 1-.995f*sink, 1-.78f*sink);
			return;
		}
		var path = Passage.of(p);
		if (path == null || !p.isAlive()) return;
		float t = renderAge(p, path, partial);
		var step = Threshold.sample(path, t);
		float grip = TravelView.tear(p, partial);
		if (step == null && grip < 0) return;
		float weight = grip < 0 ? 0 : TearTimeline.reach(grip);
		float turn = 0;
		Vec3 offset = feet(p, path, partial, step).subtract(p.getPosition(partial)).scale(1/Math.max(.01f,scale));
		pose.translate(offset.x, offset.y, offset.z);
		if (step != null) {
			weight = Mth.lerp(step.weight(), weight, 1);
			turn = step.turn();
		}
		pose.mulPose(Axis.YP.rotationDegrees(weight*Mth.wrapDegrees(yaw - path.yaw() - 67*turn)));
		pose.mulPose(Axis.ZP.rotationDegrees(turn*5));
	}

	static float armPitch(float t, int sign) {
		float offset = -.168f + .59f*ease(TearTimeline.CONTACT+4, TearTimeline.SNAP-9, t);
		return -1.95f + sign*offset + .14f*TearTimeline.grip(t)
				- .16f*TearTimeline.strain(t) + .33f*TearTimeline.split(t) - .12f*TearTimeline.recoil(t);
	}

	public static Vec3 shadowOffset(Player p, float partial) {
		var path = Passage.of(p);
		if (path == null || !p.isAlive()) return Vec3.ZERO;
		var step = Threshold.sample(path, renderAge(p, path, partial));
		if (step == null && TravelView.tear(p, partial) < 0) return Vec3.ZERO;
		return feet(p,path,partial,step).subtract(p.getPosition(partial));
	}

	public static boolean emptyHand(LivingEntity entity) {
		if (!(entity instanceof Player p)) return false;
		if (Shadow.active(p)) return true;
		var path = Passage.of(p);
		if (path == null) return false;
		return switch (path.phase()) {
			case OPEN -> path.age(p) < Passage.HANDS;
			case ENTER, EXIT -> true;
			case WALK, ARRIVE -> path.age(p) < Passage.EMERGE - 4;
		};
	}

	public static boolean pose(LivingEntity entity, PlayerModel<?> model, float partial) {
		if (!(entity instanceof Player p)) return false;
		var path = Passage.of(p);
		if (path == null || !p.isAlive()) return false;
		float t = TravelView.tear(p, partial);
		var step = Threshold.sample(path, renderAge(p, path, partial));
		if (t < 0 && step == null) return false;
		if (t >= 0) {
			float lift = TearTimeline.reach(t), brace = TearTimeline.strain(t);
			float spread = TearTimeline.spread(t);
			float throwBack = TearTimeline.recoil(t);
			float lean = .12f - .23f*brace - .32f*throwBack;
			float roll = .10f*TearTimeline.grip(t) + .23f*throwBack;
			model.rightArm.xRot = Mth.lerp(lift, model.rightArm.xRot, armPitch(t, 1));
			model.leftArm.xRot = Mth.lerp(lift, model.leftArm.xRot, armPitch(t, -1));
			model.rightArm.zRot = Mth.lerp(lift, model.rightArm.zRot, roll);
			model.leftArm.zRot = Mth.lerp(lift, model.leftArm.zRot, -roll);
			model.rightArm.yRot = Mth.lerp(lift, model.rightArm.yRot, -spread);
			model.leftArm.yRot = Mth.lerp(lift, model.leftArm.yRot, spread);
			model.body.xRot = Mth.lerp(lift, model.body.xRot, lean);
			model.head.xRot = Mth.lerp(lift, model.head.xRot, -.11f + .31f*brace - .17f*throwBack);
			model.head.yRot *= 1-lift;
			float plant = .22f + .19f*brace + .12f*throwBack;
			model.leftLeg.xRot = Mth.lerp(lift, model.leftLeg.xRot, -plant);
			model.rightLeg.xRot = Mth.lerp(lift, model.rightLeg.xRot, plant);
			model.leftLeg.zRot = Mth.lerp(lift, model.leftLeg.zRot, -.19f);
			model.rightLeg.zRot = Mth.lerp(lift, model.rightLeg.zRot, .19f);
		}
		if (step != null) {
			float w = step.weight(), turn = step.turn(), stride = step.stride();
			float brace = turn * (path.emerging() ? 1-step.advance() : 1-ease(.34f, .9f, step.advance()));
			float tuck = path.emerging() ? 0 : ease(.42f, .72f, step.advance());
			float hold = t < 0 ? 0 : 1-ease(Passage.RIP+3, Passage.HANDS, t);
			model.head.yRot = Mth.lerp(w, model.head.yRot, -.81f*turn);
			model.head.xRot = Mth.lerp(w, model.head.xRot, .18f*turn - .1f*step.lift());
			model.body.yRot = Mth.lerp(w, model.body.yRot, -.12f*turn);
			model.body.xRot = Mth.lerp(w, model.body.xRot, .12f*turn);
			// Lead with the left shoulder. Keep the free hand back on the lip as the feet pass.
			model.leftArm.xRot = Mth.lerp(w, model.leftArm.xRot, -.53f-.51f*brace+.22f*stride);
			model.leftArm.yRot = Mth.lerp(w, model.leftArm.yRot, -.93f*turn);
			model.leftArm.zRot = Mth.lerp(w, model.leftArm.zRot, -.23f-.17f*brace);
			model.rightArm.xRot = Mth.lerp(w, model.rightArm.xRot, -.19f+.86f*turn-.25f*stride-1.16f*tuck-.98f*hold);
			model.rightArm.yRot = Mth.lerp(w, model.rightArm.yRot, .38f*turn-.61f*tuck+.82f*hold);
			model.rightArm.zRot = Mth.lerp(w, model.rightArm.zRot, .23f+.66f*brace-.18f*tuck);
			model.leftLeg.xRot = Mth.lerp(w, model.leftLeg.xRot, -.24f*stride);
			model.rightLeg.xRot = Mth.lerp(w, model.rightLeg.xRot, .24f*stride);
			float spread = stride > 0 ? .57f*stride : .21f*stride;
			model.leftLeg.zRot = Mth.lerp(w, model.leftLeg.zRot, -spread);
			model.rightLeg.zRot = Mth.lerp(w, model.rightLeg.zRot, spread);
			boolean leftUp = path.emerging() ? step.advance() > .52f : step.advance() < .51f;
			var foot = leftUp ? model.leftLeg : model.rightLeg;
			foot.y -= 2.1f * step.lift();
		}
		model.leftPants.copyFrom(model.leftLeg);
		model.rightPants.copyFrom(model.rightLeg);
		model.jacket.copyFrom(model.body);
		model.hat.copyFrom(model.head);
		model.leftSleeve.copyFrom(model.leftArm);
		model.rightSleeve.copyFrom(model.rightArm);
		return true;
	}
}
