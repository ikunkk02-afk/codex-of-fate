package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import shouyun.codex.of.fate.Spell;

/** The wedges, tick marks, highlights and pointer share a single translucent GUI batch. */
final class WheelDial {
	private static final Spell[] ORDER = Spell.WHEEL.toArray(Spell[]::new);
	// Preserve the original five gestures, with travel at upper left and lower right.
	private static final int[] EDGES = {-113, -67, -23, 23, 67, 120, 202, 247};

	private static int middle(int index) {
		return (EDGES[index] + EDGES[index+1]) / 2;
	}
	private static final int GOLD = 0xffffd486, ICE = 0xffb9f8ff;
	private static final float BASE = -16, REST = -4;
	private final WheelView view;
	private final Vector3f projected = new Vector3f();
	private final Matrix4f sprite = new Matrix4f();
	private final Matrix4f pose;
	private final VertexConsumer out;
	private double z;

	private WheelDial(GuiGraphics gui, WheelView view) {
		this.view = view;
		pose = gui.pose().last().pose();
		out = gui.bufferSource().getBuffer(RenderType.gui());
	}

	static Spell at(double degrees) {
		if (!Double.isFinite(degrees)) return null;
		if (degrees < EDGES[0]) degrees += 360;
		for (int i = 0; i < ORDER.length; i++) if (degrees < EDGES[i+1]) return ORDER[i];
		return null;
	}

	static void draw(GuiGraphics gui, Font font, WheelView view, Spell equipped, Spell hovered, int mana,
			double pointer, float hover, Component hint) {
		var dial = new WheelDial(gui, view);
		dial.face(equipped, hovered, pointer, hover);
		gui.flush();
		for (int i = 0; i < ORDER.length; i++) {
			Spell spell = ORDER[i];
			double angle = Math.toRadians(middle(i));
			double x = 77 * Math.cos(angle), y = 77 * Math.sin(angle);
			boolean active = hovered == spell;
			float raised = view.lift(spell);
			dial.icon(gui, spell, x, y - 6, raised);
			// The anchors follow the surface, but the text stays facing the player.
			view.project(x, y + (i == 0 ? 17 : 18), top(raised), dial.projected);
			int color = active ? 0xffffffff : equipped == spell ? GOLD : 0xffdeedf4;
			label(gui, font, Component.translatable(spell.key + ".name"), dial.projected.x, dial.projected.y,
					color, 1, spell == Spell.JUDGMENT || spell == Spell.METEOR ? 70 : 48);
		}
		Spell focus = hovered == null ? equipped : hovered;
		boolean low = mana < focus.cost;
		var status = Component.translatable(focus == equipped ? "wheel.codex-of-fate.current" : "wheel.codex-of-fate.select");
		label(gui, font, status, 0, -21, focus == equipped ? GOLD : ICE, 1, 62);
		label(gui, font, Component.translatable(focus.key + ".name"), 0, -5, 0xfffbfeff, 1.6f, 66);
		label(gui, font, focus.costText(),
				0, 12, low ? 0xffff968a : ICE, 1, 66);
		Component cooldown = ManaHud.cooldown(focus);
		if (cooldown != null) label(gui, font, cooldown, 0, 25, GOLD, .85f, 55);
		else if (low) label(gui, font, Component.translatable("mana.codex-of-fate.low"), 0, 25, 0xffff968a, .85f, 50);
		int half = Math.min(135, font.width(hint)/2 + 10);
		gui.fill(-half, 131, half, 148, 0xd4081627);
		gui.fill(-half, 135, -half+1, 144, ICE);
		gui.fill(half-1, 135, half, 144, ICE);
		label(gui, font, hint, 0, 139, 0xffe0f4fc, 1, 2 * half - 16);
	}

	private static float top(float lift) {
		return REST + 15 * lift;
	}

	private void icon(GuiGraphics gui, Spell spell, double x, double y, float lift) {
		float size = y < 0 ? 28 + 4 * lift : 30 + 6 * lift;
		float surface = top(lift);
		float front = surface + 6 + 4 * lift;
		// Project the shadow onto the plate, then build up the dark edge of the floating glyph.
		gui.setColor(.04f, .1f, .17f, .62f);
		sprite(gui, spell, x, y + 1, surface, size);
		for (int depth = 4; depth > 0; depth--) {
			float light = .68f - .1f * depth;
			gui.setColor(light, light, light, 1);
			sprite(gui, spell, x, y, front - depth, size);
		}
		gui.setColor(1, 1, 1, 1);
		sprite(gui, spell, x, y, front, size);
	}

	private void sprite(GuiGraphics gui, Spell spell, double x, double y, float height, float size) {
		view.project(x, y, height, projected);
		view.sprite(projected, size, sprite);
		gui.pose().pushPose();
		gui.pose().last().pose().mul(sprite);
		ManaHud.icon(gui, spell, 0, 0, 16);
		gui.pose().popPose();
	}

	private static void label(GuiGraphics gui, Font font, Component text, float x, float y, int color,
			float size, int maxWidth) {
		// Snap the bitmap font to whole screen pixels where the label has room.
		float pixels = (float)Minecraft.getInstance().getWindow().getGuiScale() * gui.pose().last().pose().m00();
		float scale = Math.min(Math.max(1, Math.round(size * pixels)) / pixels,
				(float)maxWidth / Math.max(1, font.width(text)));
		gui.pose().pushPose();
		gui.pose().translate(x, y, 0);
		gui.pose().scale(scale, scale, 1);
		gui.drawCenteredString(font, text, 0, -4, color);
		gui.pose().popPose();
	}

