package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;
import shouyun.codex.of.fate.CodexOfFate;

/** One impact print per group of visible kills. The server and camera keep running. */
final class DeathmarkImpact {
	private record Cut(Vec3 center, Vec3 tangent) {}
	private record Focus(float x, float y, float dx, float dy, float depthLimit) {}
	private static final List<Cut> pending = new ArrayList<>();
	private static final int HOLD_MS = 110, DURATION_MS = 330, COOLDOWN_MS = 1250;
	private static ShaderInstance shader;
	private static Focus focus;
	private static long offered, started = -1, nextAllowed;

	static void register() {
		CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(CodexOfFate.id("deathmark_impact"),
				DefaultVertexFormat.POSITION_TEX, loaded -> shader = loaded));
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, world) -> {
			cancel();
			nextAllowed = 0;
		});
		WorldRenderEvents.LAST.register(DeathmarkImpact::chooseTarget);
	}

	private static boolean enabled(Minecraft mc) {
		return shader != null && mc.player != null && mc.player.isAlive() && mc.screen == null
				&& mc.getCameraEntity() == mc.player && !mc.options.hideLightningFlash().get()
				&& mc.options.screenEffectScale().get() > 0;
	}

	static void offer(Vec3 center, Vec3 tangent) {
		long now = Util.getMillis();
		if (now < nextAllowed || !enabled(Minecraft.getInstance())) return;
		if (pending.isEmpty()) offered = now;
		pending.add(new Cut(center, tangent));
	}

	private static Vector4f project(WorldRenderContext ctx, Vec3 v, float w) {
		return new Vector4f((float)v.x,(float)v.y,(float)v.z,w)
				.mul(ctx.positionMatrix()).mul(ctx.projectionMatrix());
	}

	private static void chooseTarget(WorldRenderContext ctx) {
		if (pending.isEmpty()) return;
		var mc = Minecraft.getInstance();
		if (!enabled(mc) || Util.getMillis() - offered > 250) {
			cancel();
			return;
		}
		var main = mc.getMainRenderTarget();
		float aspect = (float)main.width / main.height;
		float best = Float.POSITIVE_INFINITY;
		Vec3 camera = ctx.camera().getPosition();
		for (var cut : pending) {
			var q = project(ctx, cut.center.subtract(camera), 1);
			if (q.w <= .05f || Math.abs(q.x) >= q.w || Math.abs(q.y) >= q.w) continue;
			float x = q.x / q.w, y = q.y / q.w;
			float distance = x*x*aspect*aspect + y*y;
			if (distance >= best || ctx.world().clip(new ClipContext(camera, cut.center, ClipContext.Block.VISUAL,
					ClipContext.Fluid.NONE, mc.player)).getType() != HitResult.Type.MISS) continue;

			// Project the actual split plane's tangent, including perspective and camera roll.
			var d = project(ctx, cut.tangent, 0);
			float dx = (d.x - x*d.w)*aspect, dy = d.y - y*d.w;
			float length = (float)Math.hypot(dx,dy);
			// Keep the surface of the target in the foreground, even as the camera approaches it.
			var far = new Vector4f(0,0,-q.w-.85f,1).mul(ctx.projectionMatrix());
			focus = new Focus(.5f+.5f*x,.5f+.5f*y,
					length > .001f ? dx/length : 1, length > .001f ? dy/length : 0, .5f+.5f*far.z/far.w);
			best = distance;
		}
		pending.clear();
		if (focus != null) RiftImpact.captureDepth(mc);
	}

	static void cancel() {
		pending.clear();
		focus = null;
		started = -1;
	}

	static void draw(Minecraft mc) {
		if (focus == null) return;
		long now = Util.getMillis();
		boolean first = started < 0;
		if (!enabled(mc) || !first && now-started >= DURATION_MS) {
			cancel();
			return;
		}
		if (first) {
			started = now;
			nextAllowed = now + COOLDOWN_MS;
		}
		float t = (now-started) / (float)HOLD_MS;
		float strength = mc.options.screenEffectScale().get().floatValue();
		shader.safeGetUniform("Phase").set(t, strength, focus.dx, focus.dy);
		shader.safeGetUniform("DepthLimit").set(focus.depthLimit);
		RiftImpact.composite(mc, shader, focus.x, focus.y, !first && t < 1 && strength >= .5f);
	}
}
