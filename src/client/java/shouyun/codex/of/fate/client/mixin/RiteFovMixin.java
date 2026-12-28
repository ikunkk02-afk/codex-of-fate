package shouyun.codex.of.fate.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.RiteCamera;
import shouyun.codex.of.fate.client.MeteorCamera;
import shouyun.codex.of.fate.client.TravelView;
import shouyun.codex.of.fate.client.PassageCamera;

@Mixin(GameRenderer.class)
abstract class RiteFovMixin {
	@ModifyReturnValue(method="getDepthFar", at=@At("RETURN"))
	private float codexOfFate$farPlane(float original) {
		return MeteorCamera.active() ? Math.max(768,original) : original;
	}

	@ModifyReturnValue(method="shouldRenderBlockOutline", at=@At("RETURN"))
	private boolean codexOfFate$hideOutline(boolean original) {
		return original && !MeteorCamera.active() && !TravelView.steady() && !TravelView.gliding();
	}

	@Inject(method="bobView", at=@At("HEAD"), cancellable=true)
	private void codexOfFate$steadyLens(CallbackInfo ci) {
		if (MeteorCamera.active() || TravelView.steady() || TravelView.gliding()) ci.cancel();
	}

	@ModifyReturnValue(method="getFov", at=@At("RETURN"))
	private double codexOfFate$riteFov(double original, Camera camera, float partial, boolean world) {
		return world ? PassageCamera.fov(partial, MeteorCamera.fov(camera, partial, RiteCamera.fov(camera, partial, original))) : original;
	}
}
