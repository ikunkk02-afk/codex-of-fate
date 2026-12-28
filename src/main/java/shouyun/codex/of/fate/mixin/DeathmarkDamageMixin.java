package shouyun.codex.of.fate.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.Severance;

@Mixin(LivingEntity.class)
abstract class DeathmarkDamageMixin {
	@Shadow public int hurtTime;
	@Unique private int codexOfFate$nextCry;

	// bypasses_cooldown lets the blades land. Leave a teammate's own damage window intact too.
	@WrapWithCondition(method="hurt", at=@At(value="FIELD", opcode=Opcodes.PUTFIELD,
			target="Lnet/minecraft/world/entity/LivingEntity;invulnerableTime:I"))
	private boolean codexOfFate$cooldown(LivingEntity mob, int ticks, DamageSource source, float damage) {
		return !source.is(Severance.BLADE);
	}

	@WrapWithCondition(method="hurt", at=@At(value="FIELD", opcode=Opcodes.PUTFIELD,
			target="Lnet/minecraft/world/entity/LivingEntity;lastHurt:F"))
	private boolean codexOfFate$previousHit(LivingEntity mob, float value, DamageSource source, float damage) {
		return !source.is(Severance.BLADE);
	}

	@WrapWithCondition(method="hurt", at=@At(value="INVOKE",
			target="Lnet/minecraft/world/entity/LivingEntity;playHurtSound(Lnet/minecraft/world/damagesource/DamageSource;)V"))
	private boolean codexOfFate$spaceCries(LivingEntity mob, DamageSource source) {
		if (!source.is(Severance.BLADE)) return true;
		if (mob.tickCount < codexOfFate$nextCry) return false;
		codexOfFate$nextCry = mob.tickCount + 18;
		return true;
	}

	// Short contact flashes let the texture show between hits during a sustained cast.
	@Inject(method="handleDamageEvent", at=@At("TAIL"))
	private void codexOfFate$flash(DamageSource source, CallbackInfo ci) {
		if (source.is(Severance.BLADE)) hurtTime = 2;
	}
}
