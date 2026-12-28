package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.opengl.GL11;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.Meteor;
import shouyun.codex.of.fate.StarfallPath;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** The cloud aperture, ground shadow and wake use the same world-space trajectory as the solid mesh. */
final class MeteorSky {
	private static ShaderInstance storm, basalt, eruption, clouds, debris;
	private static TextureTarget depth, smoke, vault;
	private static DynamicTexture noise, foliage;
	private static Vec3 sampledCenter;
	private static final Vector3f[] CRUST = crust(36), SHARD = crust(12);

	static void register() {
		CoreShaderRegistrationCallback.EVENT.register(ctx -> {
			ctx.register(CodexOfFate.id("meteor_clouds"), DefaultVertexFormat.POSITION_TEX, s -> clouds = s);
			ctx.register(CodexOfFate.id("meteor_storm"), DefaultVertexFormat.POSITION_TEX, s -> storm = s);
			ctx.register(CodexOfFate.id("meteor_rock"), DefaultVertexFormat.POSITION_TEX, s -> basalt = s);
			ctx.register(CodexOfFate.id("meteor_plume"), DefaultVertexFormat.POSITION_TEX, s -> eruption = s);
			ctx.register(CodexOfFate.id("meteor_debris"), DefaultVertexFormat.POSITION_COLOR, s -> debris = s);
		});
	}

	static boolean ready() { return storm != null && clouds != null; }
	private static boolean volumetric() { return ready() && eruption != null; }

	static void release() {
		if (depth == null) return;
		depth.destroyBuffers();
		depth = null;
		if (noise != null) noise.close();
		if (foliage != null) foliage.close();
		if (smoke != null) smoke.destroyBuffers();
		if (vault != null) vault.destroyBuffers();
		noise = foliage = null;
		sampledCenter = null;
		smoke = vault = null;
		Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
	}

