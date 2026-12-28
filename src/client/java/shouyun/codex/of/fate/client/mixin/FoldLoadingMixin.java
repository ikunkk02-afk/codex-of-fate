package shouyun.codex.of.fate.client.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.TravelView;

@Mixin(ReceivingLevelScreen.class)
abstract class FoldLoadingMixin {
	@Inject(method="render", at=@At("HEAD"), cancellable=true)
	private void codexOfFate$throughTheFold(GuiGraphics gui, int x, int y, float partial, CallbackInfo ci) {
		if (TravelView.loading(gui)) ci.cancel();
	}
}
