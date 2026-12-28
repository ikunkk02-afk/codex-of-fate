package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.Judgment;
import shouyun.codex.of.fate.RiteTimeline;
import shouyun.codex.of.fate.Spell;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class JudgmentEffects {
	private static final int FADE = 30;
	static final ResourceLocation SEALS = CodexOfFate.id("textures/judgment/seals.png");
	private static ShaderInstance shader;
	private static final Map<Integer, Cast> casts = new HashMap<>();

	// Snapshot the bearing once. Neither the crosshair nor the target's distance drives the eye.
	private static final class Cast {
		final float yaw;
		int charge;
		int idle;
		boolean struck;
		int[] marks = new int[0];
		List<JudgmentSeals.Strike> impacts = List.of();

		Cast(float yaw) {
			this.yaw = yaw;
		}

		float opacity(float partial) {
			if (struck) return 1 - ease(2, FADE, idle + partial);
			return 1 - ease(1, 9, idle + partial);
		}

		float time(float partial) {
			return struck ? Judgment.CHARGE : Math.min(Judgment.CHARGE - 1, charge + (idle == 0 ? partial : 0));
		}
	}

	static void register() {
		RiteStorm.register();
		CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(CodexOfFate.id("judgment"),
				DefaultVertexFormat.POSITION_TEX, loaded -> shader = loaded));
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> casts.clear());
		ClientTickEvents.END_WORLD_TICK.register(JudgmentEffects::tick);
		JudgmentSeals.register();
		WorldRenderEvents.LAST.register(ctx -> {
			float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
			for (Cast cast : casts.values()) {
				JudgmentSeals.draw(ctx, cast.marks, cast.impacts, cast.time(partial), cast.opacity(partial),
						cast.struck ? cast.idle + partial : -1, partial);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Judgment.Marks.TYPE, (marks, ctx) -> {
			var caster = ctx.player().level().getEntity(marks.casterId());
			if (caster == null) return;
			Cast cast = casts.computeIfAbsent(marks.casterId(), id -> new Cast(caster.getYRot()));
			if (!cast.struck) cast.marks = marks.ids();
		});
		ClientPlayNetworking.registerGlobalReceiver(Judgment.TYPE, (hit, ctx) -> {
			// An observer can be near an impact but beyond the caster's tracking range.
			Cast cast = casts.computeIfAbsent(hit.casterId(), id -> new Cast(Float.NaN));
			var view = ctx.client().gameRenderer.getMainCamera().getPosition();
			cast.impacts = hit.impacts().stream().map(impact -> new JudgmentSeals.Strike(impact, view)).toList();
			cast.struck = true;
			cast.charge = Judgment.CHARGE;
			cast.idle = 0;
			if (hit.casterId() == ctx.player().getId()) {
				RiftImpact.judgment(Float.isFinite(cast.yaw) ? cast.yaw : ctx.player().getYRot());
			}
		});
	}

	private static void tick(ClientLevel world) {
		if (casts.isEmpty() && world.players().isEmpty()) return;
		for (Cast cast : casts.values()) cast.idle++;
		var viewer = Minecraft.getInstance().getCameraEntity();
		for (var player : world.players()) {
			if (viewer == null || player.distanceToSqr(viewer) > Judgment.VIEW_DISTANCE * Judgment.VIEW_DISTANCE
					|| !Spell.JUDGMENT.selected(player.getUseItem())) continue;
			int id = player.getId();
			Cast cast = casts.get(id);
			if (cast != null && cast.struck) continue;
			int charge = player.getTicksUsingItem();
			if (cast == null || charge < cast.charge) {
				cast = new Cast(player.getYRot());
				casts.put(id, cast);
			}
			cast.charge = charge;
			cast.idle = 0;
		}
		casts.values().removeIf(cast -> cast.idle >= (cast.struck ? FADE : 9));
	}

	static float ease(float start, float end, float time) {
		float u = Math.clamp((time - start) / (end - start), 0f, 1f);
		return u * u * (3 - 2 * u);
	}

	public static double sky(ClientLevel world, float partial) {
		if (Minecraft.getInstance().level != world) return 0;
		var rite = RiteScene.current;
		float red = rite == null ? 0 : rite.red(rite.time(partial));
		for (Cast cast : casts.values()) {
			if (Float.isNaN(cast.yaw)) continue;
			red = Math.max(red, ease(0, 40, cast.charge + partial) * cast.opacity(partial));
		}
		return red;
	}

	public static void renderSky(Matrix4f view, Matrix4f projection, float partial) {
		if (shader == null) return;
		var rite = RiteScene.current;
		if (rite != null) {
			float t = rite.time(partial);
			float reveal = ease(246,265,t)*(1-ease(495,520,t));
			if (reveal > 0) {
				float lids = RiteTimeline.aperture(t);
				float since = t-RiteTimeline.EYE_OPEN;
				float focus = .72f-.06f*ease(2,11,since)-.58f*ease(337,402,t)+.85f*ease(403,410,t);
				float gaze = rite.gaze();
				float flash = .08f*lids*(1-ease(0,2,since))
						+.42f*ease(399,406,t)*(1-ease(406,420,t));
				var options = Minecraft.getInstance().options;
				float intensity=options.hideLightningFlash().get()?0:options.screenEffectScale().get().floatValue();
				shader.safeGetUniform("Lids").set(reveal,lids,gaze,focus);
				// Use the ritual clock to avoid layering the spell's long wake flare over the pupil.
				shader.safeGetUniform("Pulse").set(t/20,flash*intensity,0f);
				draw(view,projection,rite.yaw,RiteStorm.EYE_RISE,.66f);
			}
			RiteStorm.draw(view,projection,rite.yaw,t);
		}
		for (Cast cast : casts.values()) {
			if (Float.isNaN(cast.yaw)) continue;
			float t = cast.time(partial);
			if (t <= 40) continue;
			float age = cast.struck ? cast.idle + partial : 0;
			float reveal = ease(40, 49, t) * cast.opacity(partial) * (1 - ease(5, 22, age));
			if (reveal <= 0) continue;
			// Rise, hold the closed seam, then snap open in three ticks and settle.
			float rise = ease(40, 72, t);
			float opening = (1.12f * ease(75, 78, t) - .12f * ease(78, 82, t)) * (1 - ease(3, 14, age));
			float gaze = -ease(82, 89, t) + 2 * ease(94, 102, t) - ease(108, 114, t);
			var options = Minecraft.getInstance().options;
			float intensity = options.hideLightningFlash().get() ? 0 : options.screenEffectScale().get().floatValue();
			float flash = cast.struck ? (1 - ease(1, 7, age))*intensity : 0;
			shader.safeGetUniform("Lids").set(reveal, opening, gaze, focus(t));
			float clock = cast.struck ? Judgment.CHARGE + age : cast.charge + cast.idle + partial;
			shader.safeGetUniform("Pulse").set(clock / 20, flash, 1f);
			draw(view, projection, cast.yaw, rise, 1);
		}
	}

	static float focus(float time) {
		return ease(Judgment.CHARGE - 6, Judgment.CHARGE, time);
	}

	private static void draw(Matrix4f view, Matrix4f projection, float yaw, float rise, float scale) {
		// The eye corners are at x = ±1. At unit distance they span 90° of sky.
		var sky = new Matrix4f(view).setTranslation(0, 0, 0)
				.rotateY((float) Math.toRadians(180 - yaw)).rotateX((float) Math.toRadians(1 + 31 * rise))
				.translate(0, 0, -1).scale(scale);
		var transform = new Matrix4f(projection).mul(sky);
		shader.safeGetUniform("EyeTransform").set(transform);
		var previous = RenderSystem.getShader();
		int previousTexture = RenderSystem.getShaderTexture(0);
		RenderSystem.depthMask(false);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		try {
			RenderSystem.setShaderTexture(0, SEALS);
			RenderSystem.setShader(() -> shader);
			var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
			quad.addVertex(-1.6f, -1.6f, 0).setUv(-1.6f, -1.6f);
			quad.addVertex( 1.6f, -1.6f, 0).setUv( 1.6f, -1.6f);
			quad.addVertex( 1.6f,  1.6f, 0).setUv( 1.6f,  1.6f);
			quad.addVertex(-1.6f,  1.6f, 0).setUv(-1.6f,  1.6f);
			BufferUploader.drawWithShader(quad.buildOrThrow());
		} finally {
			RenderSystem.setShaderTexture(0, previousTexture);
			RenderSystem.setShader(() -> previous);
			RenderSystem.depthMask(true);
			RenderSystem.disableBlend();
		}
	}
}

