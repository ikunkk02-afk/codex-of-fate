package shouyun.codex.of.fate.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import shouyun.codex.of.fate.client.Deathmark;
import shouyun.codex.of.fate.client.PassageMotion;

@Mixin(PlayerItemInHandLayer.class)
abstract class DeathmarkItemsMixin {
	@WrapMethod(method="renderArmWithItem")
	private void codexOfFate$holdSeal(LivingEntity player, ItemStack stack, ItemDisplayContext context,
			HumanoidArm arm, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
		if (PassageMotion.emptyHand(player)) return;
		if (!Deathmark.active(player)) {
			original.call(player, stack, context, arm, pose, buffers, light);
		} else if (arm == HumanoidArm.LEFT) {
			original.call(player, player.getUseItem(), context, arm, pose, buffers, light);
		} else {
			float t = player.getTicksUsingItem() + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
			pose.pushPose();
			((ArmedModel)((PlayerItemInHandLayer<?,?>)(Object)this).getParentModel()).translateToHand(arm, pose);
			pose.translate(-.0625, .81, 0);
			pose.mulPose(Axis.XP.rotationDegrees(90));
			Deathmark.palm(pose, buffers, t, Math.min(1, t/6), .48f);
			pose.popPose();
		}
	}
}
