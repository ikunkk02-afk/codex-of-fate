package shouyun.codex.of.fate;

/** Normalized movement of the rendered traveller, measured from either side of a threshold.
 * Entry and exit have the same two footfalls, irrespective of the time spent waiting at the door. */
public record Threshold(float turn, float advance, float stride, float lift, float weight) {
	public static Threshold sample(Passage path, float age) {
		if (path.emerging()) {
			if (age >= Passage.EMERGE) return null;
			// Give the receiving world a few ticks to draw the floor before the lead foot lands.
			float a = ease(5, 15, age), b = ease(14, 24, age);
			return new Threshold(1 - ease(11, 24, age), .52f*a + .48f*b,
					.64f - 1.47f*a + .83f*b, arc(a) + arc(b), 1 - ease(20, 26, age));
		}
		float t = path.step(age);
		if (t < 0) return null;
		float a = ease(3, 14, t), b = ease(13, 24, t);
		float turn = ease(0, 10, t) * (1 - .66f*ease(12, 19, t));
		return new Threshold(turn, .51f*a + .49f*b,
				a - 1.74f*b, arc(a) + arc(b), ease(0, 5, t));
	}

	private static float arc(float u) { return 4*u*(1-u); }

	private static float ease(float start, float end, float t) {
		float u = Math.clamp((t - start) / (end - start), 0, 1);
		return u*u*(3-2*u);
	}
}
