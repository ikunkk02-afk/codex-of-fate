package shouyun.codex.of.fate.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.Optional;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.ExpirableValue;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.AbstractDragonPhaseInstance;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonStrafePlayerPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.Shadow;

@Mixin(Player.class)
abstract class ShadowTargetMixin {
	@ModifyReturnValue(method="canBeSeenAsEnemy", at=@At("RETURN"))
	private boolean codexOfFate$hide(boolean original) {
		return original && !Shadow.active((Player)(Object)this);
	}
}

@Mixin(Mob.class)
abstract class ShadowMobMixin {
	@Inject(method="setTarget", at=@At("HEAD"), cancellable=true)
	private void codexOfFate$ignore(LivingEntity target, CallbackInfo ci) {
		if (Shadow.active(target)) ci.cancel();
	}
}

@Mixin(Brain.class)
abstract class ShadowBrainMixin {
	@Inject(method="setMemoryInternal", at=@At("HEAD"), cancellable=true)
	private void codexOfFate$ignore(MemoryModuleType<?> key, Optional<? extends ExpirableValue<?>> memory, CallbackInfo ci) {
		if ((key == MemoryModuleType.ATTACK_TARGET || key == MemoryModuleType.ROAR_TARGET)
				&& memory.isPresent() && memory.get().getValue() instanceof Player player && Shadow.active(player)) ci.cancel();
	}
}

@Mixin(Warden.class)
abstract class ShadowWardenMixin {
	@ModifyReturnValue(method="canTargetEntity", at=@At("RETURN"))
	private boolean codexOfFate$ignore(boolean original, Entity entity) {
		return original && !Shadow.active(entity);
	}
}

// These two vanilla locks are stored outside Mob.target and the combat brain.
@Mixin(DragonStrafePlayerPhase.class)
abstract class ShadowStrafeMixin extends AbstractDragonPhaseInstance {
	@org.spongepowered.asm.mixin.Shadow private LivingEntity attackTarget;

	protected ShadowStrafeMixin(EnderDragon dragon) { super(dragon); }

	@Inject(method="doServerTick", at=@At("HEAD"), cancellable=true)
	private void codexOfFate$breakStrafe(CallbackInfo ci) {
		if (!Shadow.active(attackTarget)) return;
		dragon.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
		ci.cancel();
	}
}

@Mixin(ShulkerBullet.class)
abstract class ShadowHomingMixin {
	@org.spongepowered.asm.mixin.Shadow private Entity finalTarget;

	@Inject(method="tick", at=@At("HEAD"))
	private void codexOfFate$stopTracking(CallbackInfo ci) {
		if (Shadow.active(finalTarget)) finalTarget = null;
	}
}
