package shouyun.codex.of.fate;

import net.minecraft.world.phys.Vec3;

/** Seven trajectories in a frame whose negative Z points from the caster into the valley. */
public final class StarfallPath {
	private StarfallPath() {}
	// The first four sites are beyond the rim. Even after snapping to the block
	// grid, their outer scars fit inside the 140-block world-border check.
	private static final double[] X = {0, -75, 51, -123, 126, 70, -66};
	private static final double[] Z = {0, 103, 118, -34, 21, -27, 12};
	private static final float[] RADIUS = {48, 9, 7.5f, 10, 9, 6, 5};
	private static final float[] START = {78.2f, 89.4f, 99.4f, 110.8f, 118.4f, 122.4f, 129.8f};
	private static final float[] HIT = {Meteor.IMPACT, 210, 221, 231, 237.6f, 242.2f, 247.2f};
	private static final int[] SIDE = {0, -64, 74, -90, 92, 20, -16};
	private static final int[] HIGH = {0, -29, 24, 29, -23, 80, -74};

	public static float radius(int i) { return RADIUS[i]; }
	public static float start(int i) { return START[i]; }
	public static float hit(int i) { return HIT[i]; }

	public static Vec3 local(Vec3 target, Vec3 forward, double x, double y, double z) {
		return target.add(-forward.z*x - forward.x*z, y, forward.x*x - forward.z*z);
	}

	public static Vec3 site(Vec3 target, Vec3 forward, int i) {
		return local(target, forward, X[i], 0, Z[i]);
	}

	public static Vec3 breach(Vec3 target, Vec3 forward, int i) {
		return local(target, forward, SIDE[i], 181 + HIGH[i]*.83, -130 + HIGH[i]*.56);
	}

	// A slow passage through the tilted seal overlaps the start of the accelerating dive.
	public static Vec3 position(Vec3 target, Vec3 forward, Vec3[] sites, int i, float ticks) {
		double u = Math.clamp((ticks - start(i)) / (hit(i) - start(i)), 0, 1);
		double v = Math.min(1, u/.54);
		double push = radius(i) * (2.10*v*v*(3-2*v)-1.06) / Math.hypot(.56, .83);
		Vec3 p = local(breach(target, forward, i), forward, 0, -.56*push, .83*push);
		double a = Math.max(0, (u-.32)/.68);
		return p.lerp(sites[i].add(0, radius(i)*.94, 0), a*a*(.14+.86*a));
	}
}
