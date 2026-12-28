package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.client.ReturningTerrain.Flight;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** One depth-tested pass for the moving edges and the motes that settle behind them. */
final class MendingLight {
	private static ShaderInstance shader;

	static void register(List<Flight> flights) {
		CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(CodexOfFate.id("mending_light"),
				DefaultVertexFormat.POSITION_TEX_COLOR, loaded -> shader = loaded));
		WorldRenderEvents.LAST.register(ctx -> {
			if (!flights.isEmpty() && shader != null) draw(ctx, flights);
		});
	}

	private static void draw(WorldRenderContext ctx, List<Flight> flights) {
		var options = Minecraft.getInstance().options;
		float power = options.screenEffectScale().get().floatValue() * (options.hideLightningFlash().get() ? .5f : 1);
		if (power <= 0) return;
		var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
		var m = new Matrix4f();
		for (var f : flights) {
			if (f.glow <= 0) continue;
			float gold = ease(.61f, .98f, f.progress);
			float alpha = f.glow * power;
			if (f.cube) {
				int rim = color(gold, alpha * (.58f + .28f * gold));
				// Restrict the luminous seams to full cubes. Stairs, plants and fences keep their silhouettes.
				m.set(f.model).scale(.504f);
				for (int i = 0; i < 4; i++) {
					quad(b, m, 1, 0, rim);
					m.rotateY(Mth.HALF_PI);
				}
				quad(b, m.rotateX(Mth.HALF_PI), 1, 0, rim);
				quad(b, m.rotateX(Mth.PI), 1, 0, rim);
			}
			for (int i = 0; i < 2; i++) {
				float a = f.phase + i * 2.4f + f.progress * 2.7f;
				float r = .5f + .39f * Mth.sin(f.progress * Mth.PI);
				float h = .32f + i * .34f + .25f * Mth.cos(a);
				float size = .11f + .072f * Mth.sin(a * 3 + f.progress * 9);
				m.translation(f.model.m30() + r * Mth.cos(a), f.model.m31() + h, f.model.m32() + r * Mth.sin(a))
						.rotate(ctx.camera().rotation()).scale(size);
				quad(b, m, 0, 4, color(i == 0 ? 1 : gold, alpha));
			}
		}
		var mesh = b.build();
		if (mesh == null) return;
		shader.safeGetUniform("Transform").set(new Matrix4f(ctx.projectionMatrix()).mul(ctx.positionMatrix()));
		var previous = RenderSystem.getShader();
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		try {
			RenderSystem.setShader(() -> shader);
			BufferUploader.drawWithShader(mesh);
		} finally {
			RenderSystem.setShader(() -> previous);
			RenderSystem.defaultBlendFunc();
			RenderSystem.disableBlend();
			RenderSystem.enableCull();
			RenderSystem.depthMask(true);
		}
	}

	private static int color(float gold, float alpha) {
		return (int)(alpha * 255) << 24 | (int)(16 + 239 * gold) << 16
				| (int)(250 - 74 * gold) << 8 | (int)(194 - 137 * gold);
	}

	private static void quad(BufferBuilder b, Matrix4f m, float z, float u, int color) {
		b.addVertex(m,-1,-1,z).setUv(u-1,-1).setColor(color);
		b.addVertex(m, 1,-1,z).setUv(u+1,-1).setColor(color);
		b.addVertex(m, 1, 1,z).setUv(u+1, 1).setColor(color);
		b.addVertex(m,-1, 1,z).setUv(u-1, 1).setColor(color);
	}
}
