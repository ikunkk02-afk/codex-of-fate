package shouyun.codex.of.fate.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.Shadow;
import shouyun.codex.of.fate.client.TravelView;

@Mixin(KeyboardInput.class)
abstract class TravelInputMixin {
	@Inject(method="tick", at=@At("TAIL"))
	private void codexOfFate$brace(boolean slow, float factor, CallbackInfo ci) {
		if (!TravelView.steady()) return;
		var input = (KeyboardInput)(Object)this;
		input.up = input.down = input.left = input.right = input.jumping = false;
		input.forwardImpulse = input.leftImpulse = 0;
	}
}

@Mixin(AbstractClientPlayer.class)
abstract class ShadowFovMixin {
	// Keep the speed attribute from pushing the projection past a comfortable sprint FOV.
	@ModifyReturnValue(method="getFieldOfViewModifier", at=@At("RETURN"))
	private float codexOfFate$sprint(float original) {
		return Shadow.active((AbstractClientPlayer)(Object)this) ? Math.min(original, 1.13f) : original;
	}
}
