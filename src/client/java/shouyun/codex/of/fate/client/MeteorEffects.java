package shouyun.codex.of.fate.client;

import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.Meteor;
import shouyun.codex.of.fate.client.mixin.StarfallCacheAccess;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** A cast is identified by its server tick even when its owner leaves tracking range. */
public final class MeteorEffects {
	private static final Map<Integer, Fall> falls = new LinkedHashMap<>();
	private static Fall sky;

	static final class Fall {
		final int owner;
		final long start;
		final Vec3 forward;
		Vec3 target;
		Vec3[] sites;
		Vec3 surveyed, initial;
		boolean crater, expanded;
		int phase, age, silence;
		MeteorCamera guide;
		SoundInstance sound;

		Fall(Meteor msg) {
			owner = msg.casterId();
			forward = msg.forward();
			locate(msg);
			start = msg.startTick();
			var mc = Minecraft.getInstance();
			if (owner == mc.player.getId() && msg.phase() == Meteor.START) {
				if (mc.options.screenEffectScale().get() > 0) guide = new MeteorCamera(mc);
				// Expand storage only. Neither the player's graphics settings nor the vanilla tracking view change.
				if (radius(mc) < 24) {
					mc.level.getChunkSource().updateViewRadius(24);
					expanded = true;
				}
			}
		}

		private static int radius(Minecraft mc) {
			return ((StarfallCacheAccess) mc.getConnection()).codexOfFate$serverRadius();
		}

		void locate(Meteor msg) {
			// A distant column can be unloaded at cast start. Ease to its surveyed height
			// during the telephoto shot, before the first meteor starts its steep dive.
			initial = target;
			surveyed = msg.target();
			if (initial == null || msg.phase() != Meteor.LOCK) target = surveyed;
			sites = msg.sites();
			crater = msg.crater();
		}

		void finish() {
			stop();
			var mc = Minecraft.getInstance();
			if (expanded && mc.level != null && mc.getConnection() != null)
				mc.level.getChunkSource().updateViewRadius(radius(mc));
			expanded = false;
		}

		float time(float partial) {
			// Wait for confirmation at both edges. A delayed cancel must never cause a phantom explosion.
			return Math.min(age + partial, phase == 0 ? Meteor.CAST : phase == 2 ? Meteor.IMPACT - .001f : Meteor.END);
		}

		void stop() {
			if (sound != null) Minecraft.getInstance().getSoundManager().stop(sound);
			sound = null;
		}

		void play(String cue) {
			stop();
			var mc = Minecraft.getInstance();
			float gain = 1 - .92f*ease(40, 384, (float)mc.player.position().distanceTo(target));
			if (owner == mc.player.getId()) gain = 1;
			sound = new SimpleSoundInstance(CodexOfFate.id("meteor." + cue), SoundSource.PLAYERS,
					.86f*gain, 1, SoundInstance.createUnseededRandom(), false, 0,
					SoundInstance.Attenuation.NONE, 0, 0, 0, true);
			mc.getSoundManager().play(sound);
		}

		boolean tick(Minecraft mc) {
			if (guide != null && !guide.update(mc)) guide = null;
			if (phase == Meteor.LOCK && age <= Meteor.CAST+30 && initial != null)
				target = initial.lerp(surveyed, ease(Meteor.CAST, Meteor.CAST+30, age));
			if (mc.player != null && owner == mc.player.getId() && guide == null && age < Meteor.CAST && age % 30 == 0)
				mc.player.displayClientMessage(Component.translatable(
						"spell.codex-of-fate.meteor." + (crater ? "warning" : "visual"),
						(int)Math.floor(target.x), (int)Math.floor(target.z)), true);
			if (++age >= Meteor.END || (phase == 0 && age > Meteor.CAST + 160)
					|| (phase == 2 && age > Meteor.IMPACT + 160)) {
				finish();
				return true;
			}
			if (silence > 0 && --silence == 0) play("impact");
			return false;
		}
	}

