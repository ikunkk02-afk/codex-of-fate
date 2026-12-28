package shouyun.codex.of.fate;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.state.BlockState;

// Store one registry name + properties per distinct state, never a runtime numeric ID.
final class RiftSnapshot {
	// A wave lands in spatial order, unrelated to the order in which blocks were cut.
	private final Map<BlockState, LongOpenHashSet> groups = new HashMap<>();

	static boolean canCut(BlockState state) {
		return !state.isAir() && !state.hasBlockEntity();
	}

	void record(BlockPos pos, BlockState state) {
		groups.computeIfAbsent(state, ignored -> new LongOpenHashSet()).add(pos.asLong());
	}

	boolean isEmpty() { return groups.isEmpty(); }

	// Keep even the in-flight blocks in the save until they actually land.
	void prepare(Function<BlockPos, BlockState> current, BiConsumer<BlockPos, BlockState> launch) {
		for (var entry : groups.entrySet()) {
			for (var it = entry.getValue().iterator(); it.hasNext();) {
				BlockPos pos = BlockPos.of(it.nextLong());
				BlockState state = current.apply(pos);
				if (state == null) continue;
				if (state.isAir()) launch.accept(pos, entry.getKey());
				else it.remove();
			}
		}
		groups.values().removeIf(LongOpenHashSet::isEmpty);
	}

	// A replacement consumes the entry. An unavailable chunk or failed write can be retried.
	boolean land(BlockPos pos, BlockState original, BlockState current, BiPredicate<BlockPos, BlockState> place) {
		if (current == null) return false;
		boolean vacant = current.isAir();
		if (vacant && !place.test(pos, original)) return false;
		var positions = groups.get(original);
		positions.remove(pos.asLong());
		if (positions.isEmpty()) groups.remove(original);
		return vacant;
	}

	ListTag save() {
		ListTag list = new ListTag();
		groups.forEach((state, positions) -> {
			CompoundTag group = NbtUtils.writeBlockState(state);
			group.putLongArray("positions", positions.toLongArray());
			list.add(group);
		});
		return list;
	}

	static RiftSnapshot load(ListTag list) {
		var snapshot = new RiftSnapshot();
		for (int i = 0; i < list.size(); i++) {
			var group = list.getCompound(i);
			var state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), group);
			if (canCut(state)) snapshot.groups.put(state, new LongOpenHashSet(group.getLongArray("positions")));
		}
		return snapshot;
	}
}
