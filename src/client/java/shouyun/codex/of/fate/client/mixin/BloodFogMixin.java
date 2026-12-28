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
import shouyun.codex.of.fate.client.TravelView;
import net.minecraft.util.Mth;

@Mixin(FogRenderer.class)
abstract class BloodFogMixin {
	@Shadow private static float fogRed;
	@Shadow private static float fogGreen;
	@Shadow private static float fogBlue;

	@Inject(method="setupFog", at=@At("TAIL"))
	private static void codexOfFate$shadowFog(Camera camera, FogRenderer.FogMode mode, float distance,
			boolean foggy, float partial, CallbackInfo ci) {
		float weight = TravelView.darkness(partial);
		if (weight <= 0 || camera.getFluidInCamera() != FogType.NONE) return;
		float start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd();
		RenderSystem.setShaderFogStart(Mth.lerp(weight, start, Math.min(start, 4)));
		RenderSystem.setShaderFogEnd(Mth.lerp(weight, end, Math.min(end, 29)));
	}

	@Inject(method = "setupColor", at = @At("TAIL"))
	private static void tintHorizon(Camera camera, float partial, ClientLevel world, int distance,
			float darkness, CallbackInfo ci) {
		if (camera.getFluidInCamera() != FogType.NONE) return;
		float shade = TravelView.darkness(partial);
		if (shade > 0) {
			fogRed = Mth.lerp(shade, fogRed, Math.min(fogRed, .11f));
			fogGreen = Mth.lerp(shade, fogGreen, Math.min(fogGreen, .12f));
			fogBlue = Mth.lerp(shade, fogBlue, Math.min(fogBlue, .14f));
			RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0);
			return;
		}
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
