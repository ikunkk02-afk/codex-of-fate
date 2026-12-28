package shouyun.codex.of.fate.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import shouyun.codex.of.fate.EarthRift;
import shouyun.codex.of.fate.EarthRift.Point;
import shouyun.codex.of.fate.Spell;

public final class RiftGesture {
	private static final List<Point> path = new ArrayList<>();
	private static List<Point> echo = List.of();
	private static long released;
	private static final int THRESHOLD = 48;
	private static double distance;
	private static float tangent;

	public static boolean active() {
		var mc = Minecraft.getInstance();
		return mc.screen == null && mc.player != null && mc.player.isUsingItem()
				&& Spell.RIFT.selected(mc.player.getUseItem());
	}

	private static void reset() {
		path.clear();
		distance = 0;
	}

	// Coordinates are relative to the crosshair in half-screen heights. Keep a bounded
	// polyline, retaining the endpoints when a long, high polling rate stroke fills it.
	public static void move(double dx, double dy) {
		if (dx == 0 && dy == 0) return;
		var window = Minecraft.getInstance().getWindow();
		float half = Math.max(1,window.getScreenHeight()*.5f);
		float limit = Math.min(4,window.getScreenWidth()*.5f/half);
		if (path.isEmpty()) path.add(new Point(0,0));
		Point last = path.getLast();
		Point next = new Point(Math.clamp(last.x()+(float)dx/half,-limit,limit),
				Math.clamp(last.y()-(float)dy/half,-1f,1f));
		if (next.equals(last)) return;
		distance += last.distance(next)*half;
		if (path.size() == EarthRift.MAX_POINTS) {
			for (int i = path.size()-2; i > 0; i -= 2) path.remove(i);
		}
		path.add(next);
	}

	public static void release() {
		if (active() && distance >= THRESHOLD && path.size() > 1) {
			float fov = tangent > 0 ? tangent : (float)Math.tan(Math.toRadians(Minecraft.getInstance().options.fov().get()*.5));
			var swipe = new EarthRift.Swipe(List.copyOf(path), fov, RiftOptions.range());
			ClientPlayNetworking.send(swipe);
			echo = swipe.points();
			released = Minecraft.getInstance().level.getGameTime();
		}
		reset();
	}

	static void register() {
		WorldRenderEvents.LAST.register(ctx -> {
			if (active()) tangent = Math.clamp(1f/ctx.projectionMatrix().m11(),.05f,2f);
		});
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, world) -> {
			reset();
			echo = List.of();
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (!active()) reset();
			if (!echo.isEmpty() && (mc.level == null || mc.level.getGameTime()-released >= 3)) echo = List.of();
		});
		HudRenderCallback.EVENT.register((gui, timer) -> {
			var mc = Minecraft.getInstance();
			if (mc.options.hideGui || mc.screen != null || mc.level == null) return;
			boolean drawing = active();
			if (!drawing && echo.isEmpty()) return;
			float power = mc.options.screenEffectScale().get().floatValue();
			if (drawing) {
				var hint = Component.translatable("spell.codex-of-fate.rift.use");
				int y = gui.guiWidth() - mc.font.width(hint) < 360 ? 40 : 20;
				gui.drawCenteredString(mc.font, hint, gui.guiWidth()/2, y, 0xffffbf6a);
				if (path.size() > 1) RiftInk.draw(gui, path, distance >= THRESHOLD, power, 1);
			} else if (power > 0 && !mc.options.hideLightningFlash().get()) {
				// The impact starts no earlier than tick three. Keep that frame clean.
				float age = mc.level.getGameTime()-released+timer.getGameTimeDeltaPartialTick(false);
				float fade = 1-age/2.25f;
				if (fade > 0) RiftInk.draw(gui, echo, true, power, .55f*power*fade*fade);
			}
		});
	}
}
