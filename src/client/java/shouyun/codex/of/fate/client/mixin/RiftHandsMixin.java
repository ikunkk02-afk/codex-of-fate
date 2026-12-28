package shouyun.codex.of.fate.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.Spell;
import shouyun.codex.of.fate.client.CastingHands;
import shouyun.codex.of.fate.client.Deathmark;
import shouyun.codex.of.fate.client.RiteScene;
import shouyun.codex.of.fate.client.MeteorEffects;
import shouyun.codex.of.fate.client.TravelView;
import shouyun.codex.of.fate.client.TearHands;

@Mixin(ItemInHandRenderer.class)
abstract class RiftHandsMixin {
	@Shadow private ItemStack mainHandItem;
	@Shadow private float mainHandHeight;
	@Shadow private float oMainHandHeight;

	// Punchy draws both arms at this entry point, before vanilla visits either hand.
	// Leave the hand renderer's tick running so the real book can be equipped offscreen.
	@WrapMethod(method="renderHandsWithItems")
	private void codexOfFate$hideRitualHands(float partial, PoseStack pose, MultiBufferSource.BufferSource buffers,
			LocalPlayer player, int light, Operation<Void> original) {
		if (RiteScene.lowerHands()) return;
		float tear = TravelView.tear(player, partial);
		if (tear >= 0) {
			if (Minecraft.getInstance().gameRenderer.getMainCamera().isDetached()) return;
			TearHands.render(player, pose, buffers, light, tear);
			// Flush the last hand before vanilla restores the world projection.
			buffers.endBatch();
			return;
		}
		if (TravelView.hideHands()) return;
		float lower = MeteorEffects.lowerHands(partial);
		if (lower <= 0) {
			original.call(partial, pose, buffers, player, light);
			return;
		}
		if (lower >= 1) return;
		pose.pushPose();
		pose.translate(0, -1.4f*lower, 0);
		original.call(partial, pose, buffers, player, light);
		pose.popPose();
	}

	// Do not lower the spent shard again after the book has already landed.
	// Only the rendering cache changes, never the player's actual inventory.
	@Inject(method="tick", at=@At("TAIL"))
	private void codexOfFate$catchBook(CallbackInfo ci) {
		if (!RiteScene.receiving()) return;
		var player = Minecraft.getInstance().player;
		if (player != null && player.getMainHandItem().is(CodexOfFate.GRIMOIRE)) {
			mainHandItem = player.getMainHandItem();
			mainHandHeight = oMainHandHeight = 1;
		}
	}

	@Shadow protected abstract void renderPlayerArm(PoseStack pose, MultiBufferSource buffers, int light,
			float equip, float swing, HumanoidArm arm);

	@Inject(method="renderArmWithItem", at=@At("HEAD"), cancellable=true)
	private void spread(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
			float swing, ItemStack stack, float equip, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
		InteractionHand casting = CastingHands.castingHand();
		if (casting == null) return;
		ci.cancel();
		if (hand != casting) return;
		var book = player.getItemInHand(hand);
		float open = CastingHands.lift(book, partial);
		if (Spell.SEVERANCE.selected(book)) {
			var window = Minecraft.getInstance().getWindow();
			float fit = Math.min(1, window.getWidth() / (1.45f * Math.max(1, window.getHeight())));
			pose.pushPose();
			pose.scale(1-(1-fit)*open, 1-(1-fit)*open, 1);
			codexOfFate$deathmark(player, hand, book, pose, buffers, light, partial, open, equip);
			pose.popPose();
			return;
		}
		float lower = CastingHands.lower(book, partial);
		if (!player.isInvisible()) for (HumanoidArm arm : HumanoidArm.values()) {
			pose.pushPose();
			pose.translate((arm == HumanoidArm.RIGHT ? -1 : 1)*(.34-.095*open),-.075-.21*lower,-.1);
			if (arm == HumanoidArm.RIGHT) {
				float command = CastingHands.command(book, partial);
				pose.translate(.18*command, .46*command, -.18*command);
				pose.mulPose(Axis.ZP.rotationDegrees(12*command));
			}
			renderPlayerArm(pose,buffers,light,1-open,0,arm);
			pose.popPose();
		}
		pose.pushPose();
		boolean left = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.LEFT);
		// Both covers open to the left. Keep the spread below the gesture origin.
		double x = left ? -.56+.56*open : .56-.28*open;
		pose.translate(x,-.52-.6*equip*(1-open)-(left ? .046 : .01)*open-.33*lower,-.72-.09*open);
		pose.mulPose(Axis.ZP.rotationDegrees((left ? 12 : -12)*open));
		((ItemInHandRenderer)(Object)this).renderItem(player,book,
				left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
				left,pose,buffers,light);
		pose.popPose();
	}

	private void codexOfFate$deathmark(AbstractClientPlayer player, InteractionHand hand, ItemStack book,
			PoseStack pose, MultiBufferSource buffers, int light, float partial, float open, float equip) {
		float ticks = CastingHands.ticks(partial);
		boolean fromLeft = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.LEFT);
		// Carry the book across the lower edge of the view without swapping either inventory slot.
		double x = (fromLeft ? -.56 : .56)*(1-open) - .655*open;
		if (!player.isInvisible()) {
			pose.pushPose();
			pose.translate(.30-.33*open, -.075-.055*open, -.1);
			renderPlayerArm(pose,buffers,light,1-open,0,HumanoidArm.LEFT);
			pose.popPose();
		}
		pose.pushPose();
		pose.translate(x, -.52-.6*equip*(1-open)-.10*open, -.72-.22*open);
		pose.mulPose(Axis.ZP.rotationDegrees(10*open));
		((ItemInHandRenderer)(Object)this).renderItem(player,book,ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
				true,pose,buffers,light);
		pose.popPose();

		pose.pushPose();
		float surge = Deathmark.surge(ticks);
		pose.translate(-.05, .24*open+.022*surge, -.12-.06*surge);
		if (!player.isInvisible()) {
			pose.pushPose();
			renderPlayerArm(pose,buffers,light,1-open,0,HumanoidArm.RIGHT);
			pose.popPose();
		}
		pose.translate(.65,-.22-.6*(1-open),-.92);
		pose.mulPose(Axis.YN.rotationDegrees(11));
		pose.mulPose(Axis.XN.rotationDegrees(5));
		Deathmark.palm(pose,buffers,ticks,open,.225f);
		pose.popPose();
	}
}
