package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import shouyun.codex.of.fate.CodexOfFate;

import static shouyun.codex.of.fate.client.RiteScene.ease;
import static shouyun.codex.of.fate.RiteTimeline.EYE_OPEN;

/** Warm highlights from the actual scene, including the sky and book, but never the HUD. */
public final class RiteLens {
	private static ShaderInstance shader;
	private static TextureTarget glow, scratch;
	private static float sourceX,sourceY,scatter;

	// Project the emitter through the very same transform the altar used this frame.
	// The radial pass gathers actual visible light, including gaps between the pillars.
	static void light(WorldRenderContext ctx,float t,Vec3 camera,float yaw,float gaze) {
		scatter=0;
		Vec3 light;
		if (t<61) {
			light=new Vec3(0,1.55,0);
			scatter=ease(9,14,t)*(1-ease(42,61,t));
		} else if (t>=EYE_OPEN && t<414) {
			light=RiteWeather.pupil(camera,gaze);
			scatter=.53f+.34f*ease(EYE_OPEN,EYE_OPEN+5,t);
		} else if (t>=414 && t<517) {
			light=new Vec3(0,RiteBook.height(t),0);
			scatter=ease(414,436,t)*(1-ease(466,517,t));
		} else return;
		Vec3 d=light.subtract(camera).yRot(-yaw);
		var p=new Vector4f((float)d.x,(float)d.y,(float)d.z,1)
				.mul(ctx.positionMatrix()).mul(ctx.projectionMatrix());
		if (p.w<=0) { scatter=0; return; }
		sourceX=.5f+.5f*p.x/p.w;
		sourceY=.5f+.5f*p.y/p.w;
		float distance=Math.max(Math.abs(sourceX-.5f),Math.abs(sourceY-.5f));
		scatter*=1-ease(.39f,.5f,distance);
	}

	static void register() {
		CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(CodexOfFate.id("rite_lens"),
				DefaultVertexFormat.POSITION_TEX, loaded -> shader = loaded));
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, world) -> release(mc));
	}

	private static void release(Minecraft mc) {
		if (glow == null) return;
		glow.destroyBuffers();
		scratch.destroyBuffers();
		glow = scratch = null;
		mc.getMainRenderTarget().bindWrite(true);
	}

	private static float beat(float t, float peak, float decay) {
		return ease(peak-2, peak, t) * (1-ease(peak, peak+decay, t));
	}

	public static void draw(float partial) {
		float meteor = MeteorEffects.lens(partial);
		if (RiteScene.current == null && glow == null && meteor == 0) return;
		var mc = Minecraft.getInstance();
		boolean fall = meteor > 0 && RiteScene.current == null;
		float strength = (fall ? meteor : RiteScene.frame(partial)) * mc.options.screenEffectScale().get().floatValue();
		if (shader == null || strength <= 0 || mc.level == null) {
			release(mc);
			return;
		}
		float t = fall ? 0 : RiteScene.current.time(partial);
		if (fall) scatter = 0;
		float pulse = mc.options.hideLightningFlash().get() ? 0 :
				fall ? MeteorEffects.pulse(partial) :
				.64f*beat(t,12,8) + .67f*beat(t,22,8) + .69f*beat(t,32,8) + beat(t,42,11)
				+ (t<EYE_OPEN ? 0 : .38f*beat(t,EYE_OPEN,4)) + .52f*beat(t,352,9) + beat(t,406,11)
				+ .87f*beat(t,443,14) + .55f*beat(t,504,12);
		var main = mc.getMainRenderTarget();
		int w = Math.max(1, main.width/4), h = Math.max(1, main.height/4);
		if (glow == null || glow.width != w || glow.height != h) {
			release(mc);
			glow = new TextureTarget(w, h, false, Minecraft.ON_OSX);
			scratch = new TextureTarget(w, h, false, Minecraft.ON_OSX);
			glow.setFilterMode(GL11.GL_LINEAR);
			scratch.setFilterMode(GL11.GL_LINEAR);
		}

		var previous = RenderSystem.getShader();
		int texture = RenderSystem.getShaderTexture(0);
		shader.safeGetUniform("Lens").set(strength, pulse, fall ? 1 : ease(409,454,t));
		shader.safeGetUniform("Light").set(sourceX,sourceY,scatter);
		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableBlend();
		try {
			RenderSystem.setShader(() -> shader);
			pass(0, main, glow);
			pass(1, glow, scratch);
			pass(2, scratch, glow);
			if (scatter>0) pass(3,glow,scratch);
			// Screen blend the glow, independently attenuating the edges via alpha.
			RenderSystem.enableBlend();
			RenderSystem.blendFuncSeparate(GL11.GL_ONE_MINUS_DST_COLOR, GL11.GL_ONE_MINUS_SRC_ALPHA,
					GL11.GL_ZERO, GL11.GL_ONE);
			pass(4, scatter>0?scratch:glow, main);
		} finally {
			main.bindWrite(true);
			RenderSystem.setShaderTexture(0, texture);
			RenderSystem.setShader(() -> previous);
			RenderSystem.defaultBlendFunc();
			RenderSystem.disableBlend();
			RenderSystem.depthMask(true);
			RenderSystem.enableDepthTest();
		}
	}

	private static void pass(int stage, RenderTarget from, RenderTarget to) {
		to.bindWrite(true);
		RenderSystem.setShaderTexture(0, from.getColorTextureId());
		shader.safeGetUniform("Stage").set((float)stage);
		var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
		quad.addVertex(-1,-1,0).setUv(0,0);
		quad.addVertex(1,-1,0).setUv(1,0);
		quad.addVertex(1,1,0).setUv(1,1);
		quad.addVertex(-1,1,0).setUv(0,1);
		BufferUploader.drawWithShader(quad.buildOrThrow());
	}
}
