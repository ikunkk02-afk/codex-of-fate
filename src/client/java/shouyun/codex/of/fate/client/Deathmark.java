package shouyun.codex.of.fate.client;

import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.EarthRift;
import shouyun.codex.of.fate.Severance;
import shouyun.codex.of.fate.Spell;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** The hand engraving and each victim's blade share a shader, with one texture per batch. */
public final class Deathmark {
	private static ShaderInstance shader;
	private static final RenderType LIGHT = light("codex_deathmark", "textures/particle/deathmark_impact.png");
	private static final RenderType PALM = light("codex_deathmark_palm", "textures/spell/deathmark_palm.png");
	private static final List<Slash> cuts = new ArrayList<>();
	private static final int STAR = 0, RIM = 1, STROKE = 2, FINISHER = 3, EMBER = 4,
			ACCENT = 5, CONTACT = 6, SHARD = 7, SHOCK = 8, EYE = 9;
	private static final SoundEvent SLICE = SoundEvent.createVariableRangeEvent(CodexOfFate.id("deathmark.slice"));
	private static final SoundEvent CRUSH = SoundEvent.createVariableRangeEvent(CodexOfFate.id("deathmark.crush"));
	private static final SoundEvent CLEAVE = SoundEvent.createVariableRangeEvent(CodexOfFate.id("deathmark.cleave"));
	private static long lastBlastMs = -1;
	// Four phrases. The steep returning blade alternates with a wider crossing cut.
	private static final int[] ANGLES = {-46, 31, -68, 12, 53, -39, 22, -18, -26, 64, -49, 24, 33, -58, 47, -9};

