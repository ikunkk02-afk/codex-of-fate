package shouyun.codex.of.fate.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.RiteStorm;
import shouyun.codex.of.fate.client.MeteorCamera;
import shouyun.codex.of.fate.client.MeteorEffects;

@Mixin(LevelRenderer.class)
abstract class RiteCloudMixin {
	// Fog and cloud handling are shared by the vanilla and Sodium renderers.
	@ModifyExpressionValue(method="renderLevel", at=@At(value="INVOKE",
			target="Lnet/minecraft/client/renderer/GameRenderer;getRenderDistance()F"), require=0)
	private float codexOfFate$filmFog(float original) {
		return MeteorCamera.fogDistance(original);
	}

	// Exclude the vanilla cloud sheet only while this viewer has a replacement sky.
	@Inject(method="renderClouds",at=@At("HEAD"),cancellable=true)
	private void codexOfFate$storm(PoseStack pose,Matrix4f view,Matrix4f projection,float partial,
			double x,double y,double z,CallbackInfo ci) {
		if (RiteStorm.replacesClouds(partial) || MeteorEffects.clouds(partial)) ci.cancel();
	}
}
