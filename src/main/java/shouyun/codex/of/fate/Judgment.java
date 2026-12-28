package shouyun.codex.of.fate;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public record Judgment(int casterId, List<Impact> impacts) implements CustomPacketPayload {
	// Keep the contact point even if death removes the mob before the next frame.
	public record Impact(Vec3 feet, float width, float height) {
		private Impact(Mob mob) {
			this(mob.position(), mob.getBbWidth(), mob.getBbHeight());
		}
	}

	public static final Type<Judgment> TYPE = new Type<>(CodexOfFate.id("judgment"));
	public static final StreamCodec<RegistryFriendlyByteBuf, Judgment> CODEC =
			StreamCodec.of((buf, hit) -> {
				buf.writeVarInt(hit.casterId);
				buf.writeCollection(hit.impacts, (b, impact) -> {
					b.writeVec3(impact.feet);
					b.writeFloat(impact.width);
					b.writeFloat(impact.height);
				});
			}, buf -> new Judgment(buf.readVarInt(),
					buf.readList(b -> new Impact(b.readVec3(), b.readFloat(), b.readFloat()))));

	// During charge only IDs are needed. Clients already interpolate tracked mobs.
	public record Marks(int casterId, int[] ids) implements CustomPacketPayload {
		public static final Type<Marks> TYPE = new Type<>(CodexOfFate.id("judgment_marks"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Marks> CODEC =
				StreamCodec.of((buf, marks) -> {
					buf.writeVarInt(marks.casterId);
					buf.writeVarIntArray(marks.ids);
				}, buf -> new Marks(buf.readVarInt(), buf.readVarIntArray()));

		@Override
		public Type<Marks> type() {
			return TYPE;
		}
	}

	public static final int CHARGE = 120;
	public static final double RADIUS = 128;
	public static final double VIEW_DISTANCE = RADIUS + 32;

	@Override
	public Type<Judgment> type() {
		return TYPE;
	}

	static boolean protectedMob(Mob mob) {
		return !mob.isAlive() || mob instanceof AbstractVillager || mob.isPassenger()
				|| mob instanceof TamableAnimal pet && pet.isTame()
				|| mob instanceof AbstractHorse horse && horse.isTamed()
				|| mob instanceof OwnableEntity owned && owned.getOwnerUUID() != null;
	}

	static void execute(ServerLevel level, Player caster, Mob mob) {
		mob.hurt(level.damageSources().indirectMagic(caster, caster), Float.MAX_VALUE);
		if (mob.isAlive()) mob.kill();
	}

	private static boolean isTarget(ServerLevel level, Player caster, Mob mob) {
		if (protectedMob(mob)) return false;
		if (mob.position().subtract(caster.position()).horizontalDistanceSqr() > RADIUS * RADIUS) return false;

		// A half slab can put feet below the heightmap. Ignore tree canopies, not cave ceilings.
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, mob.getBlockX(), mob.getBlockZ());
		if (mob.getY() <= surface - 1 || mob.isInWaterOrBubble() || mob.isInLava()) return false;
		return mob.onGround() || !level.noCollision(mob, mob.getBoundingBox().move(0, -.02, 0));
	}

	private static List<Mob> targets(ServerLevel level, Player caster) {
		var p = caster.position();
		var area = new AABB(p.x - RADIUS, level.getMinBuildHeight(), p.z - RADIUS,
				p.x + RADIUS, level.getMaxBuildHeight(), p.z + RADIUS);
		return level.getEntitiesOfClass(Mob.class, area, m -> isTarget(level, caster, m));
	}

	public static void mark(ServerLevel level, Player caster) {
		var packet = new Marks(caster.getId(), targets(level, caster).stream().mapToInt(Mob::getId).toArray());
		for (var viewer : PlayerLookup.around(level, caster.position(), VIEW_DISTANCE)) {
			ServerPlayNetworking.send(viewer, packet);
		}
	}

	public static void strike(ServerLevel level, Player caster) {
		var p = caster.position();
		caster.getCooldowns().addCooldown(CodexOfFate.GRIMOIRE, 160);
		var victims = targets(level, caster);
		var packet = new Judgment(caster.getId(), victims.stream().map(Impact::new).toList());
		for (var viewer : PlayerLookup.around(level, p, VIEW_DISTANCE)) ServerPlayNetworking.send(viewer, packet);
		level.playSound(null, p.x, p.y, p.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 2, .68f);
		for (Mob mob : victims) execute(level,caster,mob);
	}
}
