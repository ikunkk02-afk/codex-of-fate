package shouyun.codex.of.fate;

/**
 * Game ticks and continuous animation coordinates. GPU uniforms, poses and
 * camera curves share one score. The server only needs its delivery tick.
 */
public final class RiteTimeline {
	public static final int DELIVERY = 800;
	public static final int EYE_OPEN = 282;
	public static final int BOOK_IN_HAND = 540;
	private record Cue(int tick, int frame) {}

	private static final Cue[] CUES = {
		new Cue(0, 0),
		new Cue(16, 12), new Cue(30, 22), new Cue(41, 32), new Cue(61, 42), // thunder
		new Cue(98, 57), new Cue(160, 78), // rain, first soul
		new Cue(207, 126), new Cue(248, 150), // braziers
		new Cue(260, 154), new Cue(360, 218), // three ranks emerge
		new Cue(391, 246), new Cue(425, 279), new Cue(430, EYE_OPEN), // sky opens
		new Cue(460, 297), new Cue(518, 335), new Cue(545, 352), // levitate, extract
		new Cue(565, 366), new Cue(613, 398), new Cue(629, 406), // drain, discharge
		new Cue(663, 441), new Cue(681, 455), new Cue(690, 461), // fusion, settle
		new Cue(714, 481), new Cue(737, 500), new Cue(746, 504), // turn, clasp, blink
		new Cue(765, 510), new Cue(DELIVERY, BOOK_IN_HAND), new Cue(DELIVERY + 30, 570)
	};

	// Snap open on the sonic hit even at high frame rates. Only the closing is gradual.
	public static float aperture(float frame) {
		if (frame<EYE_OPEN) return 0;
		float u=Math.clamp((frame-478)/22,0,1);
		return 1-u*u*(3-2*u);
	}

	private static float slope(int i) {
		Cue a = CUES[i], b = CUES[i + 1];
		return (float)(b.frame - a.frame) / (b.tick - a.tick);
	}

	private static float tangent(int i) {
		if (i == 0) return slope(0);
		if (i == CUES.length - 1) return slope(i - 1);
		float l = slope(i - 1), r = slope(i);
		return 2 * l * r / (l + r);
	}

	// Monotone cubic interpolation prevents a velocity jump at each cue and
	// never reverses the order of closely spaced particle or sound triggers.
	public static float frame(float ticks) {
		if (ticks <= 0) return 0;
		for (int i = 0; i + 1 < CUES.length; i++) {
			Cue a = CUES[i], b = CUES[i + 1];
			if (ticks > b.tick) continue;
			int width = b.tick - a.tick;
			float u = (ticks - a.tick) / width;
			return a.frame + (b.frame - a.frame) * (u * u * (3 - 2 * u))
					+ width * u * (1-u) * ((1-u) * tangent(i) - u * tangent(i + 1));
		}
		return CUES[CUES.length - 1].frame;
	}

	private RiteTimeline() {}
}
