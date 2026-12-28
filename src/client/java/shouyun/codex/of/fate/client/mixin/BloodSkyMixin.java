package shouyun.codex.of.fate.client.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shouyun.codex.of.fate.client.JudgmentEffects;

@Mixin(ClientLevel.class)
abstract class BloodSkyMixin {
	@Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
	private void eclipseSky(Vec3 camera, float partial, CallbackInfoReturnable<Vec3> result) {
		double strength = JudgmentEffects.sky((ClientLevel)(Object)this, partial);
		if (strength > 0) result.setReturnValue(result.getReturnValue().lerp(new Vec3(.69, .025, .055), strength));
	}

	@Inject(method = "getCloudColor", at = @At("RETURN"), cancellable = true)
	private void eclipseClouds(float partial, CallbackInfoReturnable<Vec3> result) {
		double strength = JudgmentEffects.sky((ClientLevel)(Object)this, partial);
		if (strength > 0) result.setReturnValue(result.getReturnValue().lerp(new Vec3(.32, .018, .038), strength));
	}
}
