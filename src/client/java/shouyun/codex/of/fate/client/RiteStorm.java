package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import shouyun.codex.of.fate.CodexOfFate;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** Sky-space cloud deck in front of the eye, behind the terrain, rain and apparitions. */
public final class RiteStorm {
	static final float EYE_RISE=.84f;
	private static ShaderInstance shader;

	static void register() {
		CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(CodexOfFate.id("rite_storm"),
				DefaultVertexFormat.POSITION_TEX, loaded -> shader=loaded));
	}

	public static boolean replacesClouds(float partial) {
		var scene=RiteScene.current;
		if (scene==null || shader==null) return false;
		float t=scene.time(partial);
		return t>=50 && t<530;
	}

	static void draw(Matrix4f view,Matrix4f projection,float yaw,float t) {
		if (shader==null || t<=42 || t>=555) return;
		// Transform the four screen rays into the eye's local coordinate frame.
		// Removing translation keeps the vortex centred even during crane shots.
		var sky=new Matrix4f(view).setTranslation(0,0,0)
				.rotateY((float)Math.toRadians(180-yaw)).rotateX((float)Math.toRadians(1+31*EYE_RISE));
		var rays=new Matrix4f(projection).mul(sky).invert();
		var options=Minecraft.getInstance().options;
		// Only light the cloud banks. The last discharge dies away before
		// the pupil opens, leaving the eye as the single source of light.
		float flash=options.hideLightningFlash().get()?0:options.screenEffectScale().get().floatValue();
		flash*=1-ease(259,273,t);
		shader.safeGetUniform("EyeRay").set(rays);
		shader.safeGetUniform("Storm").set(t,ease(42,77,t),ease(243,278,t),flash);
		var previous=RenderSystem.getShader();
		RenderSystem.depthMask(false);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		try {
			RenderSystem.setShader(() -> shader);
			var quad=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
			quad.addVertex(-1,-1,0).setUv(-1,-1);
			quad.addVertex(1,-1,0).setUv(1,-1);
			quad.addVertex(1,1,0).setUv(1,1);
			quad.addVertex(-1,1,0).setUv(-1,1);
			BufferUploader.drawWithShader(quad.buildOrThrow());
		} finally {
			RenderSystem.setShader(() -> previous);
			RenderSystem.depthMask(true);
			RenderSystem.disableBlend();
		}
	}
}
