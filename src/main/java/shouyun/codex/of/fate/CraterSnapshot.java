package shouyun.codex.of.fate;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** One impact, including its satellite pits. Store only writes, never whole chunks.
 * A column of hundreds of stone blocks usually needs just a few vertical runs.
 * Palette entries are registry names and properties, not session-specific numeric IDs.
 */
final class CraterSnapshot {
	final BlockPos center;
	final long time;
	private final Map<BlockState,Integer> indices = new IdentityHashMap<>();
	private final List<BlockState> palette = new ArrayList<>();
	private final Map<ChunkPos,int[]> chunks = new HashMap<>();

	CraterSnapshot(BlockPos center, long time) {
		this.center = center;
		this.time = time;
	}

	private int id(BlockState state) {
		return indices.computeIfAbsent(state, key -> {
			palette.add(key);
			return palette.size()-1;
		});
	}

	// [signed top Y | local Z,X, length, original state, impact state]
	// Runs are consecutive and descending. Gaps, including natural caves, are never filled in.
	final class Patch {
		private final IntArrayList runs = new IntArrayList();
		private BlockState before, after;

		void record(BlockPos pos, BlockState original, BlockState impact) {
			int top = pos.getY()<<8 | (pos.getZ()&15)<<4 | (pos.getX()&15);
			int i = runs.size()-4;
			if (before == original && after == impact && runs.getInt(i) - (runs.getInt(i+1)<<8) == top) {
				runs.set(i+1,runs.getInt(i+1)+1);
				return;
			}
			runs.add(top);
			runs.add(1);
			runs.add(id(original));
			runs.add(id(impact));
			before = original;
			after = impact;
		}

		void commit(ChunkPos pos) {
			if (runs.isEmpty()) chunks.remove(pos);
			else chunks.put(pos, runs.toIntArray());
		}
	}

	List<ChunkPos> positions() { return new ArrayList<>(chunks.keySet()); }
	boolean isEmpty() { return chunks.isEmpty(); }

	boolean overlaps(CraterSnapshot other) {
		return !java.util.Collections.disjoint(chunks.keySet(),other.chunks.keySet());
	}

	// One snow layer has no collision. Thicker snow, fluids and harmful plants
	// still require clearance, even if an animal could normally walk over them.
	static boolean requiresClearance(BlockState state) {
		if (state.is(Blocks.SNOW)) return state.getValue(SnowLayerBlock.LAYERS) > 1;
		if (state.is(Blocks.SUNFLOWER)) return false;
		return !state.isAir() && !state.is(Blocks.SHORT_GRASS) && !state.is(Blocks.TALL_GRASS)
				&& (!(state.getBlock() instanceof FlowerBlock) || state.is(Blocks.WITHER_ROSE));
	}

	record Footing(BlockPos pos, BlockState original, BlockState impact) {}

	// Only offer a lift if this very batch would entomb the mob. Use the highest
	// returning block under its footprint, which can span several columns.
	Footing footing(ChunkPos chunk, AABB body) {
		int[] runs = chunks.get(chunk);
		boolean obstructed = false;
		Footing top = null;
		for (int i=0; i<runs.length; i+=4) {
			int cell = runs[i], y = cell>>8;
			int x = chunk.getMinBlockX()+(cell&15), z = chunk.getMinBlockZ()+((cell>>4)&15);
			if (body.minY >= y+1 || body.minX >= x+1 || body.maxX <= x
					|| body.minZ >= z+1 || body.maxZ <= z) continue;
			var original = palette.get(runs[i+2]);
			if (!requiresClearance(original)) continue;
			if (body.maxY > y+1-runs[i+1]) obstructed = true;
			if (top == null || top.pos.getY() < y)
				top = new Footing(new BlockPos(x,y,z),original,palette.get(runs[i+3]));
		}
		return obstructed ? top : null;
	}

	// Check the whole space to be filled before launching the wave. A collision
	// test per block alone could leave someone sealed in a two-block air pocket.
	boolean contains(AABB body) {
		for (var entry : chunks.entrySet()) {
			var chunk = entry.getKey();
			int x = chunk.getMinBlockX(), z = chunk.getMinBlockZ();
			if (body.maxX <= x || body.minX >= x+16 || body.maxZ <= z || body.minZ >= z+16) continue;
			int[] runs = entry.getValue();
			for (int i=0; i<runs.length; i+=4) {
				int cell = runs[i], px = x+(cell&15), pz = z+((cell>>4)&15), end = (cell>>8)+1;
				if (body.intersects(px,end-runs[i+1],pz,px+1,end,pz+1)
						&& requiresClearance(palette.get(runs[i+2]))) return true;
			}
		}
		return false;
	}

