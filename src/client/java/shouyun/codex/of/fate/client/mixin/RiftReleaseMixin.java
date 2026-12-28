package shouyun.codex.of.fate.client.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.RiftGesture;

@Mixin(MultiPlayerGameMode.class)
abstract class RiftReleaseMixin {
	@Inject(method="releaseUsingItem", at=@At("HEAD"))
	private void swipe(Player player, CallbackInfo ci) {
		RiftGesture.release();
	}
}
