package shouyun.codex.of.fate.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.Rewind;
import shouyun.codex.of.fate.client.mixin.StarfallCacheAccess;

/** One owner-only view. An interrupted shot never cancels a terrain job. */
final class RewindScene {
	static RewindScene current;
	static final int CUT = 52, LOCAL_END = 88;
	final Vec3 focus, start, forward;
	final long cast;
	final boolean crater;
	final RewindStones stones = new RewindStones();
	MeteorCamera guide;
	private final boolean expanded;
	private int age, confirmed, silent;
	private int release = -1;
	private SoundInstance sound;
	double floor = Double.NaN;

	private RewindScene(Minecraft mc, Rewind msg) {
		focus = msg.focus();
		start = mc.player.position();
		cast = msg.cast();
		crater = msg.phase() == Rewind.CRATER;
		var axis = focus.subtract(start).multiply(1,0,1);
		forward = axis.lengthSqr() > 4 ? axis.normalize() : Vec3.directionFromRotation(0,mc.player.getYRot());
		if (mc.options.screenEffectScale().get() > 0 && MeteorEffects.guided() == null) {
			guide = new MeteorCamera(mc);
			if (!guide.update(mc)) guide = null;
		}
		expanded = crater && radius(mc)<27;
		if (expanded) mc.level.getChunkSource().updateViewRadius(27);
		if (guide != null) play(crater ? "reverse" : "tick");
	}

	private static int radius(Minecraft mc) {
		return ((StarfallCacheAccess)mc.getConnection()).codexOfFate$serverRadius();
	}

	private void play(String name) {
		stop();
		sound = new SimpleSoundInstance(CodexOfFate.id("rewind."+name),SoundSource.PLAYERS,
				.84f,1,SoundInstance.createUnseededRandom(),false,0,SoundInstance.Attenuation.NONE,0,0,0,true);
		Minecraft.getInstance().getSoundManager().play(sound);
	}

	private void stop() {
		if (sound != null) Minecraft.getInstance().getSoundManager().stop(sound);
		sound = null;
	}

	static void register() {
		RewindLight.register();
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc,level) -> clear(false));
		ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> clear(false));
		ClientTickEvents.END_WORLD_TICK.register(world -> {
			if (current != null) current.tick(Minecraft.getInstance());
		});
		ClientPlayNetworking.registerGlobalReceiver(Rewind.TYPE,(msg,ctx) -> {
			var mc = ctx.client();
			if (mc.player == null || mc.level == null) return;
			if (msg.phase() == Rewind.CRATER || msg.phase() == Rewind.RIFT) {
				clear(true);
				current = new RewindScene(mc,msg);
			} else if (current != null && current.cast == msg.cast()) {
				if (msg.phase() == Rewind.END) clear(true);
				else current.signal(msg);
			}
		});
		WorldRenderEvents.LAST.register(ctx -> {
			if (current == null || (current.guide == null && !current.crater)) return;
			if (MeteorEffects.guided() != null || RiteScene.current != null) return;
			float t = current.time(ctx.tickCounter().getGameTimeDeltaPartialTick(false));
			if (current.guide != null) RewindLight.draw(ctx,current,t);
			if (current.crater && t >= CUT) current.stones.draw(ctx,current,t);
		});
	}

	private void signal(Rewind msg) {
		silent = 0;
		confirmed = msg.tick();
		if (age+2 < confirmed || age > confirmed+5) age = confirmed;
		if (msg.phase() == Rewind.SEALED) {
			release = 0;
			if (guide != null) play("seal");
		} else if (!msg.cells().isEmpty()) stones.add(msg);
	}

	private void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null) { clear(false); return; }
		if (guide != null && (!guide.update(mc) || MeteorEffects.guided() != null
				|| start.distanceToSqr(mc.player.position()) > 6.25)) {
			guide = null;
			stop();
			RewindLight.release();
		}
		if (release >= 0) release++;
		if (!crater || age < confirmed+5) age++;
		if (crater) stones.expire(time(0));
		if (!crater && age >= LOCAL_END || ++silent > 160 || release > Rewind.REVEAL+4) clear(true);
	}

	float time(float partial) {
		if (!crater) return age+partial;
		// The final pulse and sunrise wait for a real server completion, even
		// when a chunk misses its original arrival tick.
		return release >= 0 ? Rewind.LAST+release+partial : Math.min(Rewind.LAST-.01f,age+partial);
	}

	static MeteorCamera lens() { return current == null ? null : current.guide; }
	static boolean remote() { return lens() != null && current.crater && current.age >= CUT; }

	private static void clear(boolean restore) {
		if (current == null) return;
		var mc = Minecraft.getInstance();
		current.stop();
		if (restore && current.expanded && mc.level != null && mc.getConnection() != null && MeteorEffects.guided() == null)
			mc.level.getChunkSource().updateViewRadius(radius(mc));
		current = null;
		RewindLight.release();
	}
}
