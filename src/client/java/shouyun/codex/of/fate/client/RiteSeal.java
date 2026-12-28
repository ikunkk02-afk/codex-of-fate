package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import shouyun.codex.of.fate.CodexOfFate;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** One depth-tested pass for the floor, raised script and the aureole behind the codex. */
final class RiteSeal {
	private static ShaderInstance shader;
	private static final float SOCKET_RADIUS = (float)Math.hypot(8,3);

	static void register() {
		CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(CodexOfFate.id("rite_seal"),
				DefaultVertexFormat.POSITION_TEX, loaded -> shader = loaded));
		WorldRenderEvents.LAST.register(ctx -> {
			var scene=RiteScene.current;
			if (scene!=null && shader!=null) draw(ctx,scene,scene.time(ctx.tickCounter().getGameTimeDeltaPartialTick(false)));
		});
	}

	private static void draw(WorldRenderContext ctx, RiteScene scene, float t) {
		if (t<=0 || t>=546) return;
		var d=scene.altar.subtract(ctx.camera().getPosition());
		var transform=new Matrix4f(ctx.projectionMatrix()).mul(ctx.positionMatrix())
				.translate((float)d.x,(float)d.y,(float)d.z);
		float crown=ease(120,142,t)*(1-ease(148,163,t));
		float halo=ease(437,455,t)*(1-ease(486,508,t));
		var options=Minecraft.getInstance().options;
		float flash=options.hideLightningFlash().get()?0:options.screenEffectScale().get().floatValue();
		shader.safeGetUniform("Transform").set(transform);
		shader.safeGetUniform("Rite").set(t,crown,halo,flash);
		shader.safeGetUniform("FirstPillar").set((float)RiteWeather.firstPillar(scene.yaw));
		var previous=RenderSystem.getShader();
		int texture=RenderSystem.getShaderTexture(0);
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		try {
			RenderSystem.setShaderTexture(0,JudgmentEffects.SEALS);
			RenderSystem.setShader(() -> shader);
			var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
			// The floor stays aligned with the actual column sockets at (±3,±8) and (±8,±3).
			for (int i=0;i<4;i++) {
				float x=i<2?-1.19f:1.19f, z=i==0 || i==3?-1.19f:1.19f;
				b.addVertex(x*SOCKET_RADIUS,.151f,z*SOCKET_RADIUS).setUv(x,z);
			}
			if (crown>0) {
				float base=.17f+2.25f*crown;
				for (int i=0;i<96;i++) {
					for (int j=0;j<4;j++) {
						float u=(i+(j<2?0:1))/96f;
						float v=j==0 || j==3?0:1;
						b.addVertex(7.3f*Mth.cos(u*Mth.TWO_PI),base+v*1.5f*crown,7.3f*Mth.sin(u*Mth.TWO_PI))
								.setUv(8+u,v);
					}
				}
			}
			if (t>=10 && t<60 || t>=337 && t<540) {
				// In the same local space as the book. The gap creates parallax on the final dolly.
				var local=new Matrix4f().rotateY(-scene.yaw*Mth.DEG_TO_RAD);
				float r=(.53f+1.11f*halo)*(1-.17f*ease(483,502,t));
				for (int i=0;halo>0 && i<4;i++) {
					float x=i<2?-1.48f:1.48f, y=i==0 || i==3?-1.48f:1.48f;
					b.addVertex(local,x*r,RiteBook.height(t)+y*r,.94f).setUv(4+x,y);
				}
				if (t>500 && t<535) scene.gift.drawIris(b,local);
				// The impact lies on the plane through the actual heart. Face
				// the lens, keeping the contracting ring circular on oblique views.
				if (t>417 && t<465) {
					var viewer=d.scale(-1).yRot(scene.yaw*Mth.DEG_TO_RAD).subtract(0,3.25,0);
					var face=new Matrix4f(local).translate(0,3.25f,0)
							.rotateY((float)Math.atan2(viewer.x,viewer.z))
							.rotateX((float)-Math.atan2(viewer.y,viewer.horizontalDistance()));
					for (int i=0;i<4;i++) {
						float x=i<2?-1:1, y=i==0 || i==3?-1:1;
						b.addVertex(face,x*3.8f,y*3.8f,.05f).setUv(20+x,y);
					}
				}
				var strands=new RiteFilaments(b,local);
				if (t<60) strands.lightning(t,options.hideLightningFlash().get());
				if (t>=337 && t<446) strands.harvest(t,d.scale(-1).yRot(scene.yaw*Mth.DEG_TO_RAD),scene.gaze());
				if (t>504) strands.delivery(t,scene.eye(ctx.tickCounter().getGameTimeDeltaPartialTick(false)));
			}
			BufferUploader.drawWithShader(b.buildOrThrow());
		} finally {
			RenderSystem.setShaderTexture(0,texture);
			RenderSystem.setShader(() -> previous);
			RenderSystem.defaultBlendFunc();
			RenderSystem.disableBlend();
			RenderSystem.enableCull();
			RenderSystem.depthMask(true);
		}
	}
}
