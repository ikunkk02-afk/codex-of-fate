package shouyun.codex.of.fate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import shouyun.codex.of.fate.ReturningBlocks.Cell;

/** Transient timing only. The snapshot remains the authority across saves and interruptions. */
final class RiftWave {
	private static final int SPREAD = 64;
	final RiftSnapshot snapshot;
	final Vec3 origin;
	final Vec3 focus;
	private final List<ArrayDeque<Cell>> waves = new ArrayList<>();
	private final ArrayDeque<List<Cell>> flying = new ArrayDeque<>();
	private int age, nextRing, restored;

	RiftWave(RiftSnapshot snapshot, Vec3 origin, Function<BlockPos, BlockState> current) {
		this.snapshot = snapshot;
		this.origin = origin;
		var cells = new ArrayList<Cell>();
		snapshot.prepare(current, (pos, state) -> cells.add(new Cell(pos, state)));
		double x=0, y=0, z=0;
		int visible=0;
		for (Cell cell : cells) {
			if (!cell.pos().closerToCenterThan(origin,32)) continue;
			x+=cell.pos().getX()+.5;
			y+=cell.pos().getY()+.5;
			z+=cell.pos().getZ()+.5;
			visible++;
		}
		focus = visible == 0 ? null : new Vec3(x/visible,y/visible,z/visible);
		double first = Double.POSITIVE_INFINITY, last = Double.NEGATIVE_INFINITY;
		for (Cell cell : cells) {
			double d = distance(cell.pos());
			first = Math.min(first, d);
			last = Math.max(last, d);
		}
		double rate = Math.min(4, SPREAD / Math.max(1, last - first));
		for (Cell cell : cells) {
			int delay = (int)((distance(cell.pos()) - first) * rate) + (int)(cell.state().getSeed(cell.pos()) & 3);
			while (waves.size() <= delay) waves.add(new ArrayDeque<>());
			waves.get(delay).add(cell);
		}
	}

	// Bias the front towards foundations, so the surface closes over the lower layers.
	private double distance(BlockPos pos) {
		double x = pos.getX() + .5 - origin.x, y = pos.getY() + .5 - origin.y, z = pos.getZ() + .5 - origin.z;
		return Math.sqrt(x*x + z*z + .3*y*y) + 1.42*y;
	}

	int restored() { return restored; }

	boolean finished() { return nextRing == waves.size() && flying.isEmpty(); }

	// Even if a large ring needs several ticks, each batch keeps its full flight time.
	List<Cell> advance(Function<BlockPos, BlockState> current, BiPredicate<BlockPos, BlockState> place) {
		if (age++ >= ReturningBlocks.FLIGHT_TICKS) {
			for (Cell cell : flying.removeFirst()) {
				if (snapshot.land(cell.pos(), cell.state(), current.apply(cell.pos()), place)) restored++;
			}
		}
		if (nextRing == waves.size()) return List.of();
		var ring = waves.get(nextRing);
		var batch = new ArrayList<Cell>(Math.min(ring.size(), ReturningBlocks.MAX_CELLS));
		while (!ring.isEmpty() && batch.size() < ReturningBlocks.MAX_CELLS) batch.add(ring.removeFirst());
		if (ring.isEmpty()) nextRing++;
		flying.addLast(batch);
		return batch;
	}
}
