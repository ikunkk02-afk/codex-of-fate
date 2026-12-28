package shouyun.codex.of.fate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** A temporary, non-ticking view of the far valley. Never move the actual player or their tracking centre. */
final class StarfallChunks {
	private static final TicketType<Integer> TICKET = TicketType.create("codex_starfall", Integer::compare);
	private final int owner;
	private final ArrayList<ChunkPos> area = new ArrayList<>();
	private final ArrayDeque<ChunkPos> pending = new ArrayDeque<>();
	private int requested;

	StarfallChunks(Meteor event) {
		this(event.casterId(),event.target());
	}

	StarfallChunks(int owner, Vec3 target) {
		this.owner = owner;
		var center = new ChunkPos(BlockPos.containing(target));
		for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
			var pos = new ChunkPos(center.x+x, center.z+z);
			if (distance(pos, target) <= 182*182) area.add(pos);
		}
		area.sort(Comparator.comparingDouble(p -> distance(p, target)));
	}

	private static double distance(ChunkPos chunk, Vec3 point) {
		double x = chunk.getMiddleBlockX() - point.x, z = chunk.getMiddleBlockZ() - point.z;
		return x*x + z*z;
	}

	void prepare(ServerLevel level, ServerPlayer player) {
		var source = level.getChunkSource();
		// Distribute generation requests and full chunk packets over the casting window.
		for (int n=0; requested<area.size() && n<6; n++) {
			var pos = area.get(requested++);
			source.addRegionTicket(TICKET, pos, 0, owner);
			pending.add(pos);
		}
		int budget = 4;
		for (int n=pending.size(); n>0 && budget>0; n--) {
			var pos = pending.removeFirst();
			if (player.getChunkTrackingView().contains(pos)) continue;
			var chunk = source.getChunkNow(pos.x, pos.z);
			if (chunk == null || !chunk.isLightCorrect()) {
				pending.addLast(pos);
				continue;
			}
			player.connection.send(new ClientboundLevelChunkWithLightPacket(chunk, source.getLightEngine(), null, null));
			budget--;
		}
	}

	void release(ServerLevel level, ServerPlayer player) {
		for (int i=0; i<requested; i++) level.getChunkSource().removeRegionTicket(TICKET, area.get(i), 0, owner);
		if (player != null && player.serverLevel() == level && player.getId() == owner) {
			// Post-impact chunk refreshes can also arrive for chunks which finished loading late.
			for (int i=0; i<requested; i++) {
				var pos = area.get(i);
				if (!player.getChunkTrackingView().contains(pos))
					player.connection.send(new ClientboundForgetLevelChunkPacket(pos));
			}
		}
	}
}
