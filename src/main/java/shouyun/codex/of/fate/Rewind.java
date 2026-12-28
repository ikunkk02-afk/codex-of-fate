package shouyun.codex.of.fate;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** Only a confirmed restoration can start a camera. The server supplies both
 * the sample destinations and the clock. No client packet edits the world. */
public record Rewind(long cast, int phase, int tick, Vec3 focus, List<ReturningBlocks.Cell> cells)
		implements CustomPacketPayload {
	public static final int CRATER = 0, RIFT = 1, STEP = 2, SEALED = 3, END = 4;
	public static final int LIFT = 48, FLIGHT = 72, SWEEP = 154, LAST = LIFT+FLIGHT+SWEEP, REVEAL = 56;
	public static final Type<Rewind> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CodexOfFate.MOD_ID,"rewind"));
	static final StreamCodec<RegistryFriendlyByteBuf, Rewind> CODEC = StreamCodec.of((b, e) -> {
		b.writeVarLong(e.cast);
		b.writeByte(e.phase);
		b.writeVarInt(e.tick);
		b.writeVec3(e.focus);
		b.writeCollection(e.cells, (buf, cell) -> {
			buf.writeBlockPos(cell.pos());
			buf.writeVarInt(Block.getId(cell.state()));
		});
	}, b -> new Rewind(b.readVarLong(), b.readUnsignedByte(), b.readVarInt(), b.readVec3(),
			b.readCollection(FriendlyByteBuf.limitValue(ArrayList::new, 64),
					buf -> new ReturningBlocks.Cell(buf.readBlockPos(), Block.stateById(buf.readVarInt())))));

	@Override public Type<Rewind> type() { return TYPE; }

	void send(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, TYPE)) ServerPlayNetworking.send(player,this);
	}

	// A linear clock per chunk makes the centre vanish too quickly. Spend more
	// time on the last, deepest columns while keeping the outer ring affordable.
	static int launch(int index, int total) {
		double u = index/(double)Math.max(1,total-1);
		return LIFT + (int)Math.round(SWEEP*(.44*u + .56*(1-Math.sqrt(1-u))));
	}
}
