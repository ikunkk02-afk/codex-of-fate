package shouyun.codex.of.fate;

public record RiftRange(int distance, int halfWidth) {
	public static final int MAX_DISTANCE = 256, MAX_HALF_WIDTH = 4;
	public static final RiftRange DEFAULT = new RiftRange(32, 1);

	public RiftRange {
		distance = Math.clamp(distance, 1, MAX_DISTANCE);
		halfWidth = Math.clamp(halfWidth, 0, MAX_HALF_WIDTH);
	}

	public int width() { return 2 * halfWidth + 1; }
}
