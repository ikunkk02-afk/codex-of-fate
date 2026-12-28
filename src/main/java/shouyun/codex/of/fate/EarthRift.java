package shouyun.codex.of.fate;

import java.util.*;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class EarthRift extends SavedData {
	private static final Map<ServerPlayer, Integer> nextRift = new WeakHashMap<>();
	private static final Factory<EarthRift> FACTORY = new Factory<>(EarthRift::new, EarthRift::load, null);

	public static final int MAX_POINTS = 192;
	// Per dimension, shared by all casters. Duplicates count towards the sampling budget.
	private static final int SAMPLES_PER_TICK = 24576;
	private static final int CUTS_PER_TICK = 512;
	public record Point(float x, float y) {
		public double distance(Point other) { return Math.hypot(x-other.x,y-other.y); }
	}

	public record Swipe(List<Point> points, float tangent, RiftRange range) implements CustomPacketPayload {
		// A saved stroke can be decoded independently of the item registry.
		public static final Type<Swipe> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CodexOfFate.MOD_ID, "swipe_v2"));
		static final StreamCodec<RegistryFriendlyByteBuf, Swipe> CODEC = StreamCodec.of((b, s) -> {
			b.writeFloat(s.tangent);
			b.writeVarInt(s.range.distance());
			b.writeVarInt(s.range.halfWidth());
			b.writeCollection(s.points, (buf,p) -> { buf.writeFloat(p.x); buf.writeFloat(p.y); });
		}, b -> {
			float tangent = b.readFloat();
			RiftRange range = new RiftRange(b.readVarInt(), b.readVarInt());
			int count = b.readVarInt();
			if (count < 2 || count > MAX_POINTS) throw new IllegalArgumentException("Invalid stroke length");
			var points = new ArrayList<Point>(count);
			for (int i = 0; i < count; i++) points.add(new Point(b.readFloat(),b.readFloat()));
			return new Swipe(points,tangent,range);
		});
		@Override public Type<Swipe> type() { return TYPE; }

		double length() {
			if (!points.getFirst().equals(new Point(0,0)) || !(tangent > 0 && tangent <= 2)) return 0;
			double length = 0;
			for (int i = 1; i < points.size(); i++) {
				Point p = points.get(i);
				if (!(Math.abs(p.x) <= 4 && Math.abs(p.y) <= 1)) return 0;
				length += p.distance(points.get(i-1));
			}
			return length;
		}
	}

	public record Split(int id, Vec3 normal, Vec3 tangent) implements CustomPacketPayload {
		public static final Type<Split> TYPE = new Type<>(CodexOfFate.id("rift_split"));
		static final StreamCodec<RegistryFriendlyByteBuf, Split> CODEC = StreamCodec.of((b,s) -> {
			b.writeVarInt(s.id);
			b.writeVec3(s.normal);
			b.writeVec3(s.tangent);
		}, b -> new Split(b.readVarInt(),b.readVec3(),b.readVec3()));
		@Override public Type<Split> type() { return TYPE; }
	}

	public record Impact(BlockPos pos) implements CustomPacketPayload {
		public static final Type<Impact> TYPE = new Type<>(CodexOfFate.id("rift_impact"));
		static final StreamCodec<RegistryFriendlyByteBuf, Impact> CODEC =
				StreamCodec.of((b, s) -> b.writeBlockPos(s.pos), b -> new Impact(b.readBlockPos()));
		@Override public Type<Impact> type() { return TYPE; }
	}

	public record Chip(BlockPos pos, int state) {}

	// One packet per nearby viewer, regardless of how many blocks broke this tick.
	public record Rubble(List<Chip> chips) implements CustomPacketPayload {
		public static final Type<Rubble> TYPE = new Type<>(CodexOfFate.id("rubble_v2"));
		static final StreamCodec<RegistryFriendlyByteBuf, Rubble> CODEC = StreamCodec.of((b, r) ->
				b.writeCollection(r.chips, (buf, chip) -> {
					buf.writeBlockPos(chip.pos);
					buf.writeVarInt(chip.state);
				}), b -> new Rubble(b.readCollection(FriendlyByteBuf.limitValue(ArrayList::new, CUTS_PER_TICK),
						buf -> new Chip(buf.readBlockPos(), buf.readVarInt()))));
		@Override public Type<Rubble> type() { return TYPE; }
	}

	static void register() {
		PayloadTypeRegistry.playC2S().register(Swipe.TYPE, Swipe.CODEC);
		PayloadTypeRegistry.playS2C().register(Impact.TYPE, Impact.CODEC);
		PayloadTypeRegistry.playS2C().register(Split.TYPE, Split.CODEC);
		PayloadTypeRegistry.playS2C().register(Rubble.TYPE, Rubble.CODEC);
		PayloadTypeRegistry.playS2C().register(ReturningBlocks.TYPE, ReturningBlocks.CODEC);
		PayloadTypeRegistry.playS2C().register(Rewind.TYPE, Rewind.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Swipe.TYPE, (swipe, ctx) -> cast(ctx.player(), swipe));
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
			var data = get(level);
			long key = chunk.getPos().toLong();
			if (data.pending.containsKey(key)) data.active.add(key);
		});
		ServerTickEvents.END_WORLD_TICK.register(level -> get(level).tick(level));
	}

	private static EarthRift get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(FACTORY, "codex_of_fate_rifts");
	}

	private static void cast(ServerPlayer player, Swipe swipe) {
		double length = swipe.length();
		if (length < .001 || !player.mayBuild() || player.isSpectator() || !player.isAlive()
				|| !player.isUsingItem() || !Spell.RIFT.selected(player.getUseItem())
				|| player.getCooldowns().isOnCooldown(CodexOfFate.GRIMOIRE)) return;
		ServerLevel level = player.serverLevel();
		player.stopUsingItem();
		// Cool down the attack, not the book: restoration must remain accessible.
		int now = level.getServer().getTickCount();
		int remaining = nextRift.getOrDefault(player, now) - now;
		if (remaining > 0) {
			player.displayClientMessage(Component.translatable("spell.codex-of-fate.rift.cooldown", (remaining+19)/20), true);
			return;
		}
		if (!Mana.spend(player, Spell.RIFT)) return;
		nextRift.put(player, now + 160);
		level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2, .53f);
		get(level).trace(level, player, swipe);
	}

	// Surface cuts retain the original depth-in-Y save format. A slice instead stores
	// an exact voxel, so a horizontal slash cannot turn into a ground trench on reload.
	private record Cut(long packed, boolean slice) {}

	// All cuts of a cast share one transient cue. Delayed chunk loads only carve.
	private static final class Cue {
		final UUID caster;
		final long expires;
		long castAt;
		boolean fired, queued;
		RiftStroke stroke;
		int front = 1;

		Cue(UUID caster, long castAt) {
			this.caster = caster;
			this.castAt = castAt;
			this.expires = castAt+40;
		}

		void trigger(ServerLevel level, BlockPos pos) {
			if (fired || level.getGameTime() > expires) return;
			fired = true;
			var player = level.getServer().getPlayerList().getPlayer(caster);
			if (player != null && player.level() == level)
				ServerPlayNetworking.send(player, new Impact(pos));
		}
	}
	private record Scheduled(long due, Cue cue) {}
	private record History(Cue cue, RiftSnapshot snapshot) {}
	private final ArrayDeque<Cue> tracing = new ArrayDeque<>();
	private final Map<UUID, History> latest = new HashMap<>();
	private final Map<UUID, RiftWave> restoring = new HashMap<>();
	// A stroke through unloaded air isn't a new undo point until a block changes.
	private final Map<UUID, Cue> unconfirmed = new HashMap<>();
	private final Map<Long, Map<Cut, Scheduled>> pending = new HashMap<>();
	private final Set<Long> active = new LinkedHashSet<>();

	private void trace(ServerLevel level, ServerPlayer player, Swipe swipe) {
		var cue = new Cue(player.getUUID(), level.getGameTime());
		cue.stroke = new RiftStroke(player.getEyePosition(), player.getLookAngle(), player.getYRot(), swipe);
		unconfirmed.put(cue.caster, cue);
		tracing.addLast(cue);
		// Only the release can hit living targets. Terrain work may continue after a save.
		strikeMobs(level, player, cue);
		setDirty();
	}

	private static void strikeMobs(ServerLevel level, ServerPlayer player, Cue cue) {
		RiftRange range = cue.stroke.range;
		var area = player.getBoundingBox().inflate(range.distance() + range.halfWidth() + 1);
		var victims = level.getEntitiesOfClass(Mob.class,area, mob ->
				!Judgment.protectedMob(mob) && (mob instanceof Enemy || mob instanceof NeutralMob
						|| mob.getType().getCategory() == MobCategory.MONSTER));
		BlockPos nearest = null;
		double best = Double.POSITIVE_INFINITY;
		for (Mob mob : victims) {
			var box = mob.getBoundingBox();
			var cell = cue.stroke.hit(box, pos -> !level.isOutsideBuildHeight(pos)
					&& level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player, pos));
			if (cell == null) continue;
			double distance = player.distanceToSqr(mob);
			if (distance < best) {
				nearest = cell;
				best = distance;
			}
			var center = box.getCenter();
			var split = cue.stroke.splitFor(mob);
			var viewers = PlayerLookup.tracking(mob);
			Judgment.execute(level,player,mob);
			if (!mob.isAlive()) {
				for (var viewer : viewers) ServerPlayNetworking.send(viewer,split);
				level.sendParticles(ParticleTypes.CRIT,center.x,center.y,center.z,8,.3,.25,.3,.35);
			}
		}
		if (nearest != null) cue.trigger(level,nearest);
	}

	// Keep the sampling front close to the actual fracture. Do not build a second
	// large queue behind a busy chunk, or rescan all future cuts on every tick.
	private void advanceStrokes(ServerLevel level, long now) {
		int backlog = 0;
		for (long key : active) {
			backlog += pending.get(key).size();
			if (backlog >= CUTS_PER_TICK * 2) return;
		}
		int budget = SAMPLES_PER_TICK;
		long deadline = System.nanoTime() + 3_000_000L;
		for (int n = tracing.size(); n > 0 && budget > 0; n--) {
			var cue = tracing.removeFirst();
			var player = level.getServer().getPlayerList().getPlayer(cue.caster);
			if (player == null || player.level() != level || !player.isAlive() || !player.mayBuild() || player.isSpectator()) {
				tracing.addLast(cue);
				continue;
			}
			cue.front += 16;
			int used;
			do {
				used = cue.stroke.advance(Math.min(2048, budget), cue.front,
						pos -> cue.queued |= schedule(level, player, pos, now, cue));
				budget -= used;
			} while (used > 0 && budget > 0 && !cue.stroke.finished() && System.nanoTime() < deadline);
			if (cue.stroke.finished()) {
				cue.stroke = null;
				if (!cue.queued) unconfirmed.remove(cue.caster, cue);
			} else tracing.addLast(cue);
			setDirty();
			if (System.nanoTime() >= deadline) break;
		}
	}

	private boolean schedule(ServerLevel level, ServerPlayer player, BlockPos pos, long due, Cue cue) {
		if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
				|| !level.mayInteract(player,pos)) return false;
		int cx = pos.getX()>>4, cz = pos.getZ()>>4;
		long key = ChunkPos.asLong(cx,cz);
		var chunk = level.getChunkSource().getChunkNow(cx,cz);
		if (chunk != null) {
			var state = chunk.getBlockState(pos);
			if (!RiftSnapshot.canCut(state) || state.getDestroySpeed(level,pos) < 0) return false;
		}
		var cuts = pending.computeIfAbsent(key, ignored -> new LinkedHashMap<>());
		if (chunk != null) active.add(key);
		return cuts.merge(new Cut(pos.asLong(),true), new Scheduled(due,cue),
				(a,b) -> a.due <= b.due ? a : b).cue == cue;
	}

	private void tick(ServerLevel level) {
		if (!restoring.isEmpty()) tickRestorations(level);
		long now = level.getGameTime();
		if (!tracing.isEmpty()) advanceStrokes(level, now);
		if (active.isEmpty()) return;
		int budget = CUTS_PER_TICK;
		long deadline = System.nanoTime() + 4_000_000L;
		var chips = new ArrayList<Chip>();
		for (var it = active.iterator(); it.hasNext() && budget > 0;) {
			long key = it.next();
			if (level.getChunkSource().getChunkNow(ChunkPos.getX(key),ChunkPos.getZ(key)) == null) {
				it.remove();
				continue;
			}
			var columns = pending.get(key);
			for (var entries = columns.entrySet().iterator(); entries.hasNext() && budget > 0;) {
				var entry = entries.next();
				if (entry.getValue().due > now) continue;
				Cut cut = entry.getKey();
				BlockPos pos = BlockPos.of(cut.packed);
				if (!cut.slice || !level.getBlockState(pos).isAir()) {
					Cue cue = entry.getValue().cue;
					boolean destroyed = carve(level, pos, cut.slice, chips, cue);
					if (destroyed && cue != null) cue.trigger(level,pos);
				}
				entries.remove();
				setDirty();
				budget -= cut.slice ? 1 : 48;
				if ((budget & 31) == 0 && System.nanoTime() >= deadline) budget = 0;
			}
			if (columns.isEmpty()) {
				pending.remove(key);
				it.remove();
			}
		}
		if (!chips.isEmpty()) {
			for (var viewer : level.players()) {
				if (!ServerPlayNetworking.canSend(viewer, Rubble.TYPE)) continue;
				var nearby = new ArrayList<Chip>();
				for (var chip : chips) if (chip.pos.closerToCenterThan(viewer.position(), 56)) nearby.add(chip);
				if (!nearby.isEmpty()) ServerPlayNetworking.send(viewer, new Rubble(nearby));
			}
		}
	}

	private boolean carve(ServerLevel level, BlockPos column, boolean slice, List<Chip> chips, Cue cue) {
		int x = column.getX(), z = column.getZ();
		int top = slice ? column.getY() : level.getHeight(Heightmap.Types.WORLD_SURFACE,x,z)-1;
		int bottom = slice ? top : Math.max(level.getMinBuildHeight(),top-column.getY()+1);
		boolean destroyed = false;
		var pos = new BlockPos.MutableBlockPos();
		for (int y = top; y >= bottom; y--) {
			pos.set(x,y,z);
			var state = level.getBlockState(pos);
			if (!RiftSnapshot.canCut(state) || state.getDestroySpeed(level,pos) < 0) continue;
			boolean visible = y == top && cue != null && level.getGameTime() <= cue.expires + 60
					&& state.getRenderShape() == RenderShape.MODEL && state.isSolidRender(level,pos);
			if (level.setBlock(pos,Blocks.AIR.defaultBlockState(), 2 | 16 | 32)) {
				destroyed = true;
				if (visible) chips.add(new Chip(pos.immutable(), Block.getId(state)));
				if (cue != null) {
					if (unconfirmed.remove(cue.caster, cue))
						latest.put(cue.caster, new History(cue, new RiftSnapshot()));
					History history = latest.get(cue.caster);
					if (history != null && history.cue == cue) history.snapshot.record(pos, state);
				}
			}
		}
		return destroyed;
	}

	static void restore(ServerPlayer player) {
		if (!player.mayBuild() || player.isSpectator() || !player.isAlive()) return;
		ServerLevel level = player.serverLevel();
		get(level).restoreLast(level, player);
		player.getCooldowns().addCooldown(CodexOfFate.GRIMOIRE, 10);
	}

	RiftSnapshot beginRestore(UUID caster) {
		return beginRestore(caster,true);
	}

	private RiftSnapshot beginRestore(UUID caster, boolean includeRift) {
		History history = includeRift ? latest.get(caster) : null;
		Cue waiting = unconfirmed.remove(caster);
		if (history == null && waiting == null) return null;
		if (waiting != null) tracing.remove(waiting);
		if (history != null && history.cue.stroke != null) {
			tracing.remove(history.cue);
			history.cue.stroke = null;
		}
		// Stop this cast even in chunks that have never been loaded.
		for (var it = pending.entrySet().iterator(); it.hasNext();) {
			var chunk = it.next();
			chunk.getValue().values().removeIf(job -> job.cue != null &&
					(job.cue == waiting || history != null && job.cue == history.cue));
			if (chunk.getValue().isEmpty()) {
				active.remove(chunk.getKey());
				it.remove();
			}
		}
		return history == null ? new RiftSnapshot() : history.snapshot;
	}

	private void restoreLast(ServerLevel level, ServerPlayer player) {
		UUID caster = player.getUUID();
		if (restoring.containsKey(caster)) return;
		if (level.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
			var craters = CraterHistory.get(level);
			if (craters.active(caster)) return;
			var crater = craters.latest(caster);
			long riftTime = latest.containsKey(caster) ? latest.get(caster).cue.castAt : Long.MIN_VALUE;
			if (crater != null && crater.time >= riftTime) {
				// A pending stroke that hasn't cut anything must not undo an older
				// rift ahead of this crater, or cut through the rebuilt terrain.
				if (craters.start(player,crater) && unconfirmed.containsKey(caster)) {
					beginRestore(caster,false);
					setDirty();
				}
				return;
			}
		}
		if (!latest.containsKey(caster) && !unconfirmed.containsKey(caster)) {
			player.displayClientMessage(Component.translatable("spell.codex-of-fate.restore.empty"), true);
			return;
		}
		// beginRestore also cancels pending cuts, so check payment before it mutates the world.
		if (!Mana.spend(player, Spell.RESTORE)) return;
		RiftSnapshot snapshot = beginRestore(caster);
		var wave = new RiftWave(snapshot, player.getEyePosition(), pos -> loadedState(level, pos));
		setDirty();
		if (wave.finished()) finishRestore(player, wave);
		else {
			restoring.put(caster, wave);
			if (wave.focus != null)
				new Rewind(level.getGameTime(),Rewind.RIFT,0,wave.focus,List.of()).send(player);
		}
		level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, .9f);
	}

	private static BlockState loadedState(ServerLevel level, BlockPos pos) {
		var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
		return chunk == null ? null : chunk.getBlockState(pos);
	}

	private void tickRestorations(ServerLevel level) {
		for (var it = restoring.entrySet().iterator(); it.hasNext();) {
			var entry = it.next();
			var player = level.getServer().getPlayerList().getPlayer(entry.getKey());
			var history = latest.get(entry.getKey());
			var wave = entry.getValue();
			if (history == null || history.snapshot != wave.snapshot || player == null || player.level() != level
					|| !player.isAlive() || player.isSpectator() || !player.mayBuild()) {
				it.remove();
				continue;
			}
			var batch = wave.advance(pos -> loadedState(level, pos), (pos, state) ->
					level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player, pos)
					&& level.isUnobstructed(state, pos, CollisionContext.empty())
					&& level.setBlock(pos, state, 2 | 16 | 32));
			setDirty();
			if (!batch.isEmpty()) showReturn(level, wave.origin, batch);
			if (wave.finished()) {
				finishRestore(player, wave);
				it.remove();
			}
		}
	}

	static void showReturn(ServerLevel level, Vec3 origin, List<ReturningBlocks.Cell> batch) {
		showReturn(level,origin,batch,null);
	}

	static void showReturn(ServerLevel level, Vec3 origin, List<ReturningBlocks.Cell> batch, ServerPlayer director) {
		for (var viewer : level.players()) {
			if (viewer == director || !ServerPlayNetworking.canSend(viewer, ReturningBlocks.TYPE)) continue;
			var visible = new ArrayList<ReturningBlocks.Cell>();
			for (var cell : batch) {
				if (cell.state().getRenderShape() == RenderShape.MODEL
						&& cell.pos().closerToCenterThan(viewer.position(), ReturningBlocks.RANGE)) visible.add(cell);
			}
			if (!visible.isEmpty()) ServerPlayNetworking.send(viewer, new ReturningBlocks(origin, visible));
		}
	}

	private void finishRestore(ServerPlayer player, RiftWave wave) {
		boolean done = wave.snapshot.isEmpty();
		if (done) latest.remove(player.getUUID());
		player.displayClientMessage(Component.translatable(done ? "spell.codex-of-fate.restore.done"
				: "spell.codex-of-fate.restore.partial", wave.restored()), true);
		if (wave.restored() > 0)
			player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
					SoundSource.PLAYERS, .9f, 1.45f);
	}

	@Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		// Only the latest cast per player needs ownership after a restart. Older
		// cuts retain the original unowned columns/slices representation.
		Map<Cue, LongArrayList> owned = new HashMap<>();
		for (var history : latest.values()) owned.put(history.cue, new LongArrayList());
		for (var cue : unconfirmed.values()) owned.put(cue, new LongArrayList());
		for (boolean slice : new boolean[]{false,true}) {
			var pairs = new LongArrayList();
			for (var columns : pending.values()) for (var entry : columns.entrySet()) {
				if (entry.getKey().slice != slice) continue;
				var target = owned.getOrDefault(entry.getValue().cue, pairs);
				target.add(entry.getKey().packed);
				target.add(entry.getValue().due);
			}
			tag.putLongArray(slice ? "slices" : "columns",pairs.toLongArray());
		}
		ListTag histories = new ListTag();
		for (var cue : unconfirmed.values()) {
			if (owned.get(cue).isEmpty() && cue.stroke == null) continue;
			var saved = saveCue(cue);
			saved.putLongArray("slices", owned.get(cue).toLongArray());
			histories.add(saved);
		}
		for (var history : latest.values()) {
			var saved = saveCue(history.cue);
			saved.put("blocks", history.snapshot.save());
			saved.putLongArray("slices", owned.get(history.cue).toLongArray());
			histories.add(saved);
		}
		for (var cue : tracing) {
			if (owned.containsKey(cue)) continue;
			var saved = saveCue(cue);
			saved.putBoolean("older", true);
			histories.add(saved);
		}
		tag.put("history", histories);
		return tag;
	}

	private static CompoundTag saveCue(Cue cue) {
		var saved = new CompoundTag();
		saved.putUUID("caster", cue.caster);
		saved.putLong("castAt",cue.castAt);
		if (cue.stroke != null) {
			saved.put("stroke", cue.stroke.save());
			saved.putInt("front", cue.front);
			saved.putBoolean("queued", cue.queued);
		}
		return saved;
	}

	static EarthRift load(CompoundTag tag, HolderLookup.Provider registries) {
		var data = new EarthRift();
		data.loadCuts(tag.getLongArray("columns"), false, null);
		data.loadCuts(tag.getLongArray("slices"), true, null);
		var histories = tag.getList("history", Tag.TAG_COMPOUND);
		for (int i = 0; i < histories.size(); i++) {
			var saved = histories.getCompound(i);
			var cue = new Cue(saved.getUUID("caster"), Long.MIN_VALUE);
			if (saved.contains("castAt")) cue.castAt = saved.getLong("castAt");
			if (saved.contains("stroke", Tag.TAG_COMPOUND)) {
				cue.stroke = RiftStroke.load(saved.getCompound("stroke"));
				cue.front = saved.getInt("front");
				cue.queued = saved.getBoolean("queued");
				data.tracing.addLast(cue);
			}
			if (saved.getBoolean("older")) continue;
			if (saved.contains("blocks", Tag.TAG_LIST)) {
				var blocks = RiftSnapshot.load(saved.getList("blocks", Tag.TAG_COMPOUND));
				data.latest.put(cue.caster, new History(cue, blocks));
			} else data.unconfirmed.put(cue.caster, cue);
			data.loadCuts(saved.getLongArray("slices"), true, cue);
		}
		return data;
	}

	private void loadCuts(long[] pairs, boolean slice, Cue cue) {
		for (int i = 0; i+1 < pairs.length; i+=2) {
			long key = new ChunkPos(BlockPos.of(pairs[i])).toLong();
			pending.computeIfAbsent(key, ignored -> new LinkedHashMap<>())
					.put(new Cut(pairs[i],slice),new Scheduled(pairs[i+1],cue));
			active.add(key);
		}
	}
}
