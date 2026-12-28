package shouyun.codex.of.fate;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/** A single budget per dimension. Never persist a destructive job into a later session. */
public final class MeteorCrater {
	private static final Map<ServerLevel, ArrayDeque<MeteorCrater>> jobs = new HashMap<>();
	private static GameRules.Key<GameRules.BooleanValue> rule;

	static void register() {
		boolean singlePlayer = FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;
		rule = GameRuleRegistry.register("codexMeteorCrater", GameRules.Category.UPDATES,
				GameRuleFactory.createBooleanRule(singlePlayer));
		ServerWorldEvents.UNLOAD.register((server, level) -> jobs.remove(level));
		ServerTickEvents.END_WORLD_TICK.register(MeteorCrater::tick);
		ServerTickEvents.END_WORLD_TICK.register(CraterHistory::tick);
	}

	public static boolean enabled(ServerLevel level) {
		return level.dimension() == Level.OVERWORLD && level.getGameRules().getBoolean(rule);
	}

	static boolean busy(ServerLevel level) {
		return jobs.containsKey(level);
	}

	static void begin(ServerLevel level, BlockPos center, ServerPlayer caster, Vec3 forward) {
		if (caster == null || !enabled(level) || !caster.mayBuild() || !level.mayInteract(caster, center)) return;
		jobs.computeIfAbsent(level, key -> new ArrayDeque<>()).addLast(new MeteorCrater(center, caster, forward));
	}

	private static void tick(ServerLevel level) {
		var queue = jobs.get(level);
		if (queue == null) return;
		long deadline = System.nanoTime() + 8_000_000L;
		// Most casts finish during the dust and the aerial reveal. Each chunk is an atomic batch.
		for (int i = 0; i < 3 && !queue.isEmpty(); i++) {
			var task = queue.removeFirst();
			if (task.advance(level)) queue.addLast(task);
			if (System.nanoTime() >= deadline) break;
		}
		if (queue.isEmpty()) jobs.remove(level);
	}

	private final UUID owner;
	private final int casterId;
	private final long expiry;
	private final CraterCut cut;
	private final CraterSnapshot snapshot;
	private final ArrayDeque<ChunkPos> chunks = new ArrayDeque<>();
	private int syncing;

	private MeteorCrater(BlockPos center, ServerPlayer caster, Vec3 forward) {
		owner = caster.getUUID();
		casterId = caster.getId();
		expiry = caster.level().getGameTime() + 600;
		cut = new CraterCut(center, forward);
		snapshot = new CraterSnapshot(center, caster.level().getGameTime());
		var origin = new ChunkPos(center);
		ChunkPos.rangeClosed(origin, 9).filter(cut::overlaps)
				.sorted(Comparator.comparingInt(p -> p.distanceSquared(origin))).forEach(chunks::addLast);
	}

	private boolean advance(ServerLevel level) {
		if (level.getGameTime() >= expiry) return false;
		if (chunks.isEmpty()) return syncing > 0;
		var player = level.getServer().getPlayerList().getPlayer(owner);
		if (!enabled(level) || player == null || player.getId() != casterId || player.serverLevel() != level
				|| !player.isAlive() || player.isSpectator() || !player.mayBuild()) return false;
		var pos = chunks.removeFirst();
		var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
		if (chunk == null) {
			// The cast holds temporary tickets. Revisit late chunks without blocking on generation.
			chunks.addLast(pos);
		} else if (cut.apply(level, chunk, player, snapshot)) {
			CraterHistory.get(level).record(owner, snapshot);
			syncing++;
			level.getChunkSource().getLightEngine().waitForPendingTasks(pos.x, pos.z)
					.whenCompleteAsync((ignored, error) -> {
						syncing--;
						if (level.getChunkSource().getChunkNow(pos.x, pos.z) == chunk) sync(level, chunk, player);
					}, level.getServer());
		}
		return !chunks.isEmpty() || syncing > 0;
	}

	// One vanilla packet per changed chunk, including heightmaps, block entities and light.
	// The caster may be watching from the cinematic camera outside the tracking radius.
	static void sync(ServerLevel level, LevelChunk chunk, ServerPlayer player) {
		var source = level.getChunkSource();
		var viewers = source.chunkMap.getPlayers(chunk.getPos(), false);
		var packet = new ClientboundLevelChunkWithLightPacket(chunk, source.getLightEngine(), null, null);
		for (var viewer : viewers) viewer.connection.send(packet);
		if (player != null && !viewers.contains(player) && player.serverLevel() == level
				&& level.getServer().getPlayerList().getPlayer(player.getUUID()) == player)
			player.connection.send(packet);
	}

	/** Reference depth for a 132-block valley. Each actual column scales to its own bedrock. */
	static int depth(int dx, int dz) {
		double r = Math.hypot(dx, dz);
		if (r <= Meteor.BED) return 132;
		if (r > Meteor.EDGE) return 0;
		double a = Math.atan2(dz, dx);
		double rim = Meteor.RIM + 2 * Math.sin(a * 7) + 1.2 * Math.sin(a * 15)
				+ 2.7 * Math.sin(.16 * dx + .12 * dz) * Math.cos(.19 * dz - .05 * dx);
		if (r >= rim) return 0;
		double t = (r - Meteor.BED) / (rim - Meteor.BED);
		double fault = 5 * Math.sin(.14 * dx) * Math.cos(.11 * dz) + 2 * Math.sin(.47 * (dx - dz));
		return Math.clamp(Math.round(132 * (1 - Math.pow(t, .77)) + fault * Math.sin(Math.PI * t)), 1, 131);
	}
}
