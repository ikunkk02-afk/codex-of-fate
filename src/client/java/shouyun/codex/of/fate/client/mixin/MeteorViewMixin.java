package shouyun.codex.of.fate.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import shouyun.codex.of.fate.client.MeteorCamera;

@Mixin(LevelRenderer.class)
abstract class MeteorViewMixin {
	// Vanilla moves the grid of compiled sections with the player even when culling from a remote
	// lens. Return to player coordinates on the next setupRender as soon as the guide is gone.
	@ModifyExpressionValue(method="setupRender", at=@At(value="INVOKE",
			target="Lnet/minecraft/client/player/LocalPlayer;getX()D"), require=0)
	private double codexOfFate$filmX(double original) {
		var center = MeteorCamera.gridCenter();
		return center == null ? original : center.x;
	}

	@ModifyExpressionValue(method="setupRender", at=@At(value="INVOKE",
			target="Lnet/minecraft/client/player/LocalPlayer;getZ()D"), require=0)
	private double codexOfFate$filmZ(double original) {
		var center = MeteorCamera.gridCenter();
		return center == null ? original : center.z;
	}
}
