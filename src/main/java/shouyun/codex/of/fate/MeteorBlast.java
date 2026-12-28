package shouyun.codex.of.fate;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Snapshot the exposed mobs once. The advancing wave can hit each at most once. */
final class MeteorBlast {
	private final Set<Integer> pending = new HashSet<>();

	void impact(ServerLevel level, Meteor event, ServerPlayer caster) {
		Vec3 target = event.target();
		var pos = BlockPos.containing(target);
		if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null
				|| !level.getWorldBorder().isWithinBounds(pos)) return;
		for (var mob : level.getEntitiesOfClass(Mob.class, new AABB(target, target).inflate(Meteor.SHOCK),
				m -> m instanceof Enemy || m instanceof NeutralMob || m.getType().getCategory() == MobCategory.MONSTER)) {
			double distance = mob.position().distanceTo(target);
			if (distance > Meteor.SHOCK || Judgment.protectedMob(mob) || !exposed(level, mob)) continue;
			if (distance <= Meteor.CORE) strike(level, target, caster, mob, distance);
			else pending.add(mob.getId());
		}
		if (level.getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
			var core = new ItemEntity(level, target.x, target.y + 1, target.z, new ItemStack(CodexOfFate.STAR_CORE));
			core.setGlowingTag(true);
			core.setDefaultPickUpDelay();
			level.addFreshEntity(core);
		}
		if (event.crater()) MeteorCrater.begin(level, pos, caster, event.forward());
	}

	void wave(ServerLevel level, Vec3 target, ServerPlayer caster, int tick) {
		double radius = Meteor.shockRadius(tick);
		if (radius <= Meteor.CORE || pending.isEmpty()) return;
		for (var it = pending.iterator(); it.hasNext();) {
			if (level.getEntity(it.next()) instanceof Mob mob && !Judgment.protectedMob(mob)) {
				double distance = mob.position().distanceTo(target);
				if (distance > radius) continue;
				if (exposed(level, mob)) strike(level, target, caster, mob, distance);
			}
			it.remove();
		}
	}

	private static boolean exposed(ServerLevel level, Mob mob) {
		int x = mob.getBlockX(), z = mob.getBlockZ();
		var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
		return chunk != null && mob.getY() > chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
	}

	static float damage(double distance) {
		if (distance > Meteor.SHOCK) return 0;
		return (float)(distance <= Meteor.CORE ? 100 - 64 * distance / Meteor.CORE
				: 4 + 32 * (Meteor.SHOCK - distance) / (Meteor.SHOCK - Meteor.CORE));
	}

	private static void strike(ServerLevel level, Vec3 target, ServerPlayer caster, Mob mob, double distance) {
		var source = caster == null ? level.damageSources().magic() : level.damageSources().indirectMagic(caster, caster);
		if (mob.hurt(source, damage(distance)) && mob.isAlive())
			mob.knockback(2.4 - 2 * distance / Meteor.SHOCK, target.x - mob.getX(), target.z - mob.getZ());
	}
}
