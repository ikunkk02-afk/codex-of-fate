package shouyun.codex.of.fate;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** One server clock drives charge, free fall, impact and the fading afterimage. */
public record Meteor(int casterId, Vec3 target, long startTick, int phase, Vec3 forward,
		List<Integer> heights, boolean crater) implements CustomPacketPayload {
	public static final int CAST = 120, IMPACT = 240, END = 480;
	public static final int RANGE = 210, MIN_RANGE = 156, COOLDOWN = 3600;
	public static final int START = 0, CANCEL = 1, LOCK = 2, HIT = 3;
	public static final int CORE = 56, SHOCK = 136, WAVE_TICKS = 32;
	// Nominal rim, exposed bedrock platform and outer bound of the irregular bowl.
	public static final int RIM = 112, BED = 25, EDGE = 119;
	public static final Type<Meteor> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CodexOfFate.MOD_ID, "meteor"));
	public static final StreamCodec<RegistryFriendlyByteBuf, Meteor> CODEC = StreamCodec.of((buf, event) -> {
		buf.writeVarInt(event.casterId);
		buf.writeVec3(event.target);
		buf.writeVarLong(event.startTick);
		buf.writeByte(event.phase);
		buf.writeVec3(event.forward);
		for (int height : event.heights) buf.writeInt(height);
		buf.writeBoolean(event.crater);
	}, buf -> {
		int id = buf.readVarInt();
		Vec3 target = buf.readVec3();
		long tick = buf.readVarLong();
		int phase = buf.readUnsignedByte();
		Vec3 direction = buf.readVec3();
		var heights = new java.util.ArrayList<Integer>(6);
		for (int i = 0; i < 6; i++) heights.add(buf.readInt());
		return new Meteor(id, target, tick, phase, direction, heights, buf.readBoolean());
	});

	public Meteor {
		heights = List.copyOf(heights);
		if (heights.size() != 6) throw new IllegalArgumentException("Six companion sites required");
	}

	public Vec3[] sites() {
		var sites = new Vec3[7];
		sites[0] = target;
		for (int i=1; i<7; i++) {
			var point = StarfallPath.site(target, forward, i);
			sites[i] = new Vec3(point.x, heights.get(i-1), point.z);
		}
		return sites;
	}

	private static Meteor locate(ServerLevel level, int caster, Vec3 target, long start, int phase,
			Vec3 forward, boolean crater) {
		var heights = new java.util.ArrayList<Integer>(6);
		for (int i=1; i<7; i++) {
			BlockPos site = BlockPos.containing(StarfallPath.site(target, forward, i));
			int y = surface(level, site.getX(), site.getZ());
			heights.add(y == Integer.MIN_VALUE ? (int)target.y : y);
		}
		return new Meteor(caster, target, start, phase, forward, heights, crater);
	}

	@Override public Type<Meteor> type() { return TYPE; }

	public static double shockRadius(double ticksAfterImpact) {
		double t = Math.clamp(ticksAfterImpact / WAVE_TICKS, 0, 1);
		return 4 + (SHOCK - 4) * t * (1.76 - .76 * t);
	}

	private static AttachmentType<Long> readyAt;
	private static final Map<ServerLevel, Map<UUID, Flight>> flights = new HashMap<>();

	static void register() {
		readyAt = AttachmentRegistry.create(CodexOfFate.id("meteor_ready_at"), builder ->
				builder.persistent(Codec.LONG).copyOnDeath()
						.syncWith(ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.targetOnly()));
		PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
		MeteorCrater.register();
		ServerWorldEvents.UNLOAD.register((server, level) -> flights.remove(level));
		ServerTickEvents.END_WORLD_TICK.register(level -> {
			var active = flights.get(level);
			if (active != null) active.entrySet().removeIf(e -> e.getValue().tick(level, e.getKey()));
		});
	}

	public static int remaining(Player player) {
		return Math.clamp(player.getAttachedOrElse(readyAt, 0L) - player.level().getGameTime(), 0, COOLDOWN);
	}

	static boolean following(ServerLevel level, UUID owner) {
		var active = flights.get(level);
		return active != null && active.containsKey(owner);
	}

	static boolean begin(Player player) {
		if (player.isSpectator() || !player.isAlive()) return false;
		int wait = remaining(player);
		if (wait > 0) {
			// A held Use key can repeat just after the book closes. Let the shot finish.
			if (player instanceof ServerPlayer && wait < COOLDOWN - (IMPACT - CAST))
				player.displayClientMessage(Component.translatable(Spell.METEOR.key + ".cooldown", (wait + 19) / 20), true);
			return false;
		}
		if (!Mana.available(player, Spell.METEOR)) return false;
		Level world = player.level();
		Vec3 target = world.dimensionType().hasCeiling() ? null : aim(player.getEyePosition(),
				player.getLookAngle(), player.getYRot(), (x,z) -> surface(world, x, z));
		if (target == null || !world.getWorldBorder().isWithinBounds(BlockPos.containing(target))
				|| world instanceof ServerLevel && (!world.getWorldBorder().isWithinBounds(BlockPos.containing(target.add(-140,0,-140)))
				|| !world.getWorldBorder().isWithinBounds(BlockPos.containing(target.add(140,0,140))))) {
			if (player instanceof ServerPlayer)
				player.displayClientMessage(Component.translatable(Spell.METEOR.key + ".blocked"), true);
			return false;
		}
		if (world instanceof ServerLevel level) {
			var active = flights.computeIfAbsent(level, ignored -> new HashMap<>());
			if (active.containsKey(player.getUUID())) return false;
			// Return the old view before the new flight borrows the same client cache.
			if (level.dimension()==Level.OVERWORLD) CraterHistory.get(level).detach(level,player.getUUID());
			Vec3 direction = target.subtract(player.position()).multiply(1,0,1).normalize();
			var flight = new Flight(locate(level, player.getId(), target, level.getGameTime(), START, direction,
					MeteorCrater.enabled(level) && player.mayBuild() && level.mayInteract(player, BlockPos.containing(target))));
			active.put(player.getUUID(), flight);
			flight.notifyViewers(level, START);
		}
		return true;
	}

	// getChunkNow never requests a generation ticket, even at minimum view distance.
	private static int surface(Level world, int x, int z) {
		var chunk = world.getChunkSource().getChunkNow(x >> 4, z >> 4);
		if (chunk == null) return Integer.MIN_VALUE;
		int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
		return y < world.getMinBuildHeight() ? Integer.MIN_VALUE : y + 1;
	}

	@FunctionalInterface interface Ground { int top(int x, int z); }

	static Vec3 aim(Vec3 eye, Vec3 look, float yaw, Ground ground) {
		// The inner safety distance keeps both the lip and the near satellites off the caster.
		var origin = BlockPos.containing(eye);
		int surface = ground.top(origin.getX(), origin.getZ());
		if (surface == Integer.MIN_VALUE || surface > eye.y) return null;
		Vec3 forward = Vec3.directionFromRotation(0, yaw);
		for (int distance = MIN_RANGE; distance <= RANGE; distance++) {
			BlockPos p = BlockPos.containing(eye.add(forward.scale(distance)));
			int y = ground.top(p.getX(), p.getZ());
			// Unseen terrain is surveyed with temporary tickets during the six-second charge.
			if (y == Integer.MIN_VALUE) {
				if (distance != RANGE) continue;
				y = surface;
			}
			if (distance == RANGE || look.y < 0 && eye.y + look.y * distance / Math.max(.001,look.horizontalDistance()) <= y)
				return new Vec3(p.getX() + .5, y, p.getZ() + .5);
		}
		return null;
	}

	static void cancel(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		var active = flights.get(level);
		if (active == null) return;
		Flight flight = active.get(player.getUUID());
		if (flight != null && flight.event.phase == START) {
			active.remove(player.getUUID());
			flight.chunks.release(level, player);
			flight.notifyViewers(level, CANCEL);
		}
	}

	// Called only on vanilla's finishUsingItem, never by the client or by a timer.
	static void commit(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		var active = flights.get(level);
		if (active == null) return;
		Flight flight = active.get(player.getUUID());
		if (flight == null || flight.event.phase != START || flight.event.casterId != player.getId()) return;
		BlockPos pos = BlockPos.containing(flight.event.target);
		int y = surface(level, pos.getX(), pos.getZ());
		if (!player.isAlive() || player.isSpectator() || remaining(player) > 0
				|| y == Integer.MIN_VALUE
				|| !level.getWorldBorder().isWithinBounds(pos) || !Mana.spend(player, Spell.METEOR)) {
			if (y == Integer.MIN_VALUE) player.displayClientMessage(Component.translatable(Spell.METEOR.key + ".blocked"), true);
			cancel(player);
			return;
		}
		var event = flight.event;
		flight.event = locate(level, event.casterId, new Vec3(event.target.x, y, event.target.z), event.startTick,
				START, event.forward, event.crater && MeteorCrater.enabled(level) && player.mayBuild());
		player.setAttached(readyAt, level.getGameTime() + COOLDOWN);
		flight.notifyViewers(level, LOCK);
	}

	private static final class Flight {
		Meteor event;
		final Set<Integer> viewers = new HashSet<>();
		final MeteorBlast blast = new MeteorBlast();

		final StarfallChunks chunks;

		Flight(Meteor event) {
			this.event = event;
			chunks = new StarfallChunks(event);
		}

		void notifyViewers(ServerLevel level, int phase) {
			boolean changed = phase != event.phase;
			if (changed) event = new Meteor(event.casterId, event.target, event.startTick, phase, event.forward, event.heights, event.crater);
			for (var viewer : level.players()) {
				int id = viewer.getId();
				if (viewer.position().distanceToSqr(event.target) > 384 * 384 && !viewers.contains(id)) continue;
				if (viewers.add(id) || changed) ServerPlayNetworking.send(viewer, event);
			}
		}

		boolean tick(ServerLevel level, UUID owner) {
			var player = level.getServer().getPlayerList().getPlayer(owner);
			if (player != null && (player.serverLevel() != level || player.isSpectator()
					|| !player.isAlive() || player.getId() != event.casterId)) player = null;
			int age = (int)(level.getGameTime() - event.startTick);
			if (event.phase == START && (player == null || !player.isUsingItem()
					|| !Spell.METEOR.selected(player.getUseItem()) || age > CAST + 2)) {
				chunks.release(level, level.getServer().getPlayerList().getPlayer(owner));
				notifyViewers(level, CANCEL);
				return true;
			}
			if (age >= 16 && age < IMPACT && player != null) chunks.prepare(level, player);
			if (event.phase == LOCK && age >= IMPACT) {
				event = locate(level, event.casterId, event.target, event.startTick, LOCK, event.forward,
						event.crater && MeteorCrater.enabled(level) && player != null && player.mayBuild());
				notifyViewers(level, HIT);
				blast.impact(level, event, player);
			} else if (age % 10 == 0 && age < IMPACT) {
				notifyViewers(level, event.phase);
			}
			if (event.phase == HIT && age <= IMPACT + WAVE_TICKS) blast.wave(level, event.target, player, age - IMPACT);
			if (age < END - 1 || MeteorCrater.busy(level) && age < IMPACT + 640) return false;
			chunks.release(level, level.getServer().getPlayerList().getPlayer(owner));
			return true;
		}
	}
}
