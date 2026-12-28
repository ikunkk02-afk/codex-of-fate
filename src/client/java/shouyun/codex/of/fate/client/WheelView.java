package shouyun.codex.of.fate.client;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import shouyun.codex.of.fate.Spell;

/** Perspective camera for the dial. Its origin stays on the crosshair while the rim tilts. */
final class WheelView {
	private static final float FOCAL = 470;
	private final Matrix3f axes = new Matrix3f();
	private final float[] lifts = new float[Spell.values().length];
	private float leanX, leanY, response;
	private long lastFrame;

	void update(long now, float dx, float dy, float intro, float effects) {
		// Real time keeps the gesture responsive even at five world ticks per second.
		float follow = 1 - (float)Math.exp(-(now - lastFrame) / 74.0);
		response = 1 - effects * (float)Math.exp(-(now - lastFrame) / 48.0);
		lastFrame = now;
		float reach = Math.max(65, (float)Math.hypot(dx, dy));
		leanX += (dx / reach - leanX) * follow;
		leanY += (dy / reach - leanY) * follow;
		float radians = (float)Math.PI / 180 * effects;
		axes.rotationYXZ((21 * leanX - 13 * intro) * radians, (25 + 7 * leanY + 12 * intro) * radians, 0);
	}

	void focus(Spell hovered) {
		for (int i = 0; i < lifts.length; i++) {
			float target = hovered != null && i == hovered.ordinal() ? 1 : 0;
			lifts[i] += (target - lifts[i]) * response;
		}
	}

	float lift(Spell spell) {
		return lifts[spell.ordinal()];
	}

	double direction(float dx, float dy) {
		if (Math.hypot(dx, dy) < 32) return Double.NaN;
		// Invert the projected plane basis. The perspective divisor cancels for a radial direction.
		return Math.toDegrees(Math.atan2(axes.m00() * dy - axes.m01() * dx, axes.m11() * dx - axes.m10() * dy));
	}

	// Output x/y are screen offsets, z is the local magnification. Reuse the vertex scratch vector.
	void project(double x, double y, double z, Vector3f out) {
		axes.transform((float)x, (float)y, (float)z, out);
		float scale = FOCAL / (FOCAL - out.z);
		out.set(out.x * scale, out.y * scale, scale);
	}

	// Tangent vectors at the projected centre of an icon keep the texture on the same tilted plane.
	void sprite(Vector3f center, float size, Matrix4f transform) {
		float k = center.z * size / 16;
		transform.translation(center.x, center.y, 0)
				.m00(k * (axes.m00() + center.x * axes.m02() / FOCAL))
				.m01(k * (axes.m01() + center.y * axes.m02() / FOCAL))
				.m10(k * (axes.m10() + center.x * axes.m12() / FOCAL))
				.m11(k * (axes.m11() + center.y * axes.m12() / FOCAL));
	}
}