	private void face(Spell equipped, Spell hovered, double pointer, float hover) {
		z = BASE;
		band(0, 360, 0, 126, 0xc2041423, 0x06041423);
		band(0, 360, 44, 114, 0xad041423, 0x50041423);
		// Draw the raised plate last so its edges can overlap its neighbours.
		int active = -1;
		for (int i = 0; i < ORDER.length; i++) {
			if (ORDER[i] == hovered) active = i;
			else plate(i, ORDER[i] == equipped ? GOLD : 0xb275a4b5, false, 0);
		}
		if (active >= 0) plate(active, ICE, true, hover);

		// Keep the graduations and equipped marker clear of the raised rim.
		for (int i = 0; i < ORDER.length; i++) {
			z = top(view.lift(ORDER[i]));
			double mid = middle(i);
			double a = EDGES[i]+1, b = EDGES[i+1]-1;
			boolean current = ORDER[i] == equipped;
			int line = current ? GOLD : ORDER[i] == hovered ? ICE : 0xbc91b7c6;
			band(a, b, 114, 114.7, line, line);
			int ticks = (int)((mid-a) / 3);
			for (int j = -ticks; j <= ticks; j++) {
				if (current && Math.abs(j) <= 1) continue;
				double angle = mid + j*3;
				int tint = j % 5 == 0 ? line : 0x908bbacb;
				band(angle-.22, angle+.22, 117, j%5 == 0 ? 122 : 119, tint, tint);
			}
			if (current) {
				band(mid-8, mid+8, 113, 115, GOLD, GOLD);
				diamond(mid, 120, 5, GOLD);
				diamond(mid, 120, 2.4, 0xff613c2c);
			}
			diamond(a-1, 114, 2.3, 0xffbad7db);
		}
		z = 0;
		strip(0, 360, 44, z, 44, BASE, 0xff486778, 0xff040d1a);
		band(0, 360, 0, 44, 0xff081423, 0xfc0c2030);
		band(0, 360, 43, 44, 0xff577482, 0xffb2d8e6);
		for (int i = 0; i < ORDER.length; i++) diamond(EDGES[i], 46, 2.3, GOLD);
		if (hovered != null) {
			band(pointer-8, pointer+8, 41, 43, 0xff45dfff, ICE);
			diamond(pointer, 46, 5, 0xff1cc8ff);
			diamond(pointer, 46, 3, 0xffffffff);
		}
	}

	private void plate(int index, int line, boolean selected, float hover) {
		double a = EDGES[index]+1, b = EDGES[index+1]-1;
		z = top(view.lift(ORDER[index]));
		int lip = selected ? 0xff319aba : 0xff2e5368;
		int shade = selected ? 0xff06233a : 0xff040c17;
		strip(a, b, 111, z, 111, BASE, lip, shade);
		strip(a, b, 48, BASE, 48, z, shade, lip);
		cut(a, 48, 111, lip, shade);
		cut(b, 111, 48, lip, shade);
		band(a, b, 48, 111, selected ? 0xf0133f57 : 0xdc091929, selected ? 0xe5146888 : 0xb4081f32);
		band(a, b, 48, 49, line, line);
		band(a, b, 110, 111, line, line);
		if (!selected) return;
		if (hover < 1) {
			double radius = 50 + 60 * hover;
			int glow = (int)(110 * (1 - hover)) << 24 | 0x8deeff;
			band(a, b, Math.max(49, radius-17), radius, 0x008deeff, glow);
		}
		band(a, b, 94, 110, 0x003cdfff, 0x703cdfff);
		band(a, b, 111, 120, 0x903cdfff, 0x003cdfff);
		band(a, a+.8, 49, 110, 0x785eeeff, ICE);
		band(b-.8, b, 49, 110, 0x785eeeff, ICE);
	}

	private void cut(double angle, double r1, double r2, int lip, int shade) {
		double x = Math.cos(Math.toRadians(angle)), y = Math.sin(Math.toRadians(angle));
		point(x*r1, y*r1, z, lip);
		point(x*r2, y*r2, z, lip);
		point(x*r2, y*r2, BASE, shade);
		point(x*r1, y*r1, BASE, shade);
	}

	private void diamond(double angle, double radius, double size, int color) {
		double x = radius * Math.cos(Math.toRadians(angle)), y = radius * Math.sin(Math.toRadians(angle));
		point(x-size, y, z, color);
		point(x, y+size, z, color);
		point(x+size, y, z, color);
		point(x, y-size, z, color);
	}

	private void band(double start, double end, double inner, double outer, int inColor, int outColor) {
		strip(start, end, inner, z, outer, z, inColor, outColor);
	}

	private void strip(double start, double end, double inner, double z1, double outer, double z2,
			int inColor, int outColor) {
		int steps = (int)Math.ceil((end-start) / 2);
		double x = Math.cos(Math.toRadians(start)), y = Math.sin(Math.toRadians(start));
		for (int i = 1; i <= steps; i++) {
			double a = Math.toRadians(start + (end-start) * i/steps);
			double u = Math.cos(a), v = Math.sin(a);
			point(x*inner, y*inner, z1, inColor);
			point(u*inner, v*inner, z1, inColor);
			point(u*outer, v*outer, z2, outColor);
			point(x*outer, y*outer, z2, outColor);
			x = u;
			y = v;
		}
	}

	private void point(double x, double y, double height, int color) {
		view.project(x, y, height, projected);
		out.addVertex(pose, projected.x, projected.y, 0).setColor(color);
	}
}
