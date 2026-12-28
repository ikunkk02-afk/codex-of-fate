package shouyun.codex.of.fate;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** One tick of visible blocks, sent ahead of the vanilla terrain updates. */
public record ReturningBlocks(Vec3 origin, List<Cell> cells) implements CustomPacketPayload {
	public record Cell(BlockPos pos, BlockState state) {}
	public static final int FLIGHT_TICKS = 48;
	static final int MAX_CELLS = 512;
	static final int RANGE = 64;
	public static final Type<ReturningBlocks> TYPE = new Type<>(CodexOfFate.id("returning_blocks"));
	static final StreamCodec<RegistryFriendlyByteBuf, ReturningBlocks> CODEC = StreamCodec.of((b, wave) -> {
		b.writeVec3(wave.origin);
		b.writeCollection(wave.cells, (buf, cell) -> {
			buf.writeBlockPos(cell.pos);
			buf.writeVarInt(Block.getId(cell.state));
		});
	}, b -> new ReturningBlocks(b.readVec3(), b.readCollection(
			FriendlyByteBuf.limitValue(ArrayList::new, MAX_CELLS),
			buf -> new Cell(buf.readBlockPos(), Block.stateById(buf.readVarInt())))));

	@Override public Type<ReturningBlocks> type() { return TYPE; }
}
