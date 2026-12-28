package shouyun.codex.of.fate.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.RiftSplit;

@Mixin(EntityRenderDispatcher.class)
abstract class RiftSplitMixin {
	@Inject(method="render",at=@At("HEAD"),cancellable=true)
	private void replaceDeath(Entity entity, double x, double y, double z, float yaw, float partial,
			PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
		if (RiftSplit.replace(entity,yaw,partial,light)) ci.cancel();
	}
}