	static void register() {
		MeteorSky.register();
		ClientPlayNetworking.registerGlobalReceiver(Meteor.TYPE, (msg, ctx) -> receive(msg));
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, level) -> clear());
		ClientPlayConnectionEvents.DISCONNECT.register((connection, mc) -> clear());
		ClientTickEvents.END_WORLD_TICK.register(world -> {
			if (falls.isEmpty()) return;
			var mc = Minecraft.getInstance();
			falls.values().removeIf(event -> event.tick(mc));
			chooseSky(mc);
		});
		WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
			if (!latePass()) render(ctx);
		});
		WorldRenderEvents.LAST.register(ctx -> {
			if (latePass()) render(ctx);
		});
	}

	private static void clear() {
		falls.values().forEach(Fall::stop);
		falls.clear();
		sky = null;
		MeteorSky.release();
	}

	private static void receive(Meteor msg) {
		var mc = Minecraft.getInstance();
		Fall f = falls.get(msg.casterId());
		if (f != null && msg.startTick() < f.start) return;
		if (msg.phase() == Meteor.CANCEL) {
			if (f != null && f.start == msg.startTick()) {
				f.finish();
				falls.remove(f.owner);
				chooseSky(mc);
			}
			return;
		}
		boolean joined = f == null || f.start != msg.startTick();
		if (joined) {
			if (f != null) f.finish();
			f = new Fall(msg);
			falls.put(f.owner, f);
		} else {
			if (f.phase >= msg.phase()) return;
			f.locate(msg);
		}
		f.phase = msg.phase();
		f.age = switch (f.phase) {
			case Meteor.LOCK -> Meteor.CAST;
			case Meteor.HIT -> Meteor.IMPACT;
			default -> 0;
		};
		if (joined && f.owner != mc.player.getId() && f.phase != Meteor.HIT) {
			int end = f.phase == Meteor.START ? Meteor.CAST : Meteor.IMPACT;
			f.age = Math.clamp(mc.level.getGameTime() - f.start, f.age, end - 1);
		}
		if (f.phase == Meteor.HIT) {
			f.stop();
			// Give the leading pressure front a short silent beat. Distant listeners hear it later.
			if (f.owner == mc.player.getId()) f.play("impact");
			else f.silence = 1 + (int)(mc.player.position().distanceTo(f.target)/17);
		} else f.play(f.phase == 0 ? "gather" : "fall");
		chooseSky(mc);
	}

	// One cloud deck and one screen pass, even when several players cast together.
	private static void chooseSky(Minecraft mc) {
		sky = null;
		if (mc.player == null) return;
		double best = Double.MAX_VALUE;
		for (Fall f : falls.values()) {
			double d = mc.player.position().distanceTo(f.target);
			double score = d - (f.owner == mc.player.getId() ? 4096 : 0) + (f.phase == 3 ? 6*(f.age-Meteor.IMPACT) : 0);
			if (score < best) { sky = f; best = score; }
		}
		if (sky == null) MeteorSky.release();
	}

	static Fall guided() { return sky != null && sky.guide != null ? sky : null; }

	public static boolean cinematic(float partial) {
		return MeteorCamera.active();
	}

	public static float lowerHands(float partial) {
		return MeteorCamera.active() ? 1 : 0;
	}

	/** Raise the rendered player only. The server hitbox, movement and fall distance stay untouched. */
	public static double levitation(Entity entity, float partial) {
		if (!(entity instanceof Player) || entity.isPassenger()) return 0;
		var event = falls.get(entity.getId());
		if (event == null) return 0;
		float t = event.time(partial);
		return 1.25*ease(18,67,t)*(1-ease(119,148,t));
	}

	public static boolean clouds(float partial) {
		if (RewindScene.remote()) return true;
		if (sky == null || !MeteorSky.ready()) return false;
		float t = sky.time(partial);
		return t > 16 && t < Meteor.END;
	}

	static float lens(float partial) {
		if (sky == null) return 0;
		float t = sky.time(partial);
		return ease(22, 60, t)*(1-ease(273, 344, t));
	}

	static float pulse(float partial) {
		if (sky == null || Minecraft.getInstance().options.hideLightningFlash().get()) return 0;
		float t = sky.time(partial);
		return ease(239, 241, t)*(1-ease(241, 253, t));
	}

	static int cooldownSeconds() {
		var p = Minecraft.getInstance().player;
		return p == null ? 0 : (Meteor.remaining(p) + 19) / 20;
	}

	private static float motion() {
		var options = Minecraft.getInstance().options;
		return options.hideLightningFlash().get() ? 0 : options.screenEffectScale().get().floatValue();
	}

	// In the aerial cuts the same fog must cover the water and the shore. Vanilla
	// composites translucent water after entities.
	private static boolean latePass() {
		return guided() != null && sky.age >= 156;
	}

	private static void render(WorldRenderContext ctx) {
		if (sky == null) return;
		float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
		float motion = motion();
		MeteorSky.atmosphere(ctx, sky, sky.time(partial), motion);
		for (Fall f : falls.values()) MeteorSky.rock(ctx, f, f.time(partial));
		for (Fall f : falls.values()) {
			MeteorSky.fragments(ctx, f, partial, motion, f == sky);
		}
	}
}