	private static RenderType light(String name, String texture) {
		return RenderType.create(name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 16384,
				RenderType.CompositeState.builder()
						.setShaderState(new RenderStateShard.ShaderStateShard(() -> shader))
						.setTextureState(new RenderStateShard.TextureStateShard(CodexOfFate.id(texture), false, false))
						.setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
						.setCullState(RenderStateShard.NO_CULL)
						.setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
	}

	public static boolean active(LivingEntity player) {
		return player.isUsingItem() && Spell.SEVERANCE.selected(player.getUseItem());
	}

	static void register() {
		DeathmarkImpact.register();
		CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(CodexOfFate.id("deathmark"),
				DefaultVertexFormat.POSITION_TEX_COLOR, program -> shader = program));
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, world) -> {
			cuts.clear();
			lastBlastMs = -1;
		});
		ClientTickEvents.END_WORLD_TICK.register(world -> cuts.removeIf(c -> world.getGameTime()-c.birth >= c.duration()));
		ClientPlayNetworking.registerGlobalReceiver(Severance.TYPE, (event, ctx) -> {
			var world = ctx.player().level();
			Mob nearest = null;
			boolean lethal = false;
			int kills = 0;
			for (var mark : event.marks()) {
				if (!(world.getEntity(mark.id()) instanceof Mob mob)) continue;
				if (mark.lethal()) kills++;
				if (!mob.isInvisible()) strike(mob, event, mark.lethal());
				if (nearest == null || mark.lethal() && !lethal
						|| mark.lethal() == lethal && mob.distanceToSqr(ctx.player()) < nearest.distanceToSqr(ctx.player())) {
					nearest = mob;
					lethal = mark.lethal();
				}
			}
			// One positional impulse per confirmed volley, even in a crowd.
			if (nearest != null) {
				Vec3 at = event.source().add(0,1.3,0).lerp(nearest.getBoundingBox().getCenter(), .52);
				float pitch = .94f + world.random.nextFloat() * .12f;
				float gain = lethal ? blastVolume(at, kills) : event.heavy() ? .87f : .72f;
				world.playLocalSound(at.x, at.y, at.z, lethal ? CLEAVE : event.heavy() ? CRUSH : SLICE,
						SoundSource.PLAYERS, gain, pitch, false);
			}
		});
		WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
			if (shader == null || cuts.isEmpty()) return;
			var out = ctx.consumers().getBuffer(LIGHT);
			for (var cut : cuts) cut.draw(ctx, out);
		});
	}

	// Leave headroom for overlapping mob death sounds and the previous blast's tail.
	private static float blastVolume(Vec3 at, int kills) {
		long now = Util.getMillis();
		float recovery = lastBlastMs < 0 ? 1 : .28f + .72f*ease(65, 440, now-lastBlastMs);
		if (at.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < 16*16) {
			lastBlastMs = now;
		}
		return (kills > 1 ? .68f : 1f) * recovery;
	}

	public static float surge(float ticks) {
		float phase = (ticks + Severance.INTERVAL - 2) % Severance.INTERVAL;
		if (ticks < 2) return 0;
		if (phase >= Severance.ACCENT - 1) return 1 - ease(6, 9.8f, phase);
		return .36f * (1 - ease(0, 1.85f, phase % 2));
	}

	public static void palm(PoseStack pose, MultiBufferSource buffers, float ticks, float lift, float radius) {
		if (shader == null || lift <= .01f) return;
		float charge = ease(2, 20, ticks);
		float pulse = surge(ticks);
		float r = radius * lift * (.75f + .25f*charge + .055f*pulse);
		var out = buffers.getBuffer(PALM);
		pose.pushPose();
		pose.scale(r,r,r);
		// Rotate whole sprites. Each 32px inset uses half the width of the 64px rim.
		float rim = 1.17f, inset = rim / 2;
		pose.pushPose();
		pose.mulPose(Axis.ZP.rotation(-ticks*Mth.TWO_PI/200));
		quad(out, pose.last().pose(), 0,0,0, inset,inset, pulse, STAR, lift);
		pose.popPose();
		// Keep the eye upright, opening on lift and flashing a slash on the heavy beat.
		int frame = ticks < 6 ? 0 : pulse > .8f ? 2 : 1;
		quad(out, pose.last().pose(), 0,0,.028f, inset,inset, frame, EYE, lift);
		pose.translate(0,0,.06f);
		pose.mulPose(Axis.YP.rotation(.04f*Mth.sin(ticks*.09f)));
		pose.pushPose();
		pose.mulPose(Axis.ZP.rotation(ticks*Mth.TWO_PI/100));
		quad(out, pose.last().pose(), 0,0,0, rim,rim, pulse, RIM, lift);
		pose.popPose();
		for (int i=0;i<16;i++) {
			float phase = (i*.618034f + ticks*.036f) % 1;
			float a = i*2.4f - ticks*.045f - phase*.85f;
			float orbit = 1.42f - phase*.79f, size = rim/64 * (i%4 == 0 ? 3 : 1);
			quad(out, pose.last().pose(), Mth.cos(a)*orbit, Mth.sin(a)*orbit, .5f-phase,
					size, size, i%4, EMBER, lift*Mth.sin(phase*Mth.PI));
		}
		pose.popPose();
	}

	private static void strike(Mob mob, Severance event, boolean lethal) {
		Vec3 ray = mob.position().subtract(event.source()).multiply(1,0,1).normalize();
		if (ray.lengthSqr() < .5) ray = new Vec3(0,0,1);
		Vec3 right = new Vec3(-ray.z, 0, ray.x);
		int beat = event.beat() & 15;
		int mirror = (mob.getId() & 1) == 0 ? 1 : -1;
		int direction = (beat & 1) == 0 ? mirror : -mirror;
		float tilt = (lethal ? 12 : ANGLES[beat]) * mirror * Mth.DEG_TO_RAD;
		Vec3 along = right.scale(Mth.cos(tilt)).add(0, Mth.sin(tilt), 0);
		Vec3 normal = right.scale(-Mth.sin(tilt)).add(0, Mth.cos(tilt), 0);
		if (lethal) {
			RiftSplit.sever(mob, new EarthRift.Split(mob.getId(), normal, along));
			if (event.casterView()) DeathmarkImpact.offer(mob.getBoundingBox().getCenter(), along.scale(direction));
		}
		if (cuts.size() >= 192) return;

		float w = mob.getBbWidth(), h = mob.getBbHeight();
		float scale = Mth.clamp(w*.68f + h*.31f, .48f, 3.2f);
		float seed = mob.getId() * .73f + beat * 2.4f;
		// Alternate the point of contact between flank, shoulder and ribs.
		double y = lethal ? .5 : .56 + .145 * Mth.cos(seed);
		Vec3 local = right.scale(lethal ? 0 : w*.31*Mth.sin(seed)).add(0, h*y, 0)
				.subtract(ray.scale(w*.71));
		double birth = mob.level().getGameTime() + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
		cuts.add(new Slash(mob, local, along.scale(direction), normal, ray.reverse(),
				scale, direction, seed, lethal, event.heavy(), birth));
	}

	/** Rock the model around its feet, without moving the hitbox or the player's camera. */
	public static void recoil(LivingEntity entity, PoseStack pose, float partial) {
		if (cuts.isEmpty() || !(entity instanceof Mob) || !entity.isAlive()) return;
		for (int i=cuts.size()-1; i>=0; --i) {
			Slash cut = cuts.get(i);
			if (cut.mob != entity) continue;
			float t = (float)(entity.level().getGameTime() - cut.birth) + partial;
			float amount = (cut.heavy ? 1.55f : 1) * (1-ease(.26f,cut.heavy ? 3.4f : 2.1f,t));
			pose.mulPose(Axis.ZP.rotation(cut.direction * amount * .048f));
			pose.mulPose(Axis.XP.rotation(-amount * .044f));
			return;
		}
	}

	private record Slash(Mob mob, Vec3 local, Vec3 along, Vec3 normal, Vec3 front, float scale, int direction,
			float seed, boolean lethal, boolean heavy, double birth) {
		int duration() { return lethal ? 10 : heavy ? 6 : 5; }

		void draw(WorldRenderContext ctx, VertexConsumer out) {
			float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
			float age = (float)(ctx.world().getGameTime()-birth) + partial;
			float t = Mth.clamp(age/duration(),0,1);
			Vec3 offset = mob.getPosition(partial).add(local).subtract(ctx.camera().getPosition());
			// Bound the projected size when a charging mob puts its chest against the camera.
			float depth = ctx.camera().getLookVector().dot((float)offset.x, (float)offset.y, (float)offset.z);
			if (depth <= .1f) return;
			float opacity = ease(.1f,.4f,depth) * (.37f + .63f*ease(.4f,2.4f,depth));
			var matrix = new Matrix4f().translation((float)offset.x, (float)offset.y, (float)offset.z)
					.m00((float)along.x).m01((float)along.y).m02((float)along.z)
					.m10((float)normal.x).m11((float)normal.y).m12((float)normal.z)
					.m20((float)front.x).m21((float)front.y).m22((float)front.z);
			ctx.matrixStack().last().pose().mul(matrix, matrix);
			matrix.scale(Math.min(scale, .43f*depth));
			int layer = lethal ? FINISHER : heavy ? ACCENT : STROKE;
			float length = lethal ? 2.5f : heavy ? 1.66f : 1.22f+.13f*Mth.cos(seed);
			float sweep = ease(0,.38f,t);
			quad(out, matrix, -.08f+.22f*sweep,0,0, length, lethal ? .87f : .62f, t, layer, opacity);

			// The bright core is short-lived. The shock front and sparks outlive it.
			boolean strong = lethal || heavy;
			if (strong) {
				float r = (lethal ? 1.61f : 1.02f) * (.07f+.93f*(1-(1-t)*(1-t)));
				quad(out, matrix, 0,0,0, r,r*.77f, t, SHOCK, opacity*(1-t));
			}
			int count = lethal ? 30 : strong ? 17 : 10;
			float travel = 1-(1-t)*(1-t);
			var shard = new Matrix4f();
			for (int i=0; i<count; i++) {
				float angle = seed + i*2.4f;
				float speed = .73f+.34f*Mth.cos(i*17.34f+seed);
				float reach = (.04f+travel*speed) * (lethal ? 1.98f : strong ? 1.33f : 1);
				float x = Mth.cos(angle)*reach + .22f*travel;
				float y = Mth.sin(angle)*reach - .26f*t*t;
				float z = (.29f+.23f*Mth.cos(i*9.2f))*travel;
				float size = (.04f+speed*.13f)*(1-t);
				shard.set(matrix).translate(x,y,z).rotateZ(angle);
				quad(out, shard, 0,0,0, size, .009f+.095f*size, t, SHARD, opacity*(1-t*t));
			}
			float flash = 1 - ease(.35f,lethal ? 3.7f : strong ? 2.45f : 1.85f,age);
			if (flash > 0) {
				float size = (lethal ? .65f : strong ? .42f : .30f) * (.6f+.4f*flash);
				quad(out, matrix, 0,0,.025f, size*.88f, size, t, CONTACT, opacity*flash);
			}
		}
	}

	// Encode the layer's time, pulse or sprite index per quad so players can charge independently.
	private static void quad(VertexConsumer out, Matrix4f pose, float x, float y, float z, float w, float h,
			float ticks, int layer, float opacity) {
		int whole = (int)ticks;
		int color = (int)(255*opacity)<<24 | (whole%200)<<16 | (int)((ticks-whole)*255)<<8 | layer;
		for (int i=0; i<4; i++) {
			int u = i == 1 || i == 2 ? 1 : -1, v = i < 2 ? -1 : 1;
			out.addVertex(pose,x+w*u,y+h*v,z).setUv(u,v).setColor(color);
		}
	}
}
