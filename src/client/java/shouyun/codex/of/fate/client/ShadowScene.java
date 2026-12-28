package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.Shadow;
import shouyun.codex.of.fate.ShadowWake;

/** Depth-projected moonlight for the caster, physical ribbons and drifting ink for all observers. */
final class ShadowScene {
	private static final Map<Player, ShadowWake> trails = new HashMap<>();
	private static ShaderInstance shade, silk;

	static void register() {
		CoreShaderRegistrationCallback.EVENT.register(ctx -> {
			ctx.register(CodexOfFate.id("shadow_sight"), DefaultVertexFormat.POSITION_TEX, loaded -> shade = loaded);
			ctx.register(CodexOfFate.id("shadow_silk"), DefaultVertexFormat.POSITION_TEX_COLOR, loaded -> silk = loaded);
		});
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc,level) -> trails.clear());
		ClientTickEvents.END_WORLD_TICK.register(level -> {
			var eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
			trails.keySet().removeIf(p -> p.isRemoved() || !Shadow.active(p) || p.level() != level
					|| p.position().distanceToSqr(eye) > 72*72);
			for (var p : level.players()) {
				if (Shadow.active(p) && p.position().distanceToSqr(eye) <= 72*72)
					trails.computeIfAbsent(p, key -> new ShadowWake()).tick(p.position(), p.getYRot(), p.getXRot());
			}
		});
		WorldRenderEvents.LAST.register(ShadowScene::draw);
	}

	private static void draw(WorldRenderContext ctx) {
		var mc = Minecraft.getInstance();
		if (mc.player == null) return;
		float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
		float depth = TravelView.darkness(partial);
		if (depth <= 0 && trails.isEmpty()) return;
		Vec3 eye = ctx.camera().getPosition();
		Matrix4f clip = new Matrix4f(ctx.projectionMatrix()).mul(ctx.positionMatrix());
		float power = mc.options.screenEffectScale().get().floatValue();
		if (depth > 0 && shade != null) {
			var feet = mc.player.getPosition(partial);
			var rel = eye.subtract(feet);
			float age = Shadow.DURATION - Shadow.remaining(mc.player) + partial;
			float ripple = mc.options.hideLightningFlash().get() ? 0 : power;
			shade.safeGetUniform("Inverse").set(new Matrix4f(clip).invert());
			shade.safeGetUniform("Eye").set((float)rel.x, (float)rel.y, (float)rel.z);
			shade.safeGetUniform("Anchor").set((float)(feet.x%256), (float)(feet.z%256));
			shade.safeGetUniform("Phase").set(depth, age, power, ripple);
			var wake = trails.get(mc.player);
			var flow = wake == null ? null : wake.flow(partial);
			Vec3 drift = flow == null ? Vec3.ZERO : flow.displacement().scale(power);
			Vec3 velocity = flow == null ? Vec3.ZERO : flow.speed().scale(2.1*power);
			float yaw = (flow == null ? mc.player.getYRot() : flow.yaw()) * Mth.DEG_TO_RAD;
			float sweep = flow == null ? 0 : Mth.clamp(flow.turn()/38,-1,1)*power;
			float tilt = flow == null ? 0 : Mth.clamp(flow.pitchLag()/27,-1,1)*power;
			shade.safeGetUniform("Flow").set((float)drift.x,(float)drift.z,(float)velocity.x,(float)velocity.z);
			shade.safeGetUniform("Bearing").set(-Mth.sin(yaw),Mth.cos(yaw),sweep,tilt);
			RiftImpact.captureDepth(mc);
			RiftImpact.composite(mc, shade, .5f, .5f, false);
		}
		if (silk == null || trails.isEmpty()) return;
		BufferBuilder mesh = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
		for (var entry : trails.entrySet()) {
			Player p = entry.getKey();
			float sink = TravelView.depth(p, partial);
			if (sink <= 0 || eye.distanceToSqr(p.position()) > 64*64 || p.isInvisibleTo(mc.player)) continue;
			boolean first = ctx.camera().getEntity() == p && !ctx.camera().isDetached();
			float t = (Shadow.DURATION-Shadow.remaining(p)+partial)*.05f;
			var wake = entry.getValue();
			weave(mesh, eye, wake, t, sink, partial, first, power);
			Vec3 left = new Vec3(ctx.camera().getLeftVector());
			Vec3 up = new Vec3(ctx.camera().getUpVector());
			// Small flecks of the wake peel away in the space the traveller has just crossed.
			for (int i=0; i<64; i++) {
				float u = (i*.618034f + t*(.6f+.28f*Mth.sin(i)))%1;
				float a = 8.38f*i + t*.77f;
				float r = .13f + .10f*Mth.sin(i*21.4f) + u*.54f;
				int j = (int)(u*ShadowWake.LINKS);
				Vec3 root = wake.node(i%ShadowWake.STRANDS, j, partial)
						.lerp(wake.node(i%ShadowWake.STRANDS, j+1, partial), u*ShadowWake.LINKS-j);
				Vec3 center = root.subtract(eye).add(r*Mth.cos(a), u*(.56+.26*Mth.cos(8.17f*i)), r*Mth.sin(a));
				float size = sink*Mth.sin(Mth.PI*u)*(.014f+.012f*(1+Mth.sin(54.31f*i)));
				if (first && center.lengthSqr() < .9) continue;
				int color = i%5 == 0 ? 0x88fafb : i%3 == 0 ? 0xb69eff : 0x0a071e;
				Vec3 across = left.scale(size), rise = up.scale(size*2.1).add(left.scale(size*Mth.sin(a)*.9));
				vertex(mesh, center.subtract(across).subtract(rise), -1,-1, color, 2);
				vertex(mesh, center.add(across).subtract(rise), 1,-1, color, 2);
				vertex(mesh, center.add(across).add(rise), 1,1, color, 2);
				vertex(mesh, center.subtract(across).add(rise), -1,1, color, 2);
			}
		}
		var data = mesh.build();
		if (data == null) return;
		var previous = RenderSystem.getShader();
		silk.safeGetUniform("Transform").set(clip);
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		try {
			RenderSystem.setShader(() -> silk);
			BufferUploader.drawWithShader(data);
		} finally {
			RenderSystem.setShader(() -> previous);
			RenderSystem.defaultBlendFunc();
			RenderSystem.disableBlend();
			RenderSystem.enableCull();
			RenderSystem.depthMask(true);
		}
	}

	// A wash left on the surface and loose filaments above it. Both use the same simulated
	// centre lines, with a near-plane fade so a loose end can pass under the caster's eyes.
	private static void weave(BufferBuilder mesh, Vec3 eye, ShadowWake wake, float t, float sink,
			float partial, boolean first, float power) {
		var flow = wake.flow(partial);
		float speed = Math.min(1, (float)flow.speed().horizontalDistance()*2.15f);
		float yaw = flow.yaw()*Mth.DEG_TO_RAD;
		Vec3 across = new Vec3(Mth.cos(yaw),0,Mth.sin(yaw));
		float surge = Math.min(1, Math.abs(flow.turn())/31);
		for (int i=-2; i<ShadowWake.STRANDS; i++) {
			boolean wash = i < 0;
			int strand = wash ? i+2 : i;
			float phase = i*2.4f + t*3.2f;
			int color = wash ? 0x18113a : i%4==0 || i==7 ? 0x4edcd6 : i%3==0 ? 0xb094ff : 0x7b51ef;
			Vec3 oldA = null, oldB = null;
			for (int j=0; j<=ShadowWake.LINKS; j++) {
				float u = (float)j/ShadowWake.LINKS;
				Vec3 point = wake.node(strand,j,partial).subtract(eye);
				float swell = Mth.sin(u*Mth.PI);
				float wide = sink*(1-u)*RiteScene.ease(0,.14f,u);
				Vec3 side;
				if (wash) {
					double y = wake.ground(1-partial + u*9*speed) - eye.y + .026;
					point = new Vec3(point.x,y,point.z);
					side = across.scale(.67*wide);
				} else {
					float twist = phase - 8*u;
					double width = wide*(.086+.073*swell+.033*Mth.sin(twist))*(1+.29*speed+.39*surge);
					if (i >= ShadowWake.RIM) width *= .62;
					if (first) {
						width *= power*RiteScene.ease(.54f,1.12f,(float)point.length());
						if (i < ShadowWake.RIM) point = point.add(0,-.14*swell,0);
					}
					side = across.scale(.83*Mth.cos(twist)*width).add(0,(.86+.29*Mth.sin(twist))*width,0);
				}
				Vec3 top = point.add(side), bottom = point.subtract(side);
				if (j>0) {
					float prev = (float)(j-1)/ShadowWake.LINKS;
					int kind = wash ? 0 : i%3==1 ? 1 : 3;
					vertex(mesh, oldA, prev,-1,color,kind);
					vertex(mesh, oldB, prev, 1,color,kind);
					vertex(mesh, top, u,1,color,kind);
					vertex(mesh, bottom, u,-1,color,kind);
				}
				oldA = bottom;
				oldB = top;
			}
		}
	}

	private static void vertex(BufferBuilder mesh, Vec3 p, float u, float v, int rgb, int type) {
		mesh.addVertex((float)p.x,(float)p.y,(float)p.z).setUv(u,v).setColor(type,rgb>>16&255,rgb>>8&255,rgb&255);
	}
}
