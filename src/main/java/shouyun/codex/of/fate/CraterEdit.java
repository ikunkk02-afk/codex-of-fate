package shouyun.codex.of.fate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Both directions of the spell update the same chunk metadata, once per batch. */
final class CraterEdit {
	private final ServerLevel level;
	private final LevelChunk chunk;
	private final boolean[] empty;
	private final int[] bottom = new int[256];
	private final ArrayList<BlockPos> lamps = new ArrayList<>();
	int changed;

	CraterEdit(ServerLevel level, LevelChunk chunk) {
		this.level = level;
		this.chunk = chunk;
		empty = new boolean[chunk.getSections().length];
		for (int i=0; i<empty.length; i++) empty[i] = chunk.getSection(i).hasOnlyAir();
		Arrays.fill(bottom, Integer.MAX_VALUE);
	}

	void write(BlockPos pos, BlockState from, BlockState to) {
		int x = pos.getX() & 15, z = pos.getZ() & 15, y = pos.getY();
		chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x, y & 15, z, to);
		if (PoiTypes.hasPoi(from) || PoiTypes.hasPoi(to)) level.onBlockStateChange(pos, from, to);
		if (from.getLightEmission() != to.getLightEmission()) lamps.add(pos.immutable());
		int column = (z << 4) | x;
		bottom[column] = Math.min(bottom[column], y);
		changed++;
	}

	boolean finish() {
		if (changed == 0) return false;
		var origin = chunk.getPos();
		Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR,
				Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES));
		chunk.initializeLightSources();
		chunk.setUnsaved(true);
		var light = level.getChunkSource().getLightEngine();
		for (int i=0; i<empty.length; i++) {
			boolean now = chunk.getSection(i).hasOnlyAir();
			if (now != empty[i]) light.updateSectionStatus(SectionPos.of(origin,chunk.getSectionYFromSectionIndex(i)),now);
		}
		for (int i=0; i<bottom.length; i++) {
			if (bottom[i] != Integer.MAX_VALUE)
				light.checkBlock(new BlockPos(origin.getMinBlockX()+(i&15),bottom[i],origin.getMinBlockZ()+(i>>4)));
		}
		lamps.forEach(light::checkBlock);
		return true;
	}
}
