package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;

import java.util.*;

// Capture a posed entity once, in world axes relative to its feet. Each new
// vertex on the plane interpolates the original UVs, preserving skins and armor.
final class SplitMesh implements MultiBufferSource {
	record V(Vec3 p, float u, float v, int color, int overlay, int light, Vec3 normal) {
		V toward(V b, double t) {
			return new V(p.lerp(b.p,t),u+(b.u-u)*(float)t,v+(b.v-v)*(float)t,color,overlay,light,normal);
		}
		void draw(VertexConsumer out, PoseStack.Pose pose) {
			out.addVertex(pose,(float)p.x,(float)p.y,(float)p.z).setColor(color).setUv(u,v)
					.setOverlay(overlay).setLight(light).setNormal(pose,(float)normal.x,(float)normal.y,(float)normal.z);
		}
	}

	static final class Half {
		final Map<RenderType,List<V>> surfaces = new LinkedHashMap<>();
		final List<Vec3> caps = new ArrayList<>();
		double low = Double.POSITIVE_INFINITY, high = Double.NEGATIVE_INFINITY;

		void face(RenderType type, List<V> polygon) {
			if (polygon.size()<3) return;
			var verts = surfaces.computeIfAbsent(type,key -> new ArrayList<>());
			for (V v : polygon) {
				low = Math.min(low,v.p.y);
				high = Math.max(high,v.p.y);
			}
			// Clipping a quad can give a triangle, quad or pentagon.
			if (polygon.size()==4) verts.addAll(polygon);
			else for (int i=2;i<polygon.size();i++) {
				verts.add(polygon.getFirst());
				verts.add(polygon.get(i-1));
				verts.add(polygon.get(i));
				verts.add(polygon.get(i));
			}
		}

		void draw(PoseStack.Pose pose, MultiBufferSource buffers, float t) {
			for (var layer : surfaces.entrySet()) {
				var out = buffers.getBuffer(layer.getKey());
				for (V v : layer.getValue()) v.draw(out,pose);
			}
			if (!caps.isEmpty()) {
				var out = buffers.getBuffer(RenderType.debugQuads());
				int color = t < 7 ? 0xffffeba0 : t < 12 ? 0xffff9229 : 0xff462330;
				for (Vec3 p : caps) out.addVertex(pose,(float)p.x,(float)p.y,(float)p.z).setColor(color);
			}
		}
	}

	final Half positive = new Half(), negative = new Half();
	private final Vec3 normal, tangent, across;
	private final double offset;
	private final Map<RenderType,Capture> layers = new LinkedHashMap<>();

	SplitMesh(Vec3 normal, Vec3 tangent, double height) {
		this.normal = normal;
		this.tangent = tangent;
		across = normal.cross(tangent);
		offset = normal.y*height*.5;
	}

	@Override public VertexConsumer getBuffer(RenderType type) {
		return layers.computeIfAbsent(type,key -> new Capture());
	}

	private static final class Capture implements VertexConsumer {
		final List<V> vertices = new ArrayList<>();
		Vec3 p, normal = new Vec3(0,1,0);
		int color = -1, overlay, light;
		float u,v;
		void flush() {
			if (p != null) vertices.add(new V(p,u,v,color,overlay,light,normal));
			p = null;
		}
		public VertexConsumer addVertex(float x,float y,float z) { flush(); p=new Vec3(x,y,z); return this; }
		public VertexConsumer setColor(int r,int g,int b,int a) { color=a<<24|r<<16|g<<8|b; return this; }
		public VertexConsumer setUv(float x,float y) { u=x;v=y;return this; }
		public VertexConsumer setUv1(int x,int y) { overlay=x|y<<16;return this; }
		public VertexConsumer setUv2(int x,int y) { light=x|y<<16;return this; }
		public VertexConsumer setNormal(float x,float y,float z) { normal=new Vec3(x,y,z);return this; }
	}

	boolean finish() {
		for (var entry : layers.entrySet()) {
			RenderType type = entry.getKey();
			if (type.format()!=DefaultVertexFormat.NEW_ENTITY || type.mode()!=VertexFormat.Mode.QUADS) continue;
			entry.getValue().flush();
			var vertices = entry.getValue().vertices;
			var seam = new ArrayList<Vec3>();
			for (int i=0;i+3<vertices.size();i+=4) {
				split(type,vertices.subList(i,i+4),seam);
				// Each vanilla ModelPart cube emits six consecutive faces.
				if (i%24==20) {
					cap(seam);
					seam.clear();
				}
			}
		}
		return !positive.surfaces.isEmpty() && !negative.surfaces.isEmpty();
	}

	private void split(RenderType type,List<V> quad,List<Vec3> seam) {
		var a = new ArrayList<V>(5);
		var b = new ArrayList<V>(5);
		V prev = quad.getLast();
		double d0 = normal.dot(prev.p)-offset;
		for (V vertex : quad) {
			double d = normal.dot(vertex.p)-offset;
			if ((d0<0) != (d<0)) {
				V cut = prev.toward(vertex,d0/(d0-d));
				a.add(cut);
				b.add(cut);
				if (seam.stream().noneMatch(p -> p.distanceToSqr(cut.p)<1e-9)) seam.add(cut.p);
			}
			(d<0 ? b : a).add(vertex);
			prev=vertex;
			d0=d;
		}
		positive.face(type,a);
		negative.face(type,b);
	}

	private void cap(List<Vec3> rim) {
		if (rim.size()<3 || rim.size()>6) return;
		Vec3 center = rim.stream().reduce(Vec3.ZERO,Vec3::add).scale(1.0/rim.size());
		rim.sort(Comparator.comparingDouble(p -> Math.atan2(p.subtract(center).dot(across),p.subtract(center).dot(tangent))));
		for (int i=2;i<rim.size();i++) {
			Vec3 a=rim.getFirst(), b=rim.get(i-1), c=rim.get(i);
			Collections.addAll(positive.caps,a,c,b,b);
			Collections.addAll(negative.caps,a,b,c,c);
		}
	}
}
