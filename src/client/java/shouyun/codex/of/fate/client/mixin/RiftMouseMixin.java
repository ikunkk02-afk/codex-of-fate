package shouyun.codex.of.fate.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.RiftGesture;
import shouyun.codex.of.fate.client.RiteScene;
import shouyun.codex.of.fate.client.TravelView;

@Mixin(MouseHandler.class)
abstract class RiftMouseMixin {
	@Shadow private double accumulatedDX;
	@Shadow private double accumulatedDY;

	@Inject(method="onPress", at=@At("HEAD"), cancellable=true)
	private void codexOfFate$riteClick(long window, int button, int action, int mods, CallbackInfo ci) {
		// Let vanilla finish the mouse release for the click that started the rite.
		if (action != GLFW.GLFW_RELEASE && RiteScene.blocksGameInput()) ci.cancel();
	}

	@Inject(method="onScroll", at=@At("HEAD"), cancellable=true)
	private void codexOfFate$riteScroll(long window, double x, double y, CallbackInfo ci) {
		if (RiteScene.blocksGameInput()) ci.cancel();
	}

	@Inject(method="turnPlayer", at=@At("HEAD"), cancellable=true)
	private void capture(double delta, CallbackInfo ci) {
		boolean braced = Minecraft.getInstance().screen == null && TravelView.steady();
		if (!RiteScene.blocksGameInput() && !braced) {
			if (!RiftGesture.active()) return;
			RiftGesture.move(accumulatedDX, accumulatedDY);
		}
		accumulatedDX = accumulatedDY = 0;
		ci.cancel();
	}
}
