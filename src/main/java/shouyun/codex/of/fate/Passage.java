package shouyun.codex.of.fate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** An individual line through a shared dimension. A save inside the fold retains both endpoints. */
public record Passage(Vec3 origin, Vec3 landing, Phase phase, long since) {
	public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION,
			ResourceLocation.fromNamespaceAndPath(CodexOfFate.MOD_ID, "fold"));
	public static final int SCALE = 8, FLOOR = 64, WINDOW = TearTimeline.OPEN + 210, LIMIT = 1800;
	public static final int CROSS = 26, EMERGE = 32;
	public static final int RIP = TearTimeline.OPEN, HANDS = TearTimeline.REST;
	public static final float CONTACT = .86f, EXIT_LIP = 1.55f;
	public enum Phase implements StringRepresentable {
		OPEN, ENTER, WALK, EXIT, ARRIVE;

		@Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
	}
	static final Codec<Passage> SAVE = RecordCodecBuilder.create(i -> i.group(
			Vec3.CODEC.fieldOf("from").forGetter(Passage::origin), Vec3.CODEC.fieldOf("to").forGetter(Passage::landing),
			StringRepresentable.fromEnum(Phase::values).fieldOf("phase").forGetter(Passage::phase),
			Codec.LONG.fieldOf("since").forGetter(Passage::since)).apply(i, Passage::new));
	static final StreamCodec<RegistryFriendlyByteBuf, Passage> WIRE = StreamCodec.of((b, route) -> {
		b.writeVec3(route.origin);
		b.writeVec3(route.landing);
		b.writeEnum(route.phase);
		b.writeVarLong(route.since);
	}, b -> new Passage(b.readVec3(), b.readVec3(), b.readEnum(Phase.class), b.readVarLong()));
	private static AttachmentType<Passage> route;
	private static SoundEvent grip, shatter, cross, release;

	private static SoundEvent effect(String name) {
		var id = CodexOfFate.id("fold." + name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	static void register() {
		grip = effect("grip");
		shatter = effect("shatter");
		cross = effect("cross");
		release = effect("release");
		route = AttachmentRegistry.create(CodexOfFate.id("passage"), b ->
				b.persistent(SAVE).syncWith(WIRE, AttachmentSyncPredicate.all()));
		// The invisible floor is shared. Never let travellers place blocks or dig under other routes.
		AttackBlockCallback.EVENT.register((p, w, hand, pos, dir) ->
				w.dimension() == LEVEL ? InteractionResult.FAIL : InteractionResult.PASS);
		UseBlockCallback.EVENT.register((p, w, hand, hit) ->
				w.dimension() == LEVEL ? InteractionResult.FAIL : InteractionResult.PASS);
		UseItemCallback.EVENT.register((p, w, hand) -> w.dimension() == LEVEL
				? InteractionResultHolder.fail(p.getItemInHand(hand)) : InteractionResultHolder.pass(p.getItemInHand(hand)));
	}

	public static Passage of(Player player) { return player.getAttached(route); }

	public Vec3 direction() { return landing.subtract(origin).multiply(1, 0, 1).normalize(); }
	public Vec3 gate() { return origin.add(direction().scale(1.55)); }
	public Vec3 start() { return new Vec3(origin.x / SCALE, FLOOR, origin.z / SCALE); }
	public double length() { return landing.subtract(origin).horizontalDistance() / SCALE; }
	public double progress(Vec3 pos) { return pos.subtract(start()).dot(direction()); }
	public double lateral(Vec3 pos) {
		var d = direction();
		return (pos.x - start().x) * d.z - (pos.z - start().z) * d.x;
	}
	public float yaw() { return (float)Math.toDegrees(Math.atan2(origin.x - landing.x, landing.z - origin.z)); }
	public long age(Player player) { return Math.max(0, player.level().getGameTime() - since); }

	// The far end has its own grip and break. Both steps across the sill use the same clock.
	public float step(float age) {
		return switch (phase) {
			case ENTER -> age;
			case EXIT -> age - RIP;
			default -> -1;
		};
	}

	public boolean emerging() { return phase == Phase.WALK || phase == Phase.ARRIVE; }

	private static void tell(ServerPlayer player, String key) {
		player.displayClientMessage(Component.translatable(Spell.PASSAGE.key + "." + key), true);
	}

	private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player, sound, SoundSource.PLAYERS, volume, pitch);
	}

	private void phase(ServerPlayer player, Phase next) {
		player.setAttached(route, new Passage(origin, landing, next, player.level().getGameTime()));
	}

	static void open(ServerPlayer player) {
		var level = player.serverLevel();
		if (level.dimension() != Level.OVERWORLD || level.getServer().getLevel(LEVEL) == null) {
			tell(player, "world");
			return;
		}
		if (!Mana.available(player, Spell.PASSAGE)) return;
		Vec3 hit = Wayfinder.aim(player);
		if (hit == null) {
			tell(player, "miss");
			return;
		}
		var path = new Passage(player.position(), hit, Phase.OPEN, level.getGameTime());
		var space = player.getBoundingBox().expandTowards(path.direction().scale(1.55)).deflate(.01);
		if (!player.onGround() || player.isSwimming() || !level.noCollision(player, space)
				|| !level.getWorldBorder().isWithinBounds(space)) {
			tell(player, "space");
			return;
		}
		player.setAttached(route, path);
		sound(player, grip, .84f, 1);
	}

	static void cancel(ServerPlayer player) {
		var path = of(player);
		if (path == null || !player.isAlive()) return;
		if (path.phase == Phase.OPEN) player.removeAttached(route);
		else if (path.phase == Phase.WALK && player.level().dimension() == LEVEL) path.leave(player, false);
	}

	static void tick(ServerPlayer player) {
		var path = of(player);
		boolean inside = player.level().dimension() == LEVEL;
		if (!player.isAlive()) {
			if (path != null) player.removeAttached(route);
			return;
		}
		if (path == null) {
			if (inside && !player.isSpectator()) rescue(player);
			return;
		}
		if (inside != (path.phase == Phase.WALK || path.phase == Phase.EXIT)
				|| !inside && player.level().dimension() != Level.OVERWORLD) {
			// An external teleport takes precedence over the route.
			player.removeAttached(route);
			return;
		}
		long time = path.age(player);
		switch (path.phase) {
			case OPEN -> path.waitAtGate(player, time);
			case ENTER -> {
				if (time == 14) sound(player, cross, .86f, 1);
				if (time >= CROSS || player.getY() < path.origin.y - 2) path.enter(player);
			}
			case WALK -> path.walk(player, time);
			case EXIT -> {
				if (time == TearTimeline.SNAP - 1) sound(player, shatter, .95f, 1.06f);
				if (time == RIP + 14) sound(player, cross, .86f, .92f);
				if (time >= RIP + CROSS) path.leave(player, true);
			}
			case ARRIVE -> {
				if (time >= EMERGE) player.removeAttached(route);
			}
		}
	}

	private void waitAtGate(ServerPlayer player, long time) {
		int slot = SelectSpell.heldSlot(player);
		if (time >= WINDOW || player.position().distanceToSqr(origin) > 36 || player.isSpectator() || player.isPassenger()
				|| slot < 0 || !Spell.PASSAGE.selected(player.getInventory().getItem(slot))) {
			player.removeAttached(route);
			return;
		}
		// The sound has a 50 ms lead-in. Cancelling during the grip never plays the break.
		if (time == TearTimeline.SNAP - 1) sound(player, shatter, 1f, 1);
		var delta = player.position().subtract(gate());
		if (time < RIP || Math.abs(delta.y) > 1.6 || delta.horizontalDistanceSqr() > CONTACT * CONTACT) return;
		var fold = player.serverLevel().getServer().getLevel(LEVEL);
		if (fold == null || !fold.getWorldBorder().isWithinBounds(start())
				|| !fold.getWorldBorder().isWithinBounds(start().add(direction().scale(length())))) {
			player.removeAttached(route);
			tell(player, "world");
			return;
		}
		if (!Mana.spend(player, Spell.PASSAGE)) {
			player.removeAttached(route);
			return;
		}
		phase(player, Phase.ENTER);
	}

	private void enter(ServerPlayer player) {
		var fold = player.serverLevel().getServer().getLevel(LEVEL);
		if (fold == null || !fold.getWorldBorder().isWithinBounds(start())) {
			player.removeAttached(route);
			tell(player, "world");
			return;
		}
		move(player, fold, start(), yaw(), 0);
		phase(player, Phase.WALK);
		sound(player, release, .57f, 1.14f);
	}

	private void walk(ServerPlayer player, long time) {
		var pos = player.position();
		double distance = progress(pos);
		double side = Math.abs(lateral(pos));
		if (time >= LIMIT || distance < -2 || side > 3 || Math.abs(pos.y - FLOOR) > 5
				|| player.isSpectator() || player.isPassenger()) {
			leave(player, false);
		} else if (time >= EMERGE && distance >= length()) {
			if (side > 1.85) {
				move(player, player.serverLevel(), start().add(direction().scale(length() - 1)), yaw(), 0);
				return;
			}
			phase(player, Phase.EXIT);
			sound(player, grip, .84f, .94f);
		}
	}

	private void leave(ServerPlayer player, boolean finish) {
		var home = player.serverLevel().getServer().overworld();
		Vec3 destination = null;
		// The overworld may have unloaded or changed while the player was walking.
		if (finish) {
			var pos = BlockPos.containing(landing);
			home.getChunkAt(pos);
			if (Wayfinder.safe(home, pos)) destination = landing;
		}
		if (destination == null) {
			var pos = BlockPos.containing(origin);
			home.getChunkAt(pos);
			destination = Wayfinder.nearby(home, pos, 4, 6);
		}
		if (destination == null) {
			rescue(player);
			return;
		}
		move(player, home, destination, yaw(), 0);
		phase(player, Phase.ARRIVE);
		sound(player, release, .74f, 1);
		if (destination != landing) tell(player, finish ? "blocked" : "back");
	}

	private static void rescue(ServerPlayer player) {
		var home = player.serverLevel().getServer().overworld();
		var pos = home.getSharedSpawnPos();
		home.getChunkAt(pos);
		Vec3 safe = Wayfinder.nearby(home, pos, 6, 8);
		if (safe == null) safe = Vec3.atBottomCenterOf(home.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos));
		move(player, home, safe, home.getSharedSpawnAngle(), 0);
		player.removeAttached(route);
		tell(player, "rescue");
	}

	private static void move(ServerPlayer player, ServerLevel world, Vec3 to, float yaw, float pitch) {
		player.stopRiding();
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
		player.teleportTo(world, to.x, to.y, to.z, yaw, pitch);
	}
}