	static boolean replaceable(BlockState current, BlockState expected) {
		if (current.hasBlockEntity()) return false;
		if (current == expected) return true;
		// A flowing edge can advance into a mined column. Keep new source blocks and builds.
		return expected.isAir() && (current.isAir() || current.getBlock() instanceof LiquidBlock
				&& !current.getFluidState().isSource());
	}

	@FunctionalInterface
	interface Visit {
		/** True consumes this entry. False retains it for a later cast. The position is reused. */
		boolean apply(BlockPos pos, BlockState before, BlockState after);
	}

	void restore(ChunkPos chunk, Visit write) {
		int[] runs = chunks.get(chunk);
		var pending = new Patch();
		var pos = new BlockPos.MutableBlockPos();
		for (int i=0; i<runs.length; i+=4) {
			int top = runs[i], x = chunk.getMinBlockX()+(top&15), z = chunk.getMinBlockZ()+((top>>4)&15);
			BlockState before = palette.get(runs[i+2]), after = palette.get(runs[i+3]);
			for (int j=0; j<runs[i+1]; j++) {
				pos.set(x,(top>>8)-j,z);
				if (!write.apply(pos,before,after)) pending.record(pos,before,after);
			}
		}
		pending.commit(chunk);
	}

	// Only a sample of the original surface needs a client-side flying block.
	List<ReturningBlocks.Cell> surface(ChunkPos chunk) {
		return surface(chunk,0x33);
	}

	List<ReturningBlocks.Cell> surface(ChunkPos chunk, int mask) {
		var result = new ArrayList<ReturningBlocks.Cell>();
		int[] runs = chunks.get(chunk);
		int last = -1;
		for (int i=0; i<runs.length; i+=4) {
			int top = runs[i], column = top&255;
			if (column == last) continue;
			last = column;
			// Jitter one landing per 2x2 (cinematic) or 4x4 (local) tile.
			// Every column in a tile must use the same offset to bound the packet.
			int tile = (column & ~mask) + 257*chunk.hashCode();
			int offset = Integer.rotateLeft(tile*0x9e3779b9,13);
			if (((column^offset)&mask) != 0) continue;
			var pos = new BlockPos(chunk.getMinBlockX()+(top&15), top>>8, chunk.getMinBlockZ()+(column>>4));
			result.add(new ReturningBlocks.Cell(pos,palette.get(runs[i+2])));
		}
		return result;
	}

	CompoundTag save() {
		var tag = new CompoundTag();
		tag.putLong("center",center.asLong());
		tag.putLong("time",time);
		var states = new ListTag();
		for (var state : palette) states.add(NbtUtils.writeBlockState(state));
		tag.put("states",states);
		var patches = new ListTag();
		chunks.forEach((chunk,runs) -> {
			var entry = new CompoundTag();
			entry.putLong("pos",chunk.toLong());
			entry.putIntArray("runs",runs);
			patches.add(entry);
		});
		tag.put("chunks",patches);
		return tag;
	}

	static CraterSnapshot load(CompoundTag tag) {
		var snapshot = new CraterSnapshot(BlockPos.of(tag.getLong("center")),tag.getLong("time"));
		var states = tag.getList("states",Tag.TAG_COMPOUND);
		for (int i=0; i<states.size(); i++) {
			var state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(),states.getCompound(i));
			snapshot.indices.put(state,i);
			snapshot.palette.add(state);
		}
		var patches = tag.getList("chunks",Tag.TAG_COMPOUND);
		for (int i=0; i<patches.size(); i++) {
			var entry = patches.getCompound(i);
			int[] runs = entry.getIntArray("runs");
			if (runs.length == 0 || runs.length%4 != 0) continue;
			boolean valid = true;
			for (int j=0; j<runs.length; j+=4) {
				if (runs[j+1] <= 0 || runs[j+1] > 4096 || runs[j+2]<0 || runs[j+2]>=states.size()
						|| runs[j+3]<0 || runs[j+3]>=states.size()) {
					valid = false;
					break;
				}
			}
			if (valid) snapshot.chunks.put(new ChunkPos(entry.getLong("pos")),runs);
		}
		return snapshot;
	}
}
