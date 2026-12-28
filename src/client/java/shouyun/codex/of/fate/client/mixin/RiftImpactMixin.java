package shouyun.codex.of.fate.client.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.RiftImpact;
import shouyun.codex.of.fate.client.RestorationSeal;
import shouyun.codex.of.fate.client.RiteLens;
import shouyun.codex.of.fate.client.TravelView;

@Mixin(GameRenderer.class)
abstract class RiftImpactMixin {
	@Inject(method="renderLevel", at=@At("RETURN"))
	private void impact(DeltaTracker timer, CallbackInfo ci) {
		float partial = timer.getGameTimeDeltaPartialTick(false);
		RiftImpact.draw(partial);
		RestorationSeal.draw(partial);
		RiteLens.draw(partial);
		TravelView.draw(partial);
	}
}
