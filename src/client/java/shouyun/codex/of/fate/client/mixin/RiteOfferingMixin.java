package shouyun.codex.of.fate.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.RiteOffering;
import shouyun.codex.of.fate.client.MeteorEffects;

@Mixin(EntityRenderDispatcher.class)
abstract class RiteOfferingMixin {
	@ModifyVariable(method="render", at=@At("HEAD"), argsOnly=true, ordinal=1)
	private double codexOfFate$meteorLift(double original, Entity entity, double x, double y, double z,
			float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
		return original + MeteorEffects.levitation(entity,partial);
	}

	// During the close-up the scene renders a separately posed copy of the local skin.
	@Inject(method="render",at=@At("HEAD"),cancellable=true)
	private void codexOfFate$levitate(Entity entity, double x, double y, double z, float yaw, float partial,
			PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
		if (RiteOffering.replaces(entity,partial)) ci.cancel();
	}
}
