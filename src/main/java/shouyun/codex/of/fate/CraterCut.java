package shouyun.codex.of.fate;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Chunk-local edits keep large casts off the single-block packet and neighbor-update paths. */
final class CraterCut {
	private static final double[] FLOWS = {-2.77, -2.01, -1.19, -.37, .22, 1.42, 2.35};
	private static final int[] SCARS = {11, 9, 10, 11};
	private final BlockPos center;
	private final BlockPos[] sites = new BlockPos[SCARS.length];

	CraterCut(BlockPos center, Vec3 forward) {
		this.center = center;
		// Two late fragments land inside the main bowl. The first four leave separate pits.
		for (int i = 0; i < sites.length; i++)
			sites[i] = BlockPos.containing(StarfallPath.site(Vec3.atBottomCenterOf(center), forward, i + 1));
	}

	boolean overlaps(ChunkPos chunk) {
		if (intersects(chunk, center, Meteor.EDGE)) return true;
		for (int i = 0; i < sites.length; i++)
			if (intersects(chunk, sites[i], SCARS[i])) return true;
		return false;
	}

	private static boolean intersects(ChunkPos chunk, BlockPos pos, int radius) {
		int dx = pos.getX() - Math.clamp(pos.getX(), chunk.getMinBlockX(), chunk.getMaxBlockX());
		int dz = pos.getZ() - Math.clamp(pos.getZ(), chunk.getMinBlockZ(), chunk.getMaxBlockZ());
		return dx * dx + dz * dz <= radius * radius;
	}

	boolean apply(ServerLevel level, LevelChunk chunk, ServerPlayer caster, CraterSnapshot snapshot) {
		var origin = chunk.getPos();
		var edit = new CraterEdit(level, chunk);
		var patch = snapshot.new Patch();
		var pos = new BlockPos.MutableBlockPos();
		for (int z = origin.getMinBlockZ(); z <= origin.getMaxBlockZ(); z++)
			for (int x = origin.getMinBlockX(); x <= origin.getMaxBlockX(); x++)
				column(level, chunk, caster, x, z, pos, edit, patch);
		if (!edit.finish()) return false;
		patch.commit(origin);
		return true;
	}

	private void column(ServerLevel level, LevelChunk chunk, ServerPlayer caster, int x, int z,
			BlockPos.MutableBlockPos pos, CraterEdit edit, CraterSnapshot.Patch patch) {
		int dx = x - center.getX(), dz = z - center.getZ();
		int depth = MeteorCrater.depth(dx, dz);
		int scar = depth == 0 ? scarDepth(x, z) : 0;
		if (depth == 0 && scar == 0) return;
		int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
		int min = level.getMinBuildHeight();
		int bed = Math.min(top, min + 15);
		while (bed >= min && !chunk.getBlockState(pos.set(x, bed, z)).is(Blocks.BEDROCK)) bed--;
		// Custom void generators and columns that have lost their foundation are never excavated.
		if (bed < min || top <= bed) return;
		int surface = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		int floor = floor(surface, bed, depth, scar);
		boolean lava = depth > 9 && floor > bed + 3 && channel(dx, dz);
		int base = Math.max(bed + 1, floor - 3);
		for (int y = top; y >= base; y--) {
			pos.set(x, y, z);
			var old = chunk.getBlockState(pos);
			if (old.isAir() && y > floor) continue;
			if (old.is(Blocks.BEDROCK) || old.hasBlockEntity() || old.getDestroySpeed(level, pos) < 0
					|| !level.mayInteract(caster, pos)) break;
			var state = y > floor ? Blocks.AIR.defaultBlockState() : crust(x, y, z, lava, floor - y);
			if (old == state) continue;
			patch.record(pos, old, state);
			edit.write(pos, old, state);
		}
	}

	static int floor(int surface, int bed, int depth, int scar) {
		int removal = scar > 0 ? scar : (int)Math.ceil((surface - bed) * depth / 132.0);
		return Math.max(surface - removal, bed);
	}

	int scarDepth(int x, int z) {
		for (int i = 0; i < sites.length; i++) {
			int dx = sites[i].getX() - x, dz = sites[i].getZ() - z;
			double d = (dx * dx + dz * dz) / (double)(SCARS[i] * SCARS[i]);
			if (d < 1) return (int)Math.ceil((SCARS[i] > 10 ? 8 : 7) * (1 - d));
		}
		return 0;
	}

	// Seven sinuous, occasionally forked seams. Stop short of the central bedrock platform.
	static boolean channel(int x, int z) {
		double r = Math.hypot(x, z);
		for (int i = 0; i < FLOWS.length; i++) {
			double a = FLOWS[i] + .071 * Math.sin(r * .106 + i) + .115 * Math.cos(.083 * r + i * 2.7);
			double c = Math.cos(a), s = Math.sin(a);
			if (x * c + z * s <= 0) continue;
			double cross = x * s - z * c + .49 * Math.sin(.73 * r + i);
			if (Math.abs(cross) < 1.1 + .33 * (i % 3) + .28 * Math.sin(.37 * r + i)) return true;
			double p = (r - 27 - i * 3) / 23;
			if (i % 3 != 0 && p > 0 && p < 1 && Math.abs(cross + 5 * Math.sin(p * Math.PI)) < .85) return true;
		}
		return false;
	}

	private static BlockState crust(int x, int y, int z, boolean lava, int layer) {
		if (lava) return (layer < 2 ? Blocks.LAVA : Blocks.MAGMA_BLOCK).defaultBlockState();
		int hash = (x * 73428767) ^ (z * 912931) ^ (y * 438289);
		return switch ((hash ^ hash >>> 9) & 7) {
			case 0 -> Blocks.TUFF.defaultBlockState();
			case 1, 2 -> Blocks.BLACKSTONE.defaultBlockState();
			case 3, 4 -> Blocks.BASALT.defaultBlockState();
			default -> Blocks.SMOOTH_BASALT.defaultBlockState();
		};
	}
}
