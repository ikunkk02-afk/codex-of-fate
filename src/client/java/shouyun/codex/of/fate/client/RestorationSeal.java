package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.joml.Matrix4f;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.Spell;

public final class RestorationSeal {
	private static final ResourceLocation ENGRAVING = CodexOfFate.id("textures/restore/engraving.png");
	private static ShaderInstance shader;
	public static boolean active() {
		var mc = Minecraft.getInstance();
		return mc.screen == null && mc.player != null && mc.player.isUsingItem()
				&& Spell.RESTORE.selected(mc.player.getUseItem());
	}

	static void register() {
		CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(CodexOfFate.id("restoration"),
				DefaultVertexFormat.POSITION_TEX, loaded -> shader = loaded));

	}

	private static float ease(float value) {
		float x = Math.clamp(value, 0, 1);
		return x*x*(3-2*x);
	}

	// After the first-person model, before the crosshair, item bar and action text.
	public static void draw(float partial) {
		var mc = Minecraft.getInstance();
		if (shader == null || MeteorCamera.active() || mc.options.hideGui || !mc.options.getCameraType().isFirstPerson()
				|| mc.screen != null || mc.player == null || !CastingHands.restoring()) return;
		render(Math.min(1, CastingHands.ticks(partial)/Spell.RESTORE_TICKS), CastingHands.age(partial));
	}

	private static float originX, originY;

	static void anchor(Matrix4f leaf) {
		Vector3f spine = leaf.transformPosition(5.1f/16, 0, 0, new Vector3f());
		RenderSystem.getModelViewMatrix().transformPosition(spine);
		RenderSystem.getProjectionMatrix().transformProject(spine);
		var target = Minecraft.getInstance().getMainRenderTarget();
		originX = .5f*spine.x*target.width/target.height;
		originY = .5f-.5f*spine.y;
	}

	private static void render(float t, float age) {
		float opacity = ease(t/.3f)*(1-ease(age*(t < 1 ? 2.5f : 1)));
		if (opacity <= 0) return;
		var mc = Minecraft.getInstance();
		float power = mc.options.hideLightningFlash().get() ? 0 : mc.options.screenEffectScale().get().floatValue();
		var target = mc.getMainRenderTarget();
		float aspect = (float)target.width/target.height;
		var previous = RenderSystem.getShader();
		int texture = RenderSystem.getShaderTexture(0);
		shader.safeGetUniform("Origin").set(originX, originY);
		shader.safeGetUniform("Phase").set(t,age,opacity,power);
		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		try {
			RenderSystem.setShaderTexture(0, ENGRAVING);
			RenderSystem.setShader(() -> shader);
			var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
			float width = Math.min(.72f, aspect*.5f);
			b.addVertex(-2*width/aspect,-1,0).setUv(-width,1);
			b.addVertex( 2*width/aspect,-1,0).setUv( width,1);
			b.addVertex( 2*width/aspect, 1,0).setUv( width,0);
			b.addVertex(-2*width/aspect, 1,0).setUv(-width,0);
			sparks(b, aspect, t, age);
			BufferUploader.drawWithShader(b.buildOrThrow());
		} finally {
			RenderSystem.setShaderTexture(0,texture);
			RenderSystem.setShader(() -> previous);
			RenderSystem.defaultBlendFunc();
			RenderSystem.disableBlend();
			RenderSystem.depthMask(true);
			RenderSystem.enableDepthTest();
		}
	}

	// A fixed distribution keeps each mote on the same path at any frame rate.
	private static void sparks(BufferBuilder b, float aspect, float t, float age) {
		for (int i = 0; i < 56; i++) {
			float u = (i*.618034f + t*.82f + age*.37f)%1;
			float angle = i*1.73f + u*1.3f;
			float spread = (.12f+.38f*u)*ease(t*3) + age*.25f;
			float x = 2*spread*(float)Math.cos(angle)/aspect;
			float y = -.43f + 1.38f*u + .1f*(float)Math.sin(i*3.4);
			float size = (i%5==0 ? .061f : .021f)*(float)Math.sin(Math.PI*u);
			float light = size*23*(i%3==0 ? -1 : 1);
			float w = size/aspect;
			b.addVertex(x-w,y-size,light).setUv(-1,1);
			b.addVertex(x+w,y-size,light).setUv(1,1);
			b.addVertex(x+w,y+size,light).setUv(1,-1);
			b.addVertex(x-w,y+size,light).setUv(-1,-1);
		}
	}
}
