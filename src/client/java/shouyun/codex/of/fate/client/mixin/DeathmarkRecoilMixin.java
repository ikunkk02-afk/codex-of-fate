package shouyun.codex.of.fate.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.Deathmark;

@Mixin(LivingEntityRenderer.class)
abstract class DeathmarkRecoilMixin {
	@Inject(method="setupRotations", at=@At("TAIL"))
	private void codexOfFate$recoil(LivingEntity mob, PoseStack pose, float age, float yaw,
			float partial, float scale, CallbackInfo ci) {
		Deathmark.recoil(mob, pose, partial);
	}
}
