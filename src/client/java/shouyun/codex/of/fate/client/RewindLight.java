package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import shouyun.codex.of.fate.CodexOfFate;

/** Reconstruct positions from the real scene depth so hills, buildings, the
 * caster, and newly restored ground can all occlude the hands of the dial. */
final class RewindLight {
	private static ShaderInstance shader;
	private static TextureTarget scene;

	static void register() {
		RewindStones.register();
		CoreShaderRegistrationCallback.EVENT.register(ctx ->
				ctx.register(CodexOfFate.id("rewind"),DefaultVertexFormat.POSITION_TEX,s -> shader=s));
	}

	static void release() {
		if (scene == null) return;
		scene.destroyBuffers();
		scene=null;
		Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
	}

	static void draw(WorldRenderContext ctx,RewindScene s,float t) {
		if (shader == null) return;
		var mc=Minecraft.getInstance();
		var main=mc.getMainRenderTarget();
		if (scene==null) scene=new TextureTarget(main.width,main.height,true,Minecraft.ON_OSX);
		else if (scene.width!=main.width || scene.height!=main.height)
			scene.resize(main.width,main.height,Minecraft.ON_OSX);
		scene.copyDepthFrom(main);
		main.bindWrite(true);
		scene.bindRead();
		GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,0,0,main.width,main.height);
		scene.unbindRead();
		boolean remote=RewindScene.remote();
		var anchor=remote ? s.focus : s.start;
		var eye=ctx.camera().getPosition().subtract(anchor);
		var delta=s.focus.subtract(anchor);
		float power=mc.options.screenEffectScale().get().floatValue();
		float motion=mc.options.hideLightningFlash().get() ? 0 : power;
		float radius=Math.clamp(16*mc.options.getEffectiveRenderDistance()-12,58,158);
		shader.safeGetUniform("Unproject").set(new Matrix4f(ctx.projectionMatrix()).mul(ctx.positionMatrix()).invert());
		shader.safeGetUniform("Eye").set((float)eye.x,(float)eye.y,(float)eye.z);
		shader.safeGetUniform("Clock").set(t,remote ? 2f : s.crater ? 1f : 0f,power,motion);
		shader.safeGetUniform("Ground").set((float)delta.x,(float)delta.y,(float)delta.z,radius);
		var previous=RenderSystem.getShader();
		int a=RenderSystem.getShaderTexture(0),b=RenderSystem.getShaderTexture(1);
		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableBlend();
		try {
			RenderSystem.setShaderTexture(0,scene.getDepthTextureId());
			RenderSystem.setShaderTexture(1,scene.getColorTextureId());
			RenderSystem.setShader(() -> shader);
			var quad=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
			quad.addVertex(-1,-1,0).setUv(0,0);
			quad.addVertex(1,-1,0).setUv(1,0);
			quad.addVertex(1,1,0).setUv(1,1);
			quad.addVertex(-1,1,0).setUv(0,1);
			BufferUploader.drawWithShader(quad.buildOrThrow());
		} finally {
			RenderSystem.setShaderTexture(0,a);
			RenderSystem.setShaderTexture(1,b);
			RenderSystem.setShader(() -> previous);
			RenderSystem.depthMask(true);
			RenderSystem.enableDepthTest();
		}
	}
}
