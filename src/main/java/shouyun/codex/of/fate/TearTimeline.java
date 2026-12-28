package shouyun.codex.of.fate;

/** Game ticks shared by the gate, the two arm rigs, the lens and positional audio. */
public final class TearTimeline {
	public static final int CONTACT = 9, SNAP = 33, OPEN = 40, REST = 53;
	// The two ink frames straddle the cut. At this point the lip has reached
	// about 82% of its settled width and both arms are still moving outwards.
	public static final float CUT = SNAP + 1.1f;

	private TearTimeline() {}

	private static float ease(float start, float end, float t) {
		float u = Math.clamp((t - start) / (end - start), 0, 1);
		return u * u * (3 - 2 * u);
	}

	public static float reach(float t) {
		return ease(0, CONTACT - 1, t) * (1 - ease(OPEN + 1, REST, t));
	}

	public static float pullback(float t) {
		float left = Math.clamp((OPEN + 5 - t) / (OPEN + 5 - CUT), 0, 1);
		return 1 - left*left*left;
	}

	public static float kick(float t) {
		float elapsed = Math.max(0, t - SNAP);
		return ease(SNAP - .4f, SNAP, t) * (float)Math.exp(-elapsed*.38f) * (1 - ease(OPEN, OPEN + 4, t));
	}

	public static float grip(float t) {
		return ease(CONTACT - 3, CONTACT, t) * (1 - ease(SNAP, SNAP + 4, t));
	}

	// The seam offers resistance and springs partially shut before the hands break through.
	public static float strain(float t) {
		return (ease(CONTACT + 3, SNAP - 7, t) - .35f * ease(SNAP - 7, SNAP - 2, t)) * grip(t);
	}

	public static float split(float t) {
		return ease(SNAP - 2, SNAP + 3, t);
	}

	public static float recoil(float t) {
		return split(t) * (1 - ease(SNAP + 3, OPEN + 2, t));
	}

	public static float aperture(float t) {
		return .45f * strain(t) * (1-split(t)) + split(t) + .105f * recoil(t);
	}

	public static float spread(float t) {
		return .10f + .35f*grip(t) - .18f*strain(t) - 1.14f*aperture(t);
	}
}
