package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import shouyun.codex.of.fate.WatchingGrimoireItem;
import software.bernie.geckolib.cache.object.GeoBone;

import static shouyun.codex.of.fate.RiteTimeline.BOOK_IN_HAND;
import static shouyun.codex.of.fate.client.RiteScene.ease;

/** A separate presentation renderer for the altar. No inventory item or shared bone is changed. */
final class RiteBook extends GrimoireRenderer {
	// Time in the shot, independent of server tick duration.
	private float time;
	private final Matrix4f iris = new Matrix4f();

	private static float glance(float t) {
		return .047f*(ease(504,507,t)-ease(507,511,t));
	}

	// Project onto the closed cover, using the same pose as the animated iris.
	void drawIris(BufferBuilder b, Matrix4f local) {
		var matrix=new Matrix4f(local).mul(iris);
		for (int i=0;i<4;i++) {
			float x=i<2?-1:1, y=i==0 || i==3?-1:1;
			b.addVertex(matrix,x*.42f,y*.19f,0).setUv(12+x,y);
		}
	}

	static float height(float t) {
		return 3.25f-.80f*ease(461,487,t)-.13f*ease(487,500,t)
				+.09f*ease(500,506,t)+.04f*Mth.sin((t-461)*.16f)*ease(461,470,t);
	}

	private static int hand() {
		return Minecraft.getInstance().player.getMainArm()==HumanoidArm.RIGHT ? 1 : -1;
	}

	// Approximate the held item's 70-degree projection in the world camera.
	// Scale its lateral offset and size together on narrow viewports.
	private static float handScale() {
		var mc=Minecraft.getInstance();
		var window=mc.getWindow();
		float aspect=window.getWidth()/(float)Math.max(1,window.getHeight());
		double fov=Math.tan(mc.options.fov().get()*.5*Mth.DEG_TO_RAD)/Math.tan(35*Mth.DEG_TO_RAD);
		return (float)(Math.min(1,aspect/1.4f)*fov);
	}

	// Both the lens and the book use this position. Stay clear of the returning
	// camera even if the player is standing on the lodestone itself.
	static Vec3 position(float t, Vec3 eye) {
		if (t <= 510) return new Vec3(0, height(t), 0);
		// Use the ritual's forward axis rather than normalizing the eye-to-stone
		// vector, which can flip as the player crosses the centre of the altar.
		double push = Math.max(0, 1.9+eye.z)*ease(510,515,t);
		float fly = ease(510,BOOK_IN_HAND,t);
		Vec3 start = new Vec3(0,height(t),push);
		// The player's real look direction stays independent of the cinematic
		// camera, which itself looks at this position until the handoff.
		var player=Minecraft.getInstance().player;
		float settle=ease(522,539,t)*handScale();
		// Vanilla arm origin plus the first-person translation from the item model.
		Vec3 end=eye.add(new Vec3(-(.56-.65/16)*hand()*settle,(-.52+4.35/16)*settle,.72+3.2/16)
				.xRot(-player.getXRot()*Mth.DEG_TO_RAD)
				.yRot((RiteScene.current.yaw-player.getYRot())*Mth.DEG_TO_RAD));
		return start.lerp(end,fly).add(0,.16*Mth.sin(fly*Mth.PI),0);
	}