	// Snapshot only the exposed vegetation, once. R stores the root height relative
	// to the hit and G its flexible length. No chunk meshes or blocks are changed.
	private static void vegetation(WorldRenderContext ctx, Vec3 center) {
		if (center.equals(sampledCenter)) return;
		sampledCenter = center;
		if (foliage == null) foliage = new DynamicTexture(80, 80, false);
		var level = ctx.world();
		var pos = new BlockPos.MutableBlockPos();
		var origin = BlockPos.containing(center);
		for (int i=0; i<80; i++) for (int j=0; j<80; j++) {
			int x = origin.getX()+i-40, z = origin.getZ()+j-40;
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING,x,z);
			int span = 0;
			if (Math.abs(y-origin.getY()) < 56) {
				var plant = level.getBlockState(pos.set(x,y,z));
				if (plant.is(Blocks.SHORT_GRASS) || plant.is(Blocks.FERN) || plant.is(BlockTags.FLOWERS)) span=1;
				else if (plant.is(Blocks.TALL_GRASS) || plant.is(Blocks.LARGE_FERN)) span=2;
				else if (level.getBlockState(pos.set(x,y-1,z)).is(BlockTags.LEAVES)) {
					span=1;
					while (span<6 && level.getBlockState(pos.set(x,y-span-1,z)).is(BlockTags.LEAVES)) span++;
					y -= span;
				}
			}
			int data = span==0 ? 0 : 0xff000000 | span<<8 | (64+y-origin.getY());
			foliage.getPixels().setPixelRGBA(i,j,data);
		}
		foliage.upload();
	}

	// Two adjacent Z slices share a texel, so each trilinear noise sample
	// costs one bilinear lookup and a mix. Allocate before the impact frame.
	private static void prepare(int width, int height) {
		int w = Math.clamp(width / 2, 1, 960), h = Math.clamp(height / 2, 1, 540);
		if (smoke == null) {
			smoke = new TextureTarget(w, h, false, Minecraft.ON_OSX);
			vault = new TextureTarget(w, h, false, Minecraft.ON_OSX);
		} else if (smoke.width != w || smoke.height != h) {
			smoke.resize(w, h, Minecraft.ON_OSX);
			vault.resize(w, h, Minecraft.ON_OSX);
		} else return;
		smoke.setFilterMode(GL11.GL_LINEAR);
		vault.setFilterMode(GL11.GL_LINEAR);
		if (noise != null) return;
		noise = new DynamicTexture(256, 256, false);
		byte[] values = new byte[65536];
		new java.util.Random(18L).nextBytes(values);
		for (int y=0; y<256; y++) for (int x=0; x<256; x++) {
			int v = values[y*256+x]&255;
			int next = values[((y+17)&255)*256+((x+37)&255)]&255;
			noise.getPixels().setPixelRGBA(x, y, 0xff000000 | next<<8 | v);
		}
		noise.upload();
		noise.setFilter(true, false);
	}

	private static void fullscreen(ShaderInstance shader) {
		RenderSystem.setShader(() -> shader);
		var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
		quad.addVertex(-1,-1,0).setUv(0,0);
		quad.addVertex(1,-1,0).setUv(1,0);
		quad.addVertex(1,1,0).setUv(1,1);
		quad.addVertex(-1,1,0).setUv(0,1);
		BufferUploader.drawWithShader(quad.buildOrThrow());
	}

	// Keep all effects in a shared frame: negative Z points into the valley.
	// Subtract the origin in double precision before sending anything to GLSL.
	private static Vec3 local(MeteorEffects.Fall f, Vec3 position) {
		var d = position.subtract(f.target);
		return new Vec3(-f.forward.z*d.x + f.forward.x*d.z, d.y, -f.forward.x*d.x - f.forward.z*d.z);
	}

	private static Matrix4f projection(WorldRenderContext ctx, Vec3 forward) {
		float x = (float)forward.x, z = (float)forward.z;
		var axes = new Matrix4f().m00(-z).m02(x).m20(-x).m22(-z);
		return new Matrix4f(ctx.projectionMatrix()).mul(ctx.positionMatrix()).mul(axes);
	}

	private static Vec3 body(MeteorEffects.Fall f, int i, float t) {
		return local(f, StarfallPath.position(f.target, f.forward, f.sites, i, t));
	}

	private static void point(ShaderInstance shader, String name, Vec3 p) {
		shader.safeGetUniform(name).set((float)p.x,(float)p.y,(float)p.z);
	}

	private static void camera(ShaderInstance shader, Matrix4f inverse, Vec3 eye) {
		shader.safeGetUniform("Unproject").set(inverse);
		point(shader, "eye", eye);
	}

	// A column packs position + radius, or displacement over 0.48 s + seconds
	// to contact. Using two pairs of mat4s avoids per-body screen passes.
	private static void trajectories(MeteorEffects.Fall f, float t, boolean plumes) {
		var column = new Vector4f();
		var heads = new Matrix4f();
		var tails = new Matrix4f();
		for (int i=0; i<7; i++) {
			Vec3 h = body(f, i, t);
			Vec3 d = body(f, i, t-9.6f).subtract(h);
			heads.setColumn(i%4, column.set((float)h.x,(float)h.y,(float)h.z,StarfallPath.radius(i)));
			tails.setColumn(i%4, column.set((float)d.x,(float)d.y,(float)d.z,(StarfallPath.hit(i)-t)/20));
			if (i == 3 || i == 6) {
				String suffix = i==3 ? "A" : "B";
				storm.safeGetUniform("Heads"+suffix).set(heads);
				storm.safeGetUniform("Tails"+suffix).set(tails);
				if (plumes) {
					eruption.safeGetUniform("Heads"+suffix).set(heads);
					eruption.safeGetUniform("Tails"+suffix).set(tails);
				}
			}
		}
		storm.safeGetUniform("BirthA").set(StarfallPath.start(0)/20, StarfallPath.start(1)/20,
				StarfallPath.start(2)/20, StarfallPath.start(3)/20);
		// Seven start times leave one slot for the server's crater warning radius.
		storm.safeGetUniform("BirthB").set(StarfallPath.start(4)/20, StarfallPath.start(5)/20,
				StarfallPath.start(6)/20, (float)Meteor.RIM);
	}

	static void atmosphere(WorldRenderContext ctx, MeteorEffects.Fall f, float t, float motion) {
		if (!ready() || t < 12 || t >= Meteor.END) return;
		Vec3 eye = local(f, ctx.camera().getPosition());
		float visible = 1-ease(380, 500, (float)eye.length());
		if (visible == 0) return;
		var main = Minecraft.getInstance().getMainRenderTarget();
		if (depth == null) depth = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
		else if (depth.width != main.width || depth.height != main.height)
			depth.resize(main.width, main.height, Minecraft.ON_OSX);
		prepare(main.width, main.height);
		depth.copyDepthFrom(main);
		main.bindWrite(true);
		boolean wind = t >= 202 && t < 267;
		if (wind) vegetation(ctx, f.target);
		// Copy the opaque scene once. Its depth occludes the seal, tails and
		// individual smoke volumes; the main depth buffer stays intact.
		depth.bindRead();
		GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,0,0,main.width,main.height);
		depth.unbindRead();
		var transform = projection(ctx, f.forward);
		storm.safeGetUniform("Project").set(transform);
		transform.invert();
		camera(storm, transform, eye);
		camera(clouds, transform, eye);
		clouds.safeGetUniform("Moment").set(t/20, motion);
		int chunks = Minecraft.getInstance().options.getEffectiveRenderDistance();
		storm.safeGetUniform("ViewRadius").set(Math.max(88f, 16f*chunks-13));
		storm.safeGetUniform("Forward").set((float)f.forward.x,(float)f.forward.z);
		storm.safeGetUniform("Fall").set(t/20, motion, visible, f.guide != null ? 1f : 0f);
		boolean plumes = t >= StarfallPath.hit(1) && t < 340 && volumetric();
		trajectories(f, t, plumes);
		var previous = RenderSystem.getShader();
		int[] slots = new int[6];
		for (int i=0; i<slots.length; i++) slots[i] = RenderSystem.getShaderTexture(i);
		RenderSystem.depthMask(false);
		RenderSystem.disableDepthTest();
		RenderSystem.disableBlend();
		try {
			// March the cloud and ash volumes at half resolution, then apply
			// the thin gold lettering and compression fronts at native resolution.
			vault.bindWrite(true);
			RenderSystem.setShaderTexture(0, noise.getId());
			fullscreen(clouds);
			RenderSystem.setShaderTexture(0, depth.getDepthTextureId());
			RenderSystem.setShaderTexture(1, noise.getId());
			if (plumes) {
				camera(eruption, transform, eye);
				smoke.bindWrite(true);
				fullscreen(eruption);
			}
			main.bindWrite(true);
			RenderSystem.setShaderTexture(2, depth.getColorTextureId());
			RenderSystem.setShaderTexture(3, wind ? foliage.getId() : depth.getColorTextureId());
			RenderSystem.setShaderTexture(4, vault.getColorTextureId());
			RenderSystem.setShaderTexture(5, plumes ? smoke.getColorTextureId() : depth.getColorTextureId());
			fullscreen(storm);
		} finally {
			main.bindWrite(true);
			for (int i=0; i<slots.length; i++) RenderSystem.setShaderTexture(i, slots[i]);
			RenderSystem.setShader(() -> previous);
			RenderSystem.depthMask(true);
			RenderSystem.enableDepthTest();
		}
	}

	// Composite translucent fragments over the finished sky. Drawing into the scene
	// depth first would cut holes in smoke and leave vanilla sky inside every trail.
	static void fragments(WorldRenderContext ctx, MeteorEffects.Fall f, float partial, float motion, boolean primary) {
		Vec3 d = f.target.subtract(ctx.camera().getPosition());
		float t = f.time(partial);
		if (debris == null || d.lengthSqr() >= 500*500 || t >= Meteor.IMPACT+220) return;
		boolean volume = primary && volumetric();
		var batch = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
		if (t < Meteor.IMPACT) MeteorDraw.summon(ctx, batch, f, t, partial);
		else MeteorImpact.render(batch, t-Meteor.IMPACT, f.start, motion, f.target, !volume);
		var mesh = batch.build();
		if (mesh == null) return;
		var transform = new Matrix4f(ctx.projectionMatrix()).mul(ctx.positionMatrix())
				.translate((float)d.x,(float)d.y,(float)d.z);
		debris.safeGetUniform("Transform").set(transform);
		boolean smokeMask = volume && smoke != null && t >= Meteor.IMPACT && t < 340;
		debris.safeGetUniform("Front").set((float)-d.x,(float)-d.y,(float)-d.z,smokeMask ? 1f : 0f);
		var previous = RenderSystem.getShader();
		int texture = RenderSystem.getShaderTexture(0);
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableCull();
		try {
			RenderSystem.setShader(() -> debris);
			RenderSystem.setShaderTexture(0, smokeMask ? smoke.getColorTextureId() : texture);
			BufferUploader.drawWithShader(mesh);
		} finally {
			RenderSystem.setShaderTexture(0,texture);
			RenderSystem.setShader(() -> previous);
			RenderSystem.enableCull();
			RenderSystem.disableBlend();
			RenderSystem.depthMask(true);
		}
	}

	// A cube sphere shares positions along all twelve seams, with no UV poles.
	private static Vector3f[] crust(int n) {
		var mesh = new Vector3f[24*n*n];
		int i = 0;
		for (int face=0; face<6; face++) {
			for (int y=0; y<n; y++) for (int x=0; x<n; x++) for (int corner=0; corner<4; corner++) {
				float u = 2f*(x+(corner==1 || corner==2 ? 1 : 0))/n-1;
				float v = 2f*(y+(corner>=2 ? 1 : 0))/n-1;
				float s = face%2 == 0 ? 1 : -1;
				Vector3f p = switch (face/2) {
					case 0 -> new Vector3f(s, u*s, v);
					case 1 -> new Vector3f(v, s, u*s);
					default -> new Vector3f(u*s, v, s);
				};
				mesh[i++] = p.normalize();
			}
		}
		return mesh;
	}

	static void rock(WorldRenderContext ctx, MeteorEffects.Fall f, float t) {
		if (basalt == null || t < StarfallPath.start(0) || t >= StarfallPath.hit(6)) return;
		Vec3 eye = local(f, ctx.camera().getPosition());
		float visible = 1-ease(380, 500, (float)eye.length());
		if (visible == 0) return;
		basalt.safeGetUniform("Transform").set(projection(ctx, f.forward));
		// The last two companions plunge into opaque fire and dust behind the front.
		basalt.safeGetUniform("Fall").set(t, 0f, ease(154, 238, t), visible*(1-ease(239,241,t)));
		var previous = RenderSystem.getShader();
		RenderSystem.enableDepthTest();
		RenderSystem.enableCull();
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		try {
			RenderSystem.setShader(() -> basalt);
			for (int i=0; i<7; i++) {
				if (t < StarfallPath.start(i) || t >= StarfallPath.hit(i)) continue;
				float age = (t-StarfallPath.start(i))/20;
				var spin = new Matrix4f().rotateY(.22f*age+i).rotateX(.16f*age).rotateZ(-.29f*age);
				basalt.safeGetUniform("Spin").set(spin);
				basalt.safeGetUniform("Scale").set(StarfallPath.radius(i)/19.2f);
				point(basalt, "Center", body(f,i,t).subtract(eye));
				point(basalt, "Gate", local(f,StarfallPath.breach(f.target,f.forward,i)).subtract(eye));
				var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
				for (var v : i==0 ? CRUST : SHARD) b.addVertex(v.x,v.y,v.z).setUv(0,0);
				BufferUploader.drawWithShader(b.buildOrThrow());
			}
		} finally {
			RenderSystem.setShader(() -> previous);
			RenderSystem.disableBlend();
		}
	}
}
