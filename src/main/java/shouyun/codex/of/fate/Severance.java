package shouyun.codex.of.fate;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

/** A paid interval of Deathmark follows the caster. Only confirmed hits go to clients. */
public record Severance(Vec3 source, int beat, boolean casterView, List<Mark> marks) implements CustomPacketPayload {
	public record Mark(int id, boolean lethal) {}

	public static final int RADIUS = 14, INTERVAL = 10, ACCENT = 7;
	// The sixteen blade directions occupy only the low nibble of the existing beat byte.
	private static final int CASTER_VIEW = 0x10;
	public static final ResourceKey<DamageType> BLADE = ResourceKey.create(Registries.DAMAGE_TYPE,
			ResourceLocation.fromNamespaceAndPath(CodexOfFate.MOD_ID, "deathmark"));
	public static final Type<Severance> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CodexOfFate.MOD_ID, "severance"));
	public static final StreamCodec<RegistryFriendlyByteBuf, Severance> CODEC = StreamCodec.of((buf, event) -> {
		buf.writeVec3(event.source);
		buf.writeByte(event.beat | (event.casterView ? CASTER_VIEW : 0));
		buf.writeCollection(event.marks, (b, mark) -> {
			b.writeVarInt(mark.id);
			b.writeBoolean(mark.lethal);
		});
	}, buf -> {
		Vec3 source = buf.readVec3();
		int flags = buf.readUnsignedByte();
		return new Severance(source, flags & 15, (flags & CASTER_VIEW) != 0,
				buf.readList(b -> new Mark(b.readVarInt(), b.readBoolean())));
	});

	@Override public Type<Severance> type() { return TYPE; }

	static boolean inRange(Vec3 source, Vec3 feet) {
		return source.distanceToSqr(feet) <= RADIUS * RADIUS;
	}

	static boolean exposed(float health, float maxHealth) {
		return health > 0 && health < maxHealth * .25f;
	}

	// Three quick cuts, a double-strength fourth, then room for it to land.
	static int damage(int ticks) {
		int phase = ticks % INTERVAL;
		if ((phase & 1) == 0 || phase > ACCENT) return 0;
		int power = ticks < INTERVAL ? 2 : ticks < 2 * INTERVAL ? 3 : 5;
		return phase == ACCENT ? 2 * power : power;
	}

	static int beat(int ticks) {
		return (ticks / INTERVAL % 4) * 4 + Math.min(ticks % INTERVAL, ACCENT) / 2;
	}

	public boolean heavy() { return (beat & 3) == 3; }

	private static boolean target(ServerPlayer caster, Mob mob) {
		return (mob instanceof Enemy || mob.getType().getCategory() == MobCategory.MONSTER)
				&& inRange(caster.position(), mob.position()) && !Judgment.protectedMob(mob)
				&& !mob.isInvulnerable() && !caster.isAlliedTo(mob);
	}

	static void channel(ServerLevel level, ServerPlayer caster, int ticks) {
		// Pay before even a single low-health check, including on a quick tap.
		if (!caster.isAlive() || caster.isSpectator() || ticks < 0
				|| ticks % INTERVAL == 0 && !Mana.spend(caster, Spell.SEVERANCE)) {
			caster.stopUsingItem();
			return;
		}

		int damage = damage(ticks);
		var area = caster.getBoundingBox().inflate(RADIUS);
		var candidates = level.getEntitiesOfClass(Mob.class, area,
				m -> (damage > 0 || exposed(m.getHealth(), m.getMaxHealth())) && target(caster, m));
		if (candidates.isEmpty()) return;

		var hits = new ArrayList<Mark>();
		var blade = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
				.getHolderOrThrow(BLADE), caster, caster);
		for (var mob : candidates) {
			if (!mob.isAlive()) continue;
			if (!exposed(mob.getHealth(), mob.getMaxHealth())) {
				if (damage == 0 || !mob.hurt(blade, damage)) continue;
			}
			// Use actual health after absorption, resistance and other damage hooks.
			if (exposed(mob.getHealth(), mob.getMaxHealth())) Judgment.execute(level, caster, mob);
			hits.add(new Mark(mob.getId(), !mob.isAlive()));
		}
		if (hits.isEmpty()) return;

		var event = new Severance(caster.position(), beat(ticks), false, hits);
		for (var viewer : PlayerLookup.around(level, caster.position(), 64)) {
			ServerPlayNetworking.send(viewer, viewer == caster
					? new Severance(event.source, event.beat, true, hits) : event);
		}
	}
}
