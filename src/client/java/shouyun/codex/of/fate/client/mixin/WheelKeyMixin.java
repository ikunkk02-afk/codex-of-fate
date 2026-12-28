package shouyun.codex.of.fate.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.RiteScene;
import shouyun.codex.of.fate.client.SpellWheel;

@Mixin(KeyboardHandler.class)
abstract class WheelKeyMixin {
	@Unique private final Set<InputConstants.Key> codexOfFate$heldInRite = new HashSet<>();

	// Escape and function keys are handled before vanilla dispatches key mappings.
	@Inject(method="keyPress", at=@At("HEAD"), cancellable=true)
	private void codexOfFate$riteKey(long window, int key, int scan, int action, int mods, CallbackInfo ci) {
		boolean locked = RiteScene.blocksGameInput();
		if (!locked && codexOfFate$heldInRite.isEmpty()) return;
		var input = InputConstants.getKey(key, scan);
		// A repeat from a held key (especially Drop) must not act on the new book.
		if (action == GLFW.GLFW_RELEASE) {
			if (codexOfFate$heldInRite.remove(input) || locked) {
				KeyMapping.set(input, false);
				ci.cancel();
			}
		} else if (locked) {
			codexOfFate$heldInRite.add(input);
			ci.cancel();
		} else if (action == GLFW.GLFW_PRESS) {
			codexOfFate$heldInRite.remove(input); // A release can be lost on focus change.
		} else if (codexOfFate$heldInRite.contains(input)) ci.cancel();
	}

	@Inject(method="keyPress", at=@At(value="INVOKE",
			target="Lnet/minecraft/client/KeyMapping;set(Lcom/mojang/blaze3d/platform/InputConstants$Key;Z)V"),
			cancellable=true)
	private void codexOfFate$sharedWheelKey(long window, int key, int scan, int action, int mods, CallbackInfo ci) {
		if (SpellWheel.routeSharedKey(key, scan, action)) ci.cancel();
	}
}
