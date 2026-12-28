package shouyun.codex.of.fate.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.JudgmentEffects;

@Mixin(FogRenderer.class)
abstract class BloodFogMixin {
	@Shadow private static float fogRed;
	@Shadow private static float fogGreen;
	@Shadow private static float fogBlue;

	@Inject(method = "setupColor", at = @At("TAIL"))
	private static void tintHorizon(Camera camera, float partial, ClientLevel world, int distance,
			float darkness, CallbackInfo ci) {
		if (camera.getFluidInCamera() != FogType.NONE) return;
		float t = (float) JudgmentEffects.sky(world, partial);
		if (t <= 0) return;
		// Preserve vanilla's darkness/void attenuation rather than brightening black fog.
		float light = Math.max(fogRed, Math.max(fogGreen, fogBlue));
		fogRed += (.64f * light - fogRed) * t;
		fogGreen += (.035f * light - fogGreen) * t;
		fogBlue += (.068f * light - fogBlue) * t;
		RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0);
	}
}
