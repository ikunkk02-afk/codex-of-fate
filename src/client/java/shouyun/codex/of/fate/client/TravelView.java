package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.Mana;
import shouyun.codex.of.fate.Passage;
import shouyun.codex.of.fate.SelectSpell;
import shouyun.codex.of.fate.Shadow;
import shouyun.codex.of.fate.Spell;
import shouyun.codex.of.fate.TravelCast;
import shouyun.codex.of.fate.TravelCast.Action;
import shouyun.codex.of.fate.Wayfinder;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** One rebindable key, with separate hold and tap gestures. All effects follow server time. */
public final class TravelView {
	private static final KeyMapping TRAVEL = new KeyMapping("key.codex-of-fate.travel", GLFW.GLFW_KEY_V,
			"key.categories.codex-of-fate");
	private static ShaderInstance shader;
	private static int charging, heldSlot = -1;
	private static boolean wasDown;
	private static long crossingAt;
	private static SoundInstance foldWind;
	private static double glideY, lastFrame = Double.NaN;
	static Vec3 preview;

	static void register() {
		KeyBindingHelper.registerKeyBinding(TRAVEL);
		CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(CodexOfFate.id("travel"),
				DefaultVertexFormat.POSITION_TEX, loaded -> shader = loaded));
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, level) -> {
			wind(mc, false);
			PassageMotion.reset();
			lastFrame = Double.NaN;
			preview = null;
			charging = 0;
			heldSlot = -1;
			wasDown = TRAVEL.isDown();
		});
		ClientTickEvents.END_CLIENT_TICK.register(TravelView::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			crossingAt = 0;
			wind(mc, false);
		});
		HudRenderCallback.EVENT.register((gui, timer) -> hud(gui));
		ShadowScene.register();
		FoldScene.register();
	}

	static Component key() { return TRAVEL.getTranslatedKeyMessage(); }

	private static void wind(Minecraft mc, boolean inside) {
		if (!inside && foldWind != null) {
			mc.getSoundManager().stop(foldWind);
			foldWind = null;
		} else if (inside && foldWind == null) {
			foldWind = new SimpleSoundInstance(CodexOfFate.id("fold.wind"), SoundSource.AMBIENT,
					.55f, 1, SoundInstance.createUnseededRandom(), true, 0, SoundInstance.Attenuation.NONE,
					0, 0, 0, true);
			mc.getSoundManager().play(foldWind);
		}
	}

	private static void tick(Minecraft mc) {
		boolean click = false;
		while (TRAVEL.consumeClick()) click = true;
		boolean down = TRAVEL.isDown();
		boolean pressed = !wasDown && (down || click);
		wasDown = down;
		preview = null;
		var player = mc.player;
		wind(mc, player != null && player.isAlive() && player.level().dimension() == Passage.LEVEL);
		var path = player == null ? null : Passage.of(player);
		if (path != null && path.step(path.age(player)) >= 0) crossingAt = Util.getMillis();
		else if (mc.screen == null) crossingAt = 0;
		if (player == null || !ClientPlayNetworking.canSend(TravelCast.TYPE)) {
			heldSlot = -1;
			charging = 0;
			return;
		}
		boolean ready = mc.screen == null && mc.getOverlay() == null && mc.isWindowActive() && player.isAlive()
				&& !player.isSpectator() && !player.isUsingItem() && !RiteScene.inputLocked();
		int slot = SelectSpell.heldSlot(player);
		var spell = slot == -1 ? null : Spell.current(player.getInventory().getItem(slot));
		if (heldSlot != -1) {
			if (!down || !ready || heldSlot != slot || spell != Spell.SHADOW || Shadow.active(player)) {
				ClientPlayNetworking.send(new TravelCast(Action.RELEASE, heldSlot));
				heldSlot = -1;
				charging = 0;
			} else charging = Math.min(Shadow.HOLD, charging + 1);
		}
		if (!ready) return;
		if (path != null) {
			if (pressed) ClientPlayNetworking.send(new TravelCast(Action.RETURN, slot));
			return;
		}
		if (Shadow.active(player) || spell == null || !spell.movement()) return;
		if (spell == Spell.PASSAGE) {
			preview = Wayfinder.aim(player);
			if (pressed) ClientPlayNetworking.send(new TravelCast(Action.OPEN, slot));
		} else if (pressed && down) {
			ClientPlayNetworking.send(new TravelCast(Action.HOLD, slot));
			heldSlot = slot;
			charging = 1;
		}
	}

	public static float darkness(float partial) {
		var mc = Minecraft.getInstance();
		if (mc.player == null || mc.getCameraEntity() != mc.player || !Shadow.active(mc.player)) return 0;
		return depth(mc.player, partial);
	}

	static float depth(Player player, float partial) {
		float left = Shadow.remaining(player) - partial;
		return ease(0, 8, Shadow.DURATION - left) * ease(0, 10, left);
	}

	public static boolean gliding() {
		var mc = Minecraft.getInstance();
		return mc.player != null && mc.getCameraEntity() == mc.player && Shadow.active(mc.player);
	}

	public static Vec3 lower(Camera camera, float partial) {
		float weight = darkness(partial);
		if (weight <= 0) {
			lastFrame = Double.NaN;
			return null;
		}
		var player = Minecraft.getInstance().player;
		Vec3 from = camera.getPosition();
		double offset = Math.clamp(player.getEyeHeight() - .53, 0, 1.12) * weight;
		// Smooth stair steps in game time. Stay above the floor even on a full-block rise.
		double now = player.tickCount + (double)partial;
		double dt = camera.isDetached() ? Double.NaN : now - lastFrame;
		lastFrame = camera.isDetached() ? Double.NaN : now;
		if (!(dt >= 0 && dt < 4) || Math.abs(from.y - glideY) > 1.5) glideY = from.y;
		else glideY = Mth.lerp(1 - Math.exp(-dt * .42), glideY, from.y);
		offset = Math.max(0, offset + weight * Math.clamp(from.y - glideY, -.48, .31));
		Vec3 to = from.add(0, -offset, 0);
		var hit = player.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
		if (hit.getType() == HitResult.Type.MISS) return to;
		return from.add(0, -Math.max(0, from.y - hit.getLocation().y - .16), 0);
	}

	public static float tear(LivingEntity entity, float partial) {
		if (!(entity instanceof Player player)) return -1;
		var path = Passage.of(player);
		if (path == null) return -1;
		float t = PassageMotion.gripAge(player, path, PassageMotion.renderAge(player, path, partial));
		return t < Passage.HANDS ? t : -1;
	}

	public static boolean steady() {
		var player = Minecraft.getInstance().player;
		var path = player == null ? null : Passage.of(player);
		if (path == null || !player.isAlive() || player.isSpectator()) return false;
		return switch (path.phase()) {
			case OPEN -> path.age(player) < Passage.RIP;
			case ENTER, EXIT -> true;
			case WALK, ARRIVE -> path.age(player) < Passage.EMERGE - 4;
		};
	}

	public static boolean hideHands() {
		var player = Minecraft.getInstance().player;
		if (player == null) return false;
		if (Shadow.active(player)) return true;
		var path = Passage.of(player);
		return path != null && (path.phase() != Passage.Phase.ARRIVE || path.age(player) < Passage.EMERGE - 1);
	}

	private static float crossing(float partial) {
		var player = Minecraft.getInstance().player;
		var path = player == null ? null : Passage.of(player);
		if (path == null) return 0;
		float t = path.age(player) + partial;
		return switch (path.phase()) {
			case ENTER, EXIT -> ease(Passage.CROSS-7, Passage.CROSS-1, path.step(t));
			case WALK, ARRIVE -> 1 - ease(4, 11, t);
			default -> 0;
		};
	}

	public static boolean cinematic(float partial) {
		var player = Minecraft.getInstance().player;
		if (player == null || !player.isAlive() || player.isSpectator()) return false;
		var path = Passage.of(player);
		if (path == null) return false;
		float t = path.age(player) + partial;
		return switch (path.phase()) {
			case OPEN -> t < Passage.HANDS;
			case ENTER, EXIT -> true;
			case WALK, ARRIVE -> t < Passage.EMERGE - 1;
		};
	}

	// Keep the lens continuous across vanilla's receiving screen. Its tick, timeout and
	// chunk-readiness checks still run, and long loads fall back to the normal status text.
	public static boolean loading(GuiGraphics gui) {
		var mc = Minecraft.getInstance();
		if (shader == null || crossingAt == 0 || Util.getMillis() - crossingAt > 3500 || mc.level == null) return false;
		gui.flush();
		apply(mc, 1);
		return true;
	}

	public static void draw(float partial) {
		var mc = Minecraft.getInstance();
		FoldScene.drawImpact(mc);
		if (mc.player == null || shader == null) return;
		float tunnel = crossing(partial);
		if (tunnel > 0) apply(mc, tunnel);
	}

	private static void apply(Minecraft mc, float tunnel) {
		float power = mc.options.screenEffectScale().get().floatValue();
		float time = Util.getMillis() % 1200000 / 1000f;
		shader.safeGetUniform("Phase").set(tunnel, time, power, 0f);
		RiftImpact.composite(mc, shader, .5f, .5f, false);
	}

	private static String number(double blocks) { return String.format(Locale.ROOT, "%.1f", blocks); }

	private static void hud(GuiGraphics gui) {
		var mc = Minecraft.getInstance();
		var player = mc.player;
		if (mc.options.hideGui || mc.screen != null || player == null || !player.isAlive()
				|| player.isSpectator() || player.isUsingItem() || RiteScene.lowerHands() || cinematic(0)) return;
		var path = Passage.of(player);
		Component label;
		int tint = 0xffbffbff;
		float fraction = -1;
		if (path != null) {
			if (path.phase() == Passage.Phase.WALK) {
				double left = Math.max(0, path.length() - path.progress(player.position()));
				label = Component.translatable(Spell.PASSAGE.key + ".walk", number(left), key());
				fraction = (float)Math.clamp(1 - left / path.length(), 0, 1);
			} else if (path.phase() == Passage.Phase.OPEN && path.age(player) >= Passage.RIP) {
				long remaining = Math.max(0, Passage.WINDOW - path.age(player));
				label = Component.translatable(Spell.PASSAGE.key + ".open", (remaining + 19)/20, key());
				fraction = (float)remaining / (Passage.WINDOW - Passage.RIP);
			} else return;
		} else if (Shadow.active(player)) {
			int left = Shadow.remaining(player);
			label = Component.translatable(Spell.SHADOW.key + ".active", number(left / 20.0));
			fraction = (float)left / Shadow.DURATION;
			tint = 0xffc9beff;
		} else {
			int slot = SelectSpell.heldSlot(player);
			if (slot < 0) return;
			var spell = Spell.current(player.getInventory().getItem(slot));
			if (!spell.movement()) return;
			if (spell == Spell.PASSAGE && preview != null) {
				double distance = player.position().subtract(preview).horizontalDistance();
				label = Component.translatable(spell.key + ".aim", key(), number(distance), number(distance / Passage.SCALE));
			} else {
				label = Component.translatable(spell.key + ".ready", key());
				if (spell == Spell.PASSAGE) tint = 0xffc1b8de;
				if (charging > 0) fraction = (float)charging / Shadow.HOLD;
			}
			if (Mana.current(player) < spell.cost) tint = 0xffff928c;
		}
		// Keep the line of travel clear, especially with a low first-person eye.
		if (Shadow.active(player) || path != null && path.phase() == Passage.Phase.WALK) {
			int x = 12, y = 40, width = mc.font.width(label);
			gui.drawString(mc.font, label, x, y, tint);
			gui.fill(x, y+11, x+width, y+12, 0x94090c20);
			gui.fill(x, y+11, x+Mth.floor(width*fraction), y+12, tint);
			return;
		}
		int half = Math.max(46, mc.font.width(label)/2 + 9);
		int x = gui.guiWidth()/2, y = gui.guiHeight()-79;
		gui.fill(x-half, y-4, x+half, y+13, 0xb4070d20);
		gui.fill(x-half, y, x-half+1, y+9, tint);
		gui.fill(x+half-1, y, x+half, y+9, tint);
		gui.drawCenteredString(mc.font, label, x, y, tint);
		if (fraction >= 0) {
			gui.fill(x-half+2, y+12, x+half-2, y+13, 0xff504c71);
			gui.fill(x-half+2, y+12, x-half+2+Mth.floor((2*half-4)*fraction), y+13, tint);
		}
	}
}
