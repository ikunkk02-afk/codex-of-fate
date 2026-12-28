package shouyun.codex.of.fate;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;

/** Temporary modifiers coexist with potions, sprinting and equipment, and never enter player NBT. */
public final class Shadow {
	public static final int HOLD = 8, DURATION = 200;
	public static final double SPEED_BONUS = 1.2;
	private static final ResourceLocation ID = CodexOfFate.id("shadow");
	private record Charge(long start, int slot) {}
	private static AttachmentType<Charge> charging;
	private static AttachmentType<Long> until;

	static void register() {
		charging = AttachmentRegistry.create(CodexOfFate.id("shadow_charge"));
		until = AttachmentRegistry.create(ID, b -> b.syncWith(ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all()));
		ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> {
			release(player);
			if (player.hasAttached(until)) stop(player);
		});
	}

	public static int remaining(Player player) {
		Long end = player.getAttached(until);
		return end == null ? 0 : Math.clamp(end - player.level().getGameTime(), 0, DURATION);
	}

	public static boolean active(Entity entity) {
		return entity instanceof Player player && player.hasAttached(until);
	}

	static void hold(ServerPlayer player, int slot) {
		if (!player.hasAttached(charging) && Mana.available(player, Spell.SHADOW))
			player.setAttached(charging, new Charge(player.level().getGameTime(), slot));
	}

	static void release(ServerPlayer player) {
		player.removeAttached(charging);
	}

	static void tick(ServerPlayer player) {
		if (active(player)) {
			if (!player.isAlive() || player.isSpectator() || remaining(player) == 0) stop(player);
			return;
		}
		var charge = player.getAttached(charging);
		if (charge == null) return;
		if (!TravelCast.ready(player, charge.slot, Spell.SHADOW)) {
			release(player);
			return;
		}
		long now = player.level().getGameTime();
		if (now - charge.start < HOLD) return;
		release(player);
		if (!Mana.spend(player, Spell.SHADOW)) return;
		player.setAttached(until, now + DURATION);
		player.getAttribute(Attributes.MOVEMENT_SPEED).addOrUpdateTransientModifier(
				new AttributeModifier(ID, SPEED_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		player.getAttribute(Attributes.STEP_HEIGHT).addOrUpdateTransientModifier(
				new AttributeModifier(ID, .5, AttributeModifier.Operation.ADD_VALUE));
		// Drop existing locks immediately, including brain-based mobs and the Wither's side heads.
		for (var entity : player.serverLevel().getAllEntities()) {
			if (entity instanceof Mob mob) forget(mob, player);
		}
		player.level().playSound(null, player, SoundEvents.SCULK_CATALYST_BLOOM, SoundSource.PLAYERS, .85f, .65f);
		player.level().playSound(null, player, SoundEvents.BREEZE_SLIDE, SoundSource.PLAYERS, .75f, .55f);
	}

	private static void forget(Mob mob, Player player) {
		var brain = mob.getBrain();
		if (mob.getTarget() == player || brain.isMemoryValue(MemoryModuleType.ATTACK_TARGET, player)) {
			mob.setTarget(null);
			brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
			brain.eraseMemory(MemoryModuleType.WALK_TARGET);
			brain.eraseMemory(MemoryModuleType.LOOK_TARGET);
			mob.getNavigation().stop();
			mob.setAggressive(false);
		}
		if (brain.isMemoryValue(MemoryModuleType.ROAR_TARGET, player)) brain.eraseMemory(MemoryModuleType.ROAR_TARGET);
		if (brain.isMemoryValue(MemoryModuleType.NEAREST_VISIBLE_ATTACKABLE_PLAYER, player))
			brain.eraseMemory(MemoryModuleType.NEAREST_VISIBLE_ATTACKABLE_PLAYER);
		if (mob instanceof Warden warden) warden.clearAnger(player);
		if (mob instanceof WitherBoss wither) {
			for (int i = 0; i < 3; i++) if (wither.getAlternativeTarget(i) == player.getId()) wither.setAlternativeTarget(i, 0);
		}
	}

	private static void stop(ServerPlayer player) {
		player.removeAttached(until);
		player.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(ID);
		player.getAttribute(Attributes.STEP_HEIGHT).removeModifier(ID);
		if (player.isAlive()) player.level().playSound(null, player, SoundEvents.BREEZE_INHALE, SoundSource.PLAYERS, .6f, 1.25f);
	}
}
