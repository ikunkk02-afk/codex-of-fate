package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.EnumSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import shouyun.codex.of.fate.TearTimeline;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** The first-person grip uses the equipped skin on both the vanilla arms and the articulated knuckles. */
public final class TearHands {
	private static final ModelPart.Cube RIGHT = joint(43, 30);
	private static final ModelPart.Cube LEFT = joint(35, 62);

	private TearHands() {}

	// The last two rows of each forearm carry the hand colour on both skin layouts.
	private static ModelPart.Cube joint(int u, int v) {
		return new ModelPart.Cube(u, v, -.5f, -.22f, -.5f, 1, 1, 1, 0, 0, 0,
				false, 64, 64, EnumSet.allOf(Direction.class));
	}

	private static void segment(PoseStack pose, VertexConsumer skin, int light, ModelPart.Cube part,
			float width, float length) {
		pose.pushPose();
		pose.scale(width, length, width);
		part.compile(pose.last(), skin, light, OverlayTexture.NO_OVERLAY, -1);
		pose.popPose();
		pose.translate(0, .044f*length, 0);
	}

	private static void fingers(PoseStack pose, VertexConsumer skin, int light, int sign, float t) {
		var part = sign > 0 ? RIGHT : LEFT;
		float release = 1 - ease(TearTimeline.SNAP + 3, TearTimeline.OPEN + 4, t);
		for (int finger = 0; finger < 4; finger++) {
			float offset = finger - 1.5f;
			float time = t + .45f*offset;
			float curl = ease(TearTimeline.CONTACT-2, TearTimeline.CONTACT+2, time)*release;
			float size = 1 - .066f * offset * offset;
			pose.pushPose();
			pose.translate(sign*offset*.061f, -.01f, .073f);
			pose.mulPose(Axis.ZP.rotationDegrees(-sign*offset*8*(1-curl)));
			pose.mulPose(Axis.XP.rotationDegrees(-9-44*curl));
			segment(pose,skin,light,part,.97f,1.85f*size);
			pose.mulPose(Axis.XP.rotationDegrees(-13-53*curl));
			segment(pose,skin,light,part,.93f,1.64f*size);
			pose.mulPose(Axis.XP.rotationDegrees(-8-52*curl));
			segment(pose,skin,light,part,.89f,1.25f*size);
			pose.popPose();
		}
		// Oppose the fingers after they land, then let go after the recoil.
		float thumb = ease(TearTimeline.CONTACT-1,TearTimeline.CONTACT+3,t)*release;
		pose.pushPose();
		pose.translate(-sign*.094f, -.127f, -.083f);
		pose.mulPose(Axis.XP.rotationDegrees(-48+26*thumb));
		pose.mulPose(Axis.ZP.rotationDegrees(sign*(29-25*thumb)));
		segment(pose,skin,light,part,1.21f,1.86f);
		pose.mulPose(Axis.ZP.rotationDegrees(-sign*(17+32*thumb)));
		segment(pose,skin,light,part,1.13f,1.67f);
		pose.popPose();
	}

	// Rotate the player's actual skin and sleeves about the wrist. Bring both hands together
	// at the hairline fracture, strain against it, then recoil outwards past the two torn edges.
	public static void render(LocalPlayer player, PoseStack pose, MultiBufferSource buffers, int light, float t) {
		if (player.isInvisible()) return;
		var mc = Minecraft.getInstance();
		var renderer = (PlayerRenderer)mc.getEntityRenderDispatcher().getRenderer(player);
		float power = mc.options.screenEffectScale().get().floatValue();
		float lift = TearTimeline.reach(t), grip = TearTimeline.grip(t);
		float strain = TearTimeline.strain(t), split = TearTimeline.split(t);
		float recoil = TearTimeline.recoil(t);
		// Keep the fingers curled all the way through the close-up. The near hand
		// pulls down while the far hand rises into the over-the-shoulder pose.
		float twist = ease(TearTimeline.CONTACT+4, TearTimeline.SNAP-9, t);
		float stretch = power > 0 ? .206f : .076f;
		for (int sign : new int[]{-1, 1}) {
			float shake = mc.options.hideLightningFlash().get() ? 0 : power*strain*.009f*Mth.sin(t*3.45f+sign);
			float x = sign * (.46f - .176f*lift - .127f*grip + stretch*strain*(1-split)
					+ .34f*split + .094f*recoil + shake);
			float y = -.91f + lift*(1.05f + sign*(.098f-.218f*twist)) - .106f*grip - .036f*strain
					- .19f*split + .051f*recoil - shake*1.2f;
			float z = -.50f - .36f*lift - .079f*grip + .19f*strain + .088f*split + .115f*recoil;
			pose.pushPose();
			pose.translate(x,y,z);
			pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, x - sign*(.5f+.08f*strain), y + .5f, z + .17f));
			pose.mulPose(Axis.YP.rotationDegrees(sign * (15 + 43*lift + 32*grip + 17*strain - 10*split)));
			pose.scale(.9f, 1.08f, .9f);
			pose.translate(sign * .3125f, -.75f, 0);
			if (sign == 1) renderer.renderRightHand(pose, buffers, light, player);
			else renderer.renderLeftHand(pose, buffers, light, player);
			var arm = sign == 1 ? renderer.getModel().rightArm : renderer.getModel().leftArm;
			arm.translateAndRotate(pose);
			boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
			pose.translate(-sign * (slim ? .03125f : .0625f), .625f, 0);
			if (slim) pose.scale(.75f, 1, 1);
			var skin = buffers.getBuffer(RenderType.entitySolid(player.getSkin().texture()));
			fingers(pose, skin, light, sign, t);
			binding(pose, buffers, t, sign, Math.min(1, grip + recoil));
			pose.popPose();
		}
	}

	// A pair of tapering filaments tightens around the skin and comes apart on the backswing.
	private static void binding(PoseStack pose, MultiBufferSource buffers, float t, int sign, float power) {
		if (power <= .001f) return;
		var out = buffers.getBuffer(RenderType.lightning());
		var matrix = pose.last().pose();
		for (int filament = 0; filament < 4; filament++) {
			int strand = filament % 2;
			boolean halo = filament >= 2;
			for (int i = 0; i < 56; i++) {
				for (int corner = 0; corner < 4; corner++) {
					// The mirrored helix must still wind towards the viewing side.
					int j = sign < 0 ? corner : 3 - corner;
					float u = (i + (j == 1 || j == 2 ? 1 : 0)) / 56f;
					float pulse = Mth.sin(u*Mth.PI);
					float a = sign * (strand*2.21f + 15*u - t*.29f + .31f*Mth.sin(38*u+t));
					float r = .19f + .066f*(1-power) + .009f*Mth.sin(28*u-t*.51f) + (halo ? .002f : 0);
					float width = (.0012f + .0026f*pulse) * (halo ? 4.5f : 1);
					float y = .055f - .47f*u + .016f*Mth.sin(u*31+strand*2+t*.41f) + (j < 2 ? -width : width);
					int alpha = (int)((halo ? 44 : 228) * pulse * power);
					out.addVertex(matrix, r*Mth.cos(a), y, r*Mth.sin(a))
							.setColor(strand == 0 ? 106 : 255, 219, strand == 0 ? 255 : 144, alpha);
				}
			}
		}
	}
}
