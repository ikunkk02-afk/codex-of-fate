package shouyun.codex.of.fate.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import shouyun.codex.of.fate.client.MeteorCamera;

/** In the aerial shots the bedrock can be over 400 blocks below the lens. Sodium
 * uses its own section search distance for both depth and horizontal visibility. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
abstract class SodiumMeteorViewMixin {
	@ModifyReturnValue(method = "getSearchDistance()F", at = @At("RETURN"), require = 0, remap = false)
	private float codexOfFate$cinematicDistance(float distance) {
		return MeteorCamera.fogDistance(distance);
	}
}
