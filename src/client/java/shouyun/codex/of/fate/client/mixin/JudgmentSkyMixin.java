package shouyun.codex.of.fate.client.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.JudgmentEffects;

@Mixin(LevelRenderer.class)
abstract class JudgmentSkyMixin {
	// Only the normal sky reaches the final return, after the sun, moon and stars.
	@Inject(method = "renderSky", at = @At("TAIL"))
	private void codexOfFate$drawCelestialEye(Matrix4f view, Matrix4f projection, float partial,
			Camera camera, boolean foggy, Runnable setupFog, CallbackInfo ci) {
		JudgmentEffects.renderSky(view, projection, partial);
	}
}
