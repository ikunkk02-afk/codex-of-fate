package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.Judgment;

import java.util.List;

final class JudgmentSeals {
	private static ShaderInstance shader;

	// Fix the plane once so the blade stays planted when the viewer strafes.
	record Strike(Judgment.Impact hit, float bearing) {
		Strike(Judgment.Impact hit, Vec3 view) {
			this(hit, (float)Math.atan2(view.x-hit.feet().x, hit.feet().z-view.z));
		}
	}

	static void register() {
		CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(CodexOfFate.id("judgment_seal"),
				DefaultVertexFormat.POSITION_TEX, loaded -> shader = loaded));
	}

	// All targets share one translucent pass and a depth-writing pass for solid blades.
	static void draw(WorldRenderContext ctx, int[] marks, List<Strike> impacts, float time,
			float opacity, float age, float partial) {
		if (shader == null || opacity <= 0 || time <= 0 || age >= 24) return;
		boolean hit = age >= 0;
		if (hit ? impacts.isEmpty() : marks.length == 0) return;

		shader.safeGetUniform("Transform").set(new Matrix4f(ctx.projectionMatrix()).mul(ctx.positionMatrix()));
		shader.safeGetUniform("Phase").set(time, JudgmentEffects.focus(time), age, opacity);
		var previous = RenderSystem.getShader();
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		try {
			RenderSystem.setShader(() -> shader);
			if (hit && age < JudgmentBlade.END) {
				RenderSystem.depthMask(true);
				batch(ctx, marks, impacts, time, age, partial, true);
				RenderSystem.depthMask(false);
			}
			batch(ctx, marks, impacts, time, age, partial, false);
		} finally {
			RenderSystem.setShader(() -> previous);
			RenderSystem.defaultBlendFunc();
			RenderSystem.disableBlend();
			RenderSystem.enableCull();
			RenderSystem.depthMask(true);
		}
	}

	private static void batch(WorldRenderContext ctx, int[] marks, List<Strike> impacts,
			float time, float age, float partial, boolean solid) {
		boolean hit = age >= 0;
		var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
		if (hit) {
			for (var strike : impacts) {
				var impact = strike.hit();
				emit(ctx, buffer, impact.feet(), impact.width(), impact.height(), time, age, solid, strike.bearing());
			}
		} else {
			for (int id : marks) {
				if (ctx.world().getEntity(id) instanceof Mob mob && mob.isAlive()) {
					emit(ctx, buffer, mob.getPosition(partial), mob.getBbWidth(), mob.getBbHeight(), time, age, solid, 0);
				}
			}
		}
		var mesh = buffer.build();
		if (mesh != null) BufferUploader.drawWithShader(mesh);
	}

	private static void emit(WorldRenderContext ctx, BufferBuilder b, Vec3 feet, float width, float height,
			float time, float age, boolean solid, float bearing) {
		float radius = Math.clamp(.74f + width * .59f, .92f, 3.6f);
		float top = Math.clamp(height * 1.6f + 2.2f, 4, 10);
		boolean crowned = time >= 70 && age < 3;
		float size = radius * (age < 0 ? 1.22f : 2.15f);
		float reach = age < 0 ? .86f : top*1.85f;
		if (crowned) reach = Math.max(reach, height + 2.4f*radius);
		float extent = age < 0 ? size : radius*2.85f;
		var bounds = new AABB(feet.x - extent, feet.y, feet.z - extent,
				feet.x + extent, feet.y + reach, feet.z + extent);
		if (ctx.frustum() != null && !ctx.frustum().isVisible(bounds)) return;

		Vec3 offset = feet.subtract(ctx.camera().getPosition());
		float x = (float) offset.x, y = (float) offset.y + .035f, z = (float) offset.z;
		if (age >= 0 && age < JudgmentBlade.END) {
			new JudgmentBlade(b, x, y, z, radius, top, bearing, age).draw(solid);
		}
		// The floor and sparks are drawn after the opaque sword facets.
		if (!solid) {
			float uv = size / radius;
			b.addVertex(x-size, y, z-size).setUv(-uv, -uv);
			b.addVertex(x-size, y, z+size).setUv(-uv, uv);
			b.addVertex(x+size, y, z+size).setUv(uv, uv);
			b.addVertex(x+size, y, z-size).setUv(uv, -uv);
			if (crowned) crown(ctx, b, x, y, z, height, radius, time, age);
		}
		if (solid || offset.lengthSqr() >= 40 * 40) return;
		var field = new Field(b, x, y, z, radius, top);
		if (age < 0) field.gather(time);
		else if (age > 2) field.scatter(age, (float) ((feet.x * 1.73 + feet.z * .79) % 6.283185));
	}

	// The eye follows the mob's head until the strike. The lance then stays at the
	// recorded point of impact even if the dying mob is thrown sideways.
	private static void crown(WorldRenderContext ctx, BufferBuilder b, float x, float y, float z,
			float height, float radius, float time, float age) {
		float focus = JudgmentEffects.focus(time);
		float rise = JudgmentEffects.ease(70, 84, time);
		float scale = Math.clamp(radius*.53f, .53f, 1.2f);
		float above = height + scale*(.74f + .68f*rise + .08f*(float)Math.sin(time*.23f) - .22f*focus);
		if (age < 0) {
			Vector3f left = ctx.camera().getLeftVector();
			Vector3f up = ctx.camera().getUpVector();
			for (int i = 0; i < 4; i++) {
				float u = i < 2 ? -1.3f : 1.3f, v = i == 0 || i == 3 ? -1f : 1f;
				float w = u*scale*(.54f+.46f*rise)*(1-.74f*focus);
				float h = v*scale*(1-.65f*focus);
				b.addVertex(x+w*left.x+h*up.x, y+above+w*left.y+h*up.y, z+w*left.z+h*up.z)
						.setUv(12+u, v);
			}
		}
		if (time <= 110) return;
		// A vertical axis keeps the tip pinned to the feet, even when looking down.
		float length = Math.max(.001f, (float)Math.sqrt(x*x+z*z));
		float dx = z/length*scale*.52f, dz = -x/length*scale*.52f;
		float apex = above + scale*1.6f;
		b.addVertex(x-dx, y, z-dz).setUv(15, 0);
		b.addVertex(x-dx, y+apex, z-dz).setUv(15, 1);
		b.addVertex(x+dx, y+apex, z+dz).setUv(17, 1);
		b.addVertex(x+dx, y, z+dz).setUv(17, 0);
	}

	// Sparks and ribbons use UV to carry heat and opacity.
	private record Field(BufferBuilder b, float x, float y, float z, float r, float height) {
		private static final float TAU = (float) (2 * Math.PI);
		private static float sin(float a) { return (float) Math.sin(a); }
		private static float cos(float a) { return (float) Math.cos(a); }

		private void point(float dx, float dy, float dz, float heat, float alpha) {
			b.addVertex(x+dx, y+dy, z+dz).setUv(7+heat, alpha);
		}

		// A double pyramid with a leaning axis and individually lit faces.
		private void shard(float bx, float by, float bz, float dx, float dy, float dz,
				float width, float angle, float heat, float alpha) {
			float cx = bx + .29f*dx, cy = by + .29f*dy, cz = bz + .29f*dz;
			float ux = cos(angle)*width, uz = sin(angle)*width;
			for (int i = 0; i < 4; i++) {
				float k = (i % 2 == 0 ? .58f : 1.72f);
				float vx = -uz*k, vz = ux*k;
				float light = heat * (.64f + .31f*cos(angle + i*TAU/4));
				point(cx+ux, cy, cz+uz, light, alpha);
				point(bx, by, bz, light*.65f, alpha);
				point(cx+vx, cy, cz+vz, light+.19f, alpha);
				point(bx+dx, by+dy, bz+dz, heat, alpha);
				ux = vx;
				uz = vz;
			}
		}

		private void gather(float time) {
			if (time <= 8) return;
			float focus = JudgmentEffects.focus(time);
			float fade = Math.clamp((time-8)/12, 0f, 1f);
			for (int i = 0; i < 18; i++) {
				float u = ((time + i*11) % 27)/27;
				float a = i*2.39996f + time*.031f;
				float distance = r*(.95f-.24f*u-.21f*focus);
				float length = .135f*sin((float) Math.PI*u)*fade;
				shard(distance*cos(a), .64f*u, distance*sin(a), 0, length, 0,
						.22f*length, a+time*.14f, 1, .88f);
			}
			// Segments lift off the outside of the circle, leaving gaps between them.
			for (int i = 0; i < 3; i++) {
				float a = i*TAU/3 - time*.026f;
				ribbon(a, 1.54f, r*(.98f-.19f*focus), .05f, .14f+.22f*focus, .033f, fade);
			}
		}

		private void scatter(float age, float seed) {
			if (age > 5) embers(age, seed);
			if (age > 9) flakes(age, seed);
			// Ballistic splinters trail along their velocity, then fall back to the floor.
			for (int i = 0; i < 56; i++) {
				float u = (age-2)/(11+i*7%11);
				if (u >= 1) continue;
				float a = seed+i*2.39996f;
				float speed = r*(.62f+i%9*.24f);
				float distance = .27f*r + speed*u;
				float h = height*(.37f+i%11*.23f);
				float length = (.024f+.013f*(i%4))*(1-u);
				shard(distance*cos(a), u*(1-u)*h, distance*sin(a),
						speed*cos(a)*length, (1-2*u)*h*length, speed*sin(a)*length,
						length*.69f, a+age*.37f, i%3 == 0 ? .58f : 1.13f, 1-u*u);
			}
		}

		// Tiny chips detach along the same rising burn front as the metal shader.
		private void flakes(float age, float seed) {
			for (int i = 0; i < 22; i++) {
				float born = 9.8f+i*.25f;
				float t = (age-born)/(5+i%4);
				if (t <= 0 || t >= 1) continue;
				float a = seed+i*2.39996f;
				float d = r*(.04f+.64f*t);
				float cut = 1.24f*JudgmentEffects.ease(8,JudgmentBlade.END,born)-.12f;
				float h = height*(.89f*cut+.29f*t-.22f*t*t);
				float scale = 1-t;
				shard(d*cos(a),h,d*sin(a),.075f*scale*cos(a),.16f*scale,.075f*scale*sin(a),
						.047f*scale,a+age*.3f,.4f+.73f*scale,scale);
			}
		}

		// As the blade burns away, the last sparks peel away from the floor
		// along rising helices. Each tail follows its own point back in time.
		private void embers(float age, float seed) {
			for (int i = 0; i < 12; i++) {
				float t = (age-5-i%4)/(13+i%3);
				if (t <= 0 || t >= 1) continue;
				float glow = sin(t*TAU*.5f);
				float orbit = r*(.46f+.13f*(i%5));
				float a = seed+i*2.39996f+t*2.8f;
				float h = height*(.50f+.13f*(i%4));
				float rise = h*t;
				float tail = Math.min(t, .21f*glow);
				ribbon(a-2.8f*tail, 2.8f*tail, orbit, rise-h*tail,
						h*tail, .032f*glow, .74f*glow);
				shard(orbit*cos(a), rise, orbit*sin(a), 0, .21f*glow, 0,
						.042f*glow, a, i%3 == 0 ? 1.24f : .84f, glow);
			}
		}

		private void ribbon(float angle, float sweep, float radius, float base, float rise, float width, float alpha) {
			float px = 0, py = 0, pz = 0, pw = 0;
			for (int i = 0; i <= 24; i++) {
				float t = i/24f, a = angle+sweep*t;
				float dx = radius*cos(a), dz = radius*sin(a), dy = base+rise*t;
				float w = width*sin(t*TAU*.5f);
				if (i > 0) {
					point(px, py, pz, .34f, alpha*.17f);
					point(dx, dy, dz, .34f, alpha*.17f);
					point(dx, dy+w, dz, 1.05f, alpha);
					point(px, py+pw, pz, 1.05f, alpha);
				}
				px = dx;
				py = dy;
				pz = dz;
				pw = w;
			}
		}
	}
}
