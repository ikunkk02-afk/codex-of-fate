package shouyun.codex.of.fate.client.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.RiftSplit;

@Mixin(LivingEntity.class)
abstract class RiftPoofMixin {
	@Inject(method="handleEntityEvent",at=@At("HEAD"),cancellable=true)
	private void suppressDeathCloud(byte event, CallbackInfo ci) {
		if (event == 60 && RiftSplit.hasPieces((LivingEntity)(Object)this)) ci.cancel();
	}
}