	void draw(WorldRenderContext ctx, float t, Vec3 eye) {
		if (t <= 441) return;
		time = t;
		Vec3 center = position(t,eye);
		float fly = ease(510,BOOK_IN_HAND,t);
		float form = ease(441,455,t);
		float scale = form*Mth.lerp(fly,1.22f,.48f*handScale());
		if (scale < .005f) return;
		float opening = Math.clamp(Math.min((t-461)*16/14,(500-t)*16/11),0,16);
		float spread = ease(0,6,opening);
		float turn = Math.clamp(t-475,0,10);
		float facing = (float)Math.atan2(-eye.x,Math.max(.08,-eye.z))*Mth.RAD_TO_DEG;
		float yaw = 7*(1-form) + 20*(ease(461,468,t)-ease(473,486,t))
				+ facing*ease(500,516,t);
		float pitch = 5*(1-form) + 7*spread;
		float roll = -4*(1-form) + 2*Mth.sin(.17f*(t-461))*spread;
		var pose = ctx.matrixStack();
		pose.pushPose();
		pose.translate(center.x, center.y, center.z);
		var rotation=new Quaternionf().rotationYXZ(yaw*Mth.DEG_TO_RAD,pitch*Mth.DEG_TO_RAD,roll*Mth.DEG_TO_RAD);
		if (t>520) {
			var player=Minecraft.getInstance().player;
			float side=hand()*Mth.DEG_TO_RAD;
			var grip=new Quaternionf().rotationYXZ((RiteScene.current.yaw-player.getYRot())*Mth.DEG_TO_RAD,
					player.getXRot()*Mth.DEG_TO_RAD,0).rotateXYZ(42*Mth.DEG_TO_RAD,-9*side,-12*side);
			rotation.slerp(grip,ease(520,539,t));
		}
		pose.mulPose(rotation);
		pose.scale(scale,scale,scale);
		if (t>500) iris.translation((float)center.x,(float)center.y,(float)center.z)
				.rotate(rotation).scale(scale).translate(-.375f/16+glance(t),.375f/16,-2.31f/16);
		// GeckoLib mirrors the model's X axis. Shift the open spread by the
		// distance from the cover centre to its hinge, keeping the spine in shot.
		pose.translate(-5.1f/16*spread,0,0);
		renderPresentation(pose, ctx.consumers(), opening, turn);
		pose.popPose();
	}

	@Override
	public void renderRecursively(PoseStack pose, WatchingGrimoireItem item, GeoBone bone,
			RenderType type, MultiBufferSource buffers, VertexConsumer vertices, boolean reRender,
			float partialTick, int light, int overlay, int color) {
		// The eye must open on the cut, regardless of where the six-second idle
		// loop happens to be. Pose only these terminal bones, leaving the cached
		// model untouched for any hand, item frame or dropped book in this frame.
		// Blink into the closed first pose of the held book as the presentation ends.
		float awake = ease(500,504,time)*(1-ease(535,BOOK_IN_HAND,time));
		float sx = 1, sy = 1, angle = 0, dx = 0, dy = 0;
		String name = bone.getName();
		switch (name) {
			case "upper_lid", "lower_lid" -> sy = 1-(.95f-.09f*ease(504,511,time))*awake;
			case "luminous_sclera" -> sy = awake;
			case "luminous_iris" -> {
				sy = awake;
				sx = awake*(1.14f-.22f*ease(504,509,time));
				dx = glance(time);
			}
			case "luminous_dial" -> angle = 90*ease(441,455,time)+90*ease(496,508,time);
			case "silk", "ribbon" -> angle = (name.equals("silk") ? 1 : -1)
					*(6*Mth.sin(.21f*time)+16*(1-ease(441,455,time)));
			default -> {
				boolean wisp = name.startsWith("luminous_wisp");
				if (!wisp && !name.startsWith("luminous_spark")) {
					super.renderRecursively(pose,item,bone,type,buffers,vertices,reRender,partialTick,light,overlay,color);
					return;
				}
				float phase = time-500-(name.charAt(name.length()-1)-'0')*1.35f;
				sx = sy = ease(0,4,phase)*(1-ease(4,16,phase));
				if (wisp) dy = .19f*ease(0,16,phase);
			}
		}
		if (sx < .001f || sy < .001f) return;
		pose.pushPose();
		float x = bone.getPivotX()/16, y = bone.getPivotY()/16;
		pose.translate(x+dx,y+dy,0);
		if (angle != 0) pose.mulPose(Axis.ZP.rotationDegrees(angle));
		pose.scale(sx,sy,1);
		pose.translate(-x,-y,0);
		if (name.startsWith("luminous_")) pose.last().normal().rotationX(Mth.HALF_PI);
		renderCubesOfBone(pose,bone,vertices,LightTexture.FULL_BRIGHT,overlay,color);
		pose.popPose();
	}
}
