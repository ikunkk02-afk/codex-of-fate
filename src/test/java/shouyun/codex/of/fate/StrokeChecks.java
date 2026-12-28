package shouyun.codex.of.fate;

import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import shouyun.codex.of.fate.EarthRift.Point;
import shouyun.codex.of.fate.EarthRift.Swipe;

final class StrokeChecks {
	static void run() {
		var eye = new Vec3(-3.13, 64.78, -11.47);
		var range = new RiftRange(18, 4);
		var swipe = new Swipe(List.of(new Point(0, 0), new Point(1, 0)), 1, range);
		var stroke = new RiftStroke(eye, new Vec3(0, 0, 1), 0, swipe);

		// Reference raster for the original 45-degree horizontal slash facing +Z.
		var expected = new LinkedHashSet<BlockPos>();
		int count = 0;
		for (int half = 2; half <= 2 * range.distance(); half++) {
			int steps = (int)Math.ceil(Math.PI / 4 * half);
			int width = Math.min(8, Math.max(0, half - 4));
			for (int i = 0; i <= steps; i++) {
				double angle = Math.PI / 4 * (i / (double)steps);
				for (int n = -width; n <= width; n++) {
					expected.add(BlockPos.containing(eye.x - Math.sin(angle) * half * .5,
							eye.y - n * .5, eye.z + Math.cos(angle) * half * .5));
					count++;
				}
			}
		}
		verify(stroke, expected, count);

		// Steep, reversing and intersecting sectors exercise both sides of an arc.
		swipe = new Swipe(List.of(new Point(0, 0), new Point(3, .4f), new Point(-3, -.6f),
				new Point(.2f, 1), new Point(0, 0)), 1.6f, new RiftRange(19, 1));
		stroke = new RiftStroke(eye, new Vec3(-.6, -.5, .8), 37, swipe);
		expected.clear();
		count = RiftStroke.load(stroke.save()).advance(Integer.MAX_VALUE, 38, p -> expected.add(p.immutable()));
		verify(stroke, expected, count);
	}

	private static void verify(RiftStroke stroke, LinkedHashSet<BlockPos> expected, int count) {
		var actual = new LinkedHashSet<BlockPos>();
		int used = 0;
		for (int limit = 2; limit <= 2 * stroke.range.distance(); limit++) {
			while (true) {
				int cost = stroke.advance(73, limit, p -> check(actual.add(p.immutable()), "duplicate cell"));
				if (cost == 0) break;
				check(cost <= 73 + 16, "work budget");
				used += cost;
				if (used >= 1000 && used - cost < 1000) stroke = RiftStroke.load(stroke.save());
			}
			if (limit == 2) check(!stroke.finished() && !actual.isEmpty(), "inclusive radius cap");
		}
		check(stroke.finished() && used == count, "complete raw sample accounting");
		check(List.copyOf(actual).equals(List.copyOf(expected)), "same ordered cells across save");
		for (var cell : expected) {
			check(cell.equals(stroke.hit(new AABB(cell), p -> true)), "missed touched cell");
			var above = cell.above();
			check((stroke.hit(new AABB(above), p -> true) != null) == expected.contains(above),
					"adjacent voxel collision");
		}
		check(stroke.hit(new AABB(expected.getFirst()), p -> false) == null, "forbidden hit");
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}
}
