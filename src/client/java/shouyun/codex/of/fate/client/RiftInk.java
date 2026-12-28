package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import shouyun.codex.of.fate.EarthRift;
import shouyun.codex.of.fate.EarthRift.Point;

/** A single GUI batch. Only the display copy receives tapered ends and joined edges. */
final class RiftInk {
	private static final int CAPACITY = EarthRift.MAX_POINTS + 2;
	private static final float[] x = new float[CAPACITY], y = new float[CAPACITY], arc = new float[CAPACITY];
	private static final float[] nx = new float[CAPACITY], ny = new float[CAPACITY];

	static void draw(GuiGraphics gui, List<Point> points, boolean ready, float power, float alpha) {
		float unit = Math.clamp(gui.guiHeight()/300f, .72f, 1.5f);
		int last = trace(points, gui.guiWidth()/2, gui.guiHeight()/2, unit*(.6f+.4f*alpha));
		var m = gui.pose().last().pose();
		var b = gui.bufferSource().getBuffer(RenderType.gui());
		int core = tint(ready ? 0xfffff9d3 : 0xffddd7cb, alpha);
		int gold = tint(ready ? 0xffffb334 : 0xff968981, alpha);
		int edge = tint(ready ? 0xceca2609 : 0xb83c2422, alpha);
		if (ready && power > 0) {
			int red = tint(0x8a93051d, alpha*power);
			band(b, m, last, 5.2f, 2.25f, 0x00680017, red);
			band(b, m, last, 2.25f, 1.38f, red, tint(0xceff4309, alpha*power));
		}
		// Keep the aim guide readable even with screen effects disabled.
		band(b, m, last, 1.38f, .7f, edge, gold);
		band(b, m, last, .7f, .32f, gold, core);
		strip(b, m, last, .32f, -.32f, core, core);
		if (alpha == 1) {
			float size = unit*(ready ? 1+power : .8f);
			glint(b, m, x[last], y[last], size, gold);
			glint(b, m, x[last], y[last], size*.58f, core);
		}
		gui.flush();
	}

	private static int tint(int color, float alpha) {
		return (int)((color >>> 24)*alpha) << 24 | (color & 0xffffff);
	}

	private static int trace(List<Point> points, int cx, int cy, float unit) {
		int last = 0;
		x[0] = cx;
		y[0] = cy;
		for (int i = 1; i < points.size(); i++) {
			Point p = points.get(i);
			float px = cx+p.x()*cy, py = cy-p.y()*cy;
			float dx = px-x[last], dy = py-y[last];
			float len = (float)Math.sqrt(dx*dx+dy*dy);
			// A very fast swipe may have only two samples. Give each end a shoulder.
			if (len > 8*unit && (i == 1 || i == points.size()-1)) {
				float f = Math.min(.33f, 10*unit/len);
				if (i == 1) {
					x[last+1] = x[last]+dx*f;
					y[last+1] = y[last]+dy*f;
					last++;
				}
				if (i == points.size()-1) {
					x[++last] = px-dx*f;
					y[last] = py-dy*f;
				}
			}
			x[++last] = px;
			y[last] = py;
		}
		for (int i = 1; i <= last; i++) {
			float dx = x[i]-x[i-1], dy = y[i]-y[i-1];
			float len = Math.max(.0001f, (float)Math.sqrt(dx*dx+dy*dy));
			arc[i] = arc[i-1]+len;
			nx[i] = -dy/len;
			ny[i] = dx/len;
		}
		nx[0] = nx[1];
		ny[0] = ny[1];
		for (int i = 0; i <= last; i++) {
			int j = Math.min(i+1, last);
			// Limit the miter at sharp bends and narrow to a cusp on reversals.
			float join = Math.max(.7f, 1+nx[i]*nx[j]+ny[i]*ny[j]);
			float taper = Math.min(arc[i], arc[last]-arc[i])/Math.min(10*unit, arc[last]*.3f);
			float width = unit*(.12f+.88f*Math.min(1, taper))/join;
			nx[i] = (nx[i]+nx[j])*width;
			ny[i] = (ny[i]+ny[j])*width;
		}
		return last;
	}

	private static void band(VertexConsumer b, Matrix4f m, int last, float out, float in, int outer, int inner) {
		strip(b, m, last, out, in, outer, inner);
		strip(b, m, last, -in, -out, inner, outer);
	}

	private static void strip(VertexConsumer b, Matrix4f m, int last, float a, float c, int ca, int cc) {
		for (int i = 0; i < last; i++) {
			int j = i+1;
			b.addVertex(m, x[i]+nx[i]*a, y[i]+ny[i]*a, 0).setColor(ca);
			b.addVertex(m, x[j]+nx[j]*a, y[j]+ny[j]*a, 0).setColor(ca);
			b.addVertex(m, x[j]+nx[j]*c, y[j]+ny[j]*c, 0).setColor(cc);
			b.addVertex(m, x[i]+nx[i]*c, y[i]+ny[i]*c, 0).setColor(cc);
		}
	}

	private static void glint(VertexConsumer b, Matrix4f m, float x, float y, float r, int color) {
		int clear = color & 0xffffff;
		b.addVertex(m, x-r, y, 0).setColor(color);
		b.addVertex(m, x, y+3*r, 0).setColor(clear);
		b.addVertex(m, x+r, y, 0).setColor(color);
		b.addVertex(m, x, y-3*r, 0).setColor(clear);
		b.addVertex(m, x, y-r, 0).setColor(color);
		b.addVertex(m, x-2.25f*r, y, 0).setColor(clear);
		b.addVertex(m, x, y+r, 0).setColor(color);
		b.addVertex(m, x+2.25f*r, y, 0).setColor(clear);
	}
}
