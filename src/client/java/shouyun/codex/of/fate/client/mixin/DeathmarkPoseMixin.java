package shouyun.codex.of.fate.client.mixin;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.Deathmark;
import shouyun.codex.of.fate.client.PassageMotion;

@Mixin(PlayerModel.class)
abstract class DeathmarkPoseMixin {
	@Inject(method="setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at=@At("TAIL"))
	private void codexOfFate$raisePalm(LivingEntity player, float stride, float amount, float age, float yaw,
			float pitch, CallbackInfo ci) {
		// PlayerRenderer also sets up this model at age zero for isolated first-person sleeves.
		if (age == 0) return;
		var model = (PlayerModel<?>)(Object)this;
		if (PassageMotion.pose(player, model, age - player.tickCount)) return;
		if (!Deathmark.active(player)) return;
		float ticks = player.getTicksUsingItem() + (age - player.tickCount);
		float lift = Mth.clamp(ticks / 6, 0, 1);
		model.rightArm.xRot = Mth.lerp(lift, model.rightArm.xRot,
				-1.54f + Mth.clamp(pitch * Mth.DEG_TO_RAD, -.6f, .6f) - .07f * Deathmark.surge(ticks));
		model.rightArm.yRot = Mth.lerp(lift, model.rightArm.yRot, .29f - yaw * Mth.DEG_TO_RAD * .4f);
		model.leftArm.xRot = Mth.lerp(lift, model.leftArm.xRot, -1.18f);
		model.leftArm.yRot = Mth.lerp(lift, model.leftArm.yRot, -.26f);
		model.leftSleeve.copyFrom(model.leftArm);
		model.rightSleeve.copyFrom(model.rightArm);
	}
}
