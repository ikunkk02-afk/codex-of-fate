package shouyun.codex.of.fate;

import java.util.Arrays;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Client-side ink motion in world coordinates. Integrate at 60 Hz in game time, then interpolate
 * the last two ticks for any render rate. No state here changes the traveller's position or aim. */
public final class ShadowWake {
	public static final int LINKS = 20, STRANDS = 16, RIM = 10;
	private static final int SUBSTEPS = 3;
	private final Vec3[] history = new Vec3[16];
	private final Vec3[][] nodes = new Vec3[STRANDS][LINKS+1];
	private final Vec3[][] lastTick = new Vec3[STRANDS][LINKS+1];
	private final Vec3[][] lastStep = new Vec3[STRANDS][LINKS+1];
	private Vec3 pool, momentum, speed;
	private float yaw, pitch, bearing, elevation, spin, tilt, time;
	private Flow previous, current;

	public record Flow(Vec3 displacement, Vec3 speed, float yaw, float turn, float pitchLag) {}

	public Flow flow(float partial) {
		return new Flow(previous.displacement.lerp(current.displacement, partial),
				previous.speed.lerp(current.speed, partial), Mth.rotLerp(partial, previous.yaw, current.yaw),
				Mth.lerp(partial, previous.turn, current.turn), Mth.lerp(partial, previous.pitchLag, current.pitchLag));
	}

	public Vec3 node(int strand, int link, float partial) {
		return lastTick[strand][link].lerp(nodes[strand][link], partial);
	}

	public double ground(float age) {
		int i = Math.clamp((int)age, 0, history.length - 2);
		return Mth.lerp(Math.clamp(age-i, 0, 1), history[i].y, history[i+1].y);
	}

	public void tick(Vec3 feet, float heading, float look) {
		boolean reset = history[0] == null || feet.distanceToSqr(history[0]) > 9;
		if (reset) {
			Arrays.fill(history, feet);
			pool = feet;
			momentum = speed = Vec3.ZERO;
			yaw = bearing = heading;
			pitch = elevation = look;
			spin = tilt = time = 0;
		}
		System.arraycopy(history, 0, history, 1, history.length-1);
		history[0] = feet;
		speed = speed.lerp(feet.subtract(history[1]).multiply(1,0,1), .38);
		previous = current;
		for (int i=0; i<STRANDS; i++) System.arraycopy(nodes[i], 0, lastTick[i], 0, LINKS+1);
		for (int s=1; s<=SUBSTEPS; s++) {
			float f = (float)s/SUBSTEPS;
			Vec3 root = history[1].lerp(feet, f);
			momentum = momentum.scale(.72).add(root.subtract(pool).scale(.083));
			pool = pool.add(momentum);
			// Use shortest arcs so the spring does not wind up crossing +/-180 degrees.
			float face = Mth.rotLerp(f, yaw, heading);
			spin = spin*.76f + .051f*Mth.wrapDegrees(face-bearing);
			tilt = tilt*.72f + .061f*(Mth.lerp(f,pitch,look)-elevation);
			bearing = Mth.wrapDegrees(bearing+spin);
			elevation += tilt;
			time += 1f/(20*SUBSTEPS);
			advance(root, face, Mth.lerp(f,pitch,look), f, reset);
		}
		yaw = heading;
		pitch = look;
		current = new Flow(pool.subtract(feet), speed, bearing, Mth.wrapDegrees(heading-bearing), look-elevation);
		if (reset) previous = current;
	}

	private void advance(Vec3 root, float face, float look, float f, boolean reset) {
		float moving = Math.min(1, (float)speed.horizontalDistance()*2.15f);
		float swing = Mth.clamp(Mth.wrapDegrees(face-bearing)/44, -1, 1);
		float dip = Mth.clamp((look-elevation)/26, -1, 1);
		float angle = Mth.rotLerp(.42f, bearing, face)*Mth.DEG_TO_RAD;
		float sin = Mth.sin(angle), cos = Mth.cos(angle);
		for (int i=0; i<STRANDS; i++) {
			int side = (i&1)==0 ? 1 : -1;
			int band = i/2;
			boolean bow = band >= 3;
			boolean rim = i >= RIM;
			float phase = time*(2.5f+.14f*i) + i*2.4f;
			float height = .10f + .045f*Mth.sin(phase);
			for (int j=0; j<=LINKS; j++) {
				float u = (float)j/LINKS;
				float arc = Mth.sin(u*Mth.PI);
				float wave = Mth.sin(phase - 6*u);
				// Outer strands unroll around the bow. Their roots ride the rippling front,
				// while the three inner pairs stream back from the core.
				float across = bow ? .28f+(band-3)*.49f+u*.94f : .12f+.23f*band+u*.31f;
				float ahead = bow ? 1.39f-(band-3)*.35f-u*(1.35f+.2f*band)-.14f*moving
						: .32f-band*.14f-u*(1.48f-band*.27f);
				ahead += .12f*Mth.cos(phase*.77f-5*u);
				float lift = height + arc*((bow ? .115f : .33f) + .079f*wave + .16f*moving
						+ .18f*Math.max(0,side*swing) + .14f*dip);
				if (rim) {
					// Short curls of displaced ink ride the front even at full speed.
					// They bend with the turn, then sweep past the feet under braking.
					float rank = band - RIM/2;
					across = .34f+.44f*rank+.58f*u+.16f*arc;
					ahead = 1.09f-.11f*rank+.50f*arc-.38f*u+.14f*Mth.sin(phase-5*u);
					lift = .015f + .033f*wave + arc*(.157f+.072f*wave+.074f*moving
							+ .13f*Math.max(0,side*swing) + .12f*dip);
				}
				across = side*(across + (.08f+.19f*u)*wave) - .42f*swing*arc;
				double floor = ground(1-f+u*(rim ? 1 : 9)*moving);
				Vec3 target = new Vec3(root.x - cos*across - sin*ahead, floor + Math.max(.03,lift),
						root.z - sin*across + cos*ahead);
				Vec3 point = nodes[i][j];
				if (reset) {
					lastTick[i][j] = lastStep[i][j] = nodes[i][j] = target;
				} else if (j == 0) {
					nodes[i][j] = target;
				} else {
					// Damped Verlet. Only the root is pinned. A soft restoring force lets
					// each free tip swing beyond its rest position on a stop or a turn.
					double k = (rim ? .049 : .005) + .082*(1-u)*(1-u);
					Vec3 last = lastStep[i][j];
					double drag = .925-.058*u;
					Vec3 next = new Vec3(point.x + (point.x-last.x)*drag + (target.x-point.x)*k,
							point.y + (point.y-last.y)*drag + (target.y-point.y)*.093,
							point.z + (point.z-last.z)*drag + (target.z-point.z)*k);
					Vec3 base = nodes[i][j-1];
					double limit = bow ? .26 : .31;
					double distanceSq = base.distanceToSqr(next);
					if (distanceSq > limit*limit) next = base.lerp(next,limit/Math.sqrt(distanceSq));
					lastStep[i][j] = point;
					nodes[i][j] = next;
				}
			}
		}
	}
}
