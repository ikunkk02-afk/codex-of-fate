package shouyun.codex.of.fate.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.PassageMotion;

@Mixin(PlayerRenderer.class)
abstract class TravelBodyMixin {
	@Inject(method="setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V", at=@At("HEAD"))
	private void codexOfFate$step(AbstractClientPlayer player, PoseStack pose, float age, float yaw,
			float partial, float scale, CallbackInfo ci) {
		PassageMotion.transform(player, pose, yaw, partial, scale);
	}
}

@Mixin(EntityRenderDispatcher.class)
abstract class TravelShadowMixin {
	// The vanilla shadow pass runs after the player's model transform has been popped.
	@WrapMethod(method="renderShadow")
	private static void codexOfFate$ground(PoseStack pose, MultiBufferSource buffers, Entity entity,
			float strength, float partial, LevelReader world, float size, Operation<Void> original) {
		if (!(entity instanceof AbstractClientPlayer player)) {
			original.call(pose, buffers, entity, strength, partial, world, size);
			return;
		}
		var offset = PassageMotion.shadowOffset(player, partial);
		pose.pushPose();
		pose.translate(offset.x, 0, offset.z);
		original.call(pose, buffers, entity, strength, partial, world, size);
		pose.popPose();
	}
}
