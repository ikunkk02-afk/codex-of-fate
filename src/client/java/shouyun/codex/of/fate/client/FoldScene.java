package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.Passage;
import shouyun.codex.of.fate.TearTimeline;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** All geometry is in blocks relative to the entrance. The world depth buffer occludes the gate. */
final class FoldScene {
	private static final int SKY = 1, BRIDGE = 2, GATE = 4, BEACON = 5, MOTE = 6, GLASS = 7;
	private static final int VAULT = 8, AURA = 9, SEAL = 10, SILL = 11, LANTERN = 12, TETHER = 13;
	private static ShaderInstance shader, impact;
	private static boolean impactPending;
	private static float impactX, impactY;
	private static TextureTarget scenery;
	private BufferBuilder mesh;
	private final float seconds;
	private final boolean detached;
	private final float x, y, z;

	static void register() {
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, level) -> {
			if (scenery != null) scenery.destroyBuffers();
			scenery = null;
		});
		CoreShaderRegistrationCallback.EVENT.register(ctx -> {
			ctx.register(CodexOfFate.id("fold"), DefaultVertexFormat.POSITION_TEX_COLOR, loaded -> shader = loaded);
			ctx.register(CodexOfFate.id("fold_impact"), DefaultVertexFormat.POSITION_TEX, loaded -> impact = loaded);
		});
		WorldRenderEvents.LAST.register(ctx -> {
			impactPending = false;
			var mc = Minecraft.getInstance();
			if (mc.player == null || shader == null) return;
			if (ctx.world().dimension() == Passage.LEVEL) {
				var path = Passage.of(mc.player);
				if (path != null) new FoldScene(ctx, path, path.start(), true);
				return;
			}
			if (TravelView.preview != null && !mc.options.hideGui)
				new FoldScene(ctx, null, TravelView.preview, false);
			boolean captured = false;
			for (var owner : ctx.world().players()) {
				var path = Passage.of(owner);
				if (path == null || path.phase() != Passage.Phase.OPEN && path.phase() != Passage.Phase.ENTER
						&& path.phase() != Passage.Phase.ARRIVE) continue;
				boolean arrival = path.phase() == Passage.Phase.ARRIVE;
				if (arrival && path.age(owner) >= 28) continue;
				float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
				Vec3 anchor = arrival ? PassageMotion.rearGate(owner, path, partial) : path.gate();
				if (anchor.distanceToSqr(ctx.camera().getPosition()) > 96 * 96) continue;
				if (!captured) {
					capture(mc);
					captured = true;
				}
				new FoldScene(ctx, path, anchor, false);
			}
		});
	}

	// Project with the world lens, composite after both hands, and leave the HUD untouched.
	// Only the local traveller's grip can arm this frame, never another player's gate.
	private static void projectImpact(Matrix4f transform, float at, float age, float power, boolean exit) {
		if (impact == null || power <= 0 || age < TearTimeline.SNAP || age >= Passage.RIP) return;
		var center = new Vector4f(0,1.55f,at,1).mul(transform);
		if (center.w <= .01f || Math.abs(center.x) > center.w || Math.abs(center.y) > center.w) return;
		impactX = .5f+.5f*center.x/center.w;
		impactY = .5f+.5f*center.y/center.w;
		impact.safeGetUniform("Phase").set(age-TearTimeline.SNAP, power, age < TearTimeline.CUT ? 0f : 1f, exit ? 1f : 0f);
		impactPending = true;
	}

	static void drawImpact(Minecraft mc) {
		if (!impactPending) return;
		impactPending = false;
		RiftImpact.composite(mc, impact, impactX, impactY, false);
	}

	// Copy once for all open gates, before any refracted geometry or first-person hands.
	// Deathmark can hold a separate freeze frame across multiple renders.
	private static void capture(Minecraft mc) {
		var main = mc.getMainRenderTarget();
		if (scenery == null)
			scenery = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
		else if (scenery.width != main.width || scenery.height != main.height)
			scenery.resize(main.width, main.height, Minecraft.ON_OSX);
		main.bindWrite(true);
		scenery.bindRead();
		GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, main.width, main.height);
		scenery.unbindRead();
	}

	private FoldScene(WorldRenderContext ctx, Passage path, Vec3 anchor, boolean inside) {
		float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
		seconds = (ctx.world().getGameTime() % 24000 + partial) * .05f;
		detached = ctx.camera().isDetached();
		Vec3 eye = ctx.camera().getPosition().subtract(anchor);
		Vec3 forward = path == null ? eye.multiply(-1,0,-1).normalize() : path.direction();
		x = (float)(-eye.x * forward.z + eye.z * forward.x);
		y = (float)eye.y;
		z = (float)eye.dot(forward);
		var transform = new Matrix4f(ctx.projectionMatrix()).mul(ctx.positionMatrix())
				.translate((float)-eye.x, (float)-eye.y, (float)-eye.z)
				.rotateY((float)Math.atan2(forward.x, forward.z)).scale(-1, 1, 1);
		float age = path == null ? 0 : Math.max(0, ctx.world().getGameTime() - path.since() + partial);
		float length = path == null ? 0 : (float)path.length();
		var mc = Minecraft.getInstance();
		float power = mc.options.screenEffectScale().get().floatValue();
		float flash = PassageCamera.strength(mc);
		var player = mc.player;
		if (path != null && (path.phase() == Passage.Phase.OPEN || path.phase() == Passage.Phase.EXIT)
				&& player != null && player == ctx.camera().getEntity() && player.isAlive() && !player.isSpectator()
				&& path == Passage.of(player)) {
			age = PassageMotion.renderAge(player, path, partial);
			projectImpact(transform, inside ? length + Passage.EXIT_LIP : 0, age, flash, inside);
		}
		shader.safeGetUniform("Eye").set(x, y, z);
		shader.safeGetUniform("Transform").set(transform);
		shader.safeGetUniform("Time").set(seconds, 0f, 0f, length);
		shader.safeGetUniform("Impact").set(0f, power, flash, inside ? 1f : 0f);
		if (inside) {
			begin();
			cosmos();
			draw(false);
			begin();
			bridge(length);
			vaults(length, false);
			draw(true);
			begin();
			vaults(length, true);
			motes(length, true, 0);
			draw(false);
			float far = length + Passage.EXIT_LIP;
			boolean exit = path.phase() == Passage.Phase.EXIT;
			gate(far, exit ? age : 0, exit ? age - Passage.RIP : -1, false, true, power, flash, length);
			if (path.phase() == Passage.Phase.WALK && age < 28)
				gate(-1.19f, age, 0, true, true, power, flash, length);
		} else if (path != null) {
			boolean rear = path.phase() == Passage.Phase.ARRIVE;
			float time = path.phase() == Passage.Phase.ENTER ? Passage.RIP + age : age;
			gate(0, time, path.step(age), rear, false, power, flash, length);
		} else {
			begin();
			float size = Math.max(.45f, (float)eye.length() * .016f);
			panel(BEACON, 0, size + .08f, 0, size, size, 0xffffff);
			draw(false);
		}
	}

	private void begin() {
		mesh = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
	}

	private void gate(float at, float t, float step, boolean rear, boolean inside, float power, float flash, float length) {
		float closing = rear ? ease(13, 25, t) : 0;
		float aperture = rear ? 1-closing : TearTimeline.aperture(t);
		float pull = rear ? 1-ease(20,28,t) : ease(TearTimeline.CONTACT-3, TearTimeline.SNAP, t);
		if (pull <= 0 && (!inside || rear)) return;
		float hit = rear ? 50 : t - TearTimeline.SNAP;
		float passing = rear ? 1-closing : ease(0, 12, step);
		shader.safeGetUniform("Time").set(seconds, aperture, pull, length);
		shader.safeGetUniform("Impact").set(hit, power, flash, inside ? 1f : 0f);
		shader.safeGetUniform("Door").set(passing, rear ? 1f : 0f, closing, 0f);
		begin();
		if (inside && !rear && t < TearTimeline.SNAP+4)
			panel(SEAL, 0, 1.55f, at+.02f, 2.58f, 2.44f, 0xffffff);
		if (pull > 0) {
			if (rear || step >= 0) {
				float z0 = at - (rear ? .4f : 1.45f);
				float z1 = at + (rear ? 1.7f : .6f);
				point(SILL,-1.27f,.024f,z0,-1,-1,0xffffff);
				point(SILL, 1.27f,.024f,z0, 1,-1,0xffffff);
				point(SILL, 1.27f,.024f,z1, 1, 1,0xffffff);
				point(SILL,-1.27f,.024f,z1,-1, 1,0xffffff);
			}
			panel(GATE, 0, 1.55f, at, 2.7f, 2.35f, 0xffffff);
			if (detached && !rear && step < 0 && t < Passage.HANDS) threads(t, at, aperture);
			if (aperture > 0) {
				glass(hit, aperture, power, at, rear);
				if (rear || hit >= 0) motes(aperture, false, at);
			}
		}
		draw(false);
	}

	// In the wide shot the seam is farther away than an arm's length. Keep the two
	// points of contact visible as the fingers release and the threads snap back.
	private void threads(float t, float at, float aperture) {
		float lift = TearTimeline.reach(t);
		float energy = ease(TearTimeline.CONTACT-3, TearTimeline.CONTACT+1, t)*(1-ease(TearTimeline.SNAP+2, Passage.RIP, t));
		if (energy == 0) return;
		float split = TearTimeline.split(t);
		float spread = TearTimeline.spread(t);
		for (int sign : new int[]{-1,1}) {
			float angle = -lift*PassageMotion.armPitch(t, sign);
			float reach = .58f*Mth.sin(angle);
			float wx = sign*(.34f - reach*Mth.sin(spread*lift));
			float wy = 1.31f - .58f*Mth.cos(angle);
			float wz = at - PassageMotion.setback(t) + reach*Mth.cos(spread*lift);
			for (int k=0; k<3; k++) {
				int tint = k == 0 ? 0xffd19b : 0x87ecff;
				for (int j=0; j<24; j++) {
					for (int corner=0; corner<4; corner++) {
						float u = (j + (corner==1 || corner==2 ? 1 : 0))/24f;
						float a = u*13 + k*2.0944f - t*.83f;
						float r = (.07f+.056f*split)*Mth.sin(u*Mth.PI)+.126f*(1-u);
						float width = energy*(.008f+.024f*Mth.sin(u*Mth.PI));
						float x = Mth.lerp(u, wx, sign*aperture*.78f) + r*Mth.cos(a);
						float y = Mth.lerp(u, wy, 1.48f-.17f*sign) + r*Mth.sin(a);
						float z = Mth.lerp(u, wz, at-.03f);
						int v = corner<2 ? -1 : 1;
						point(TETHER,x,y+v*width,z,u,v,tint);
					}
				}
			}
		}
	}

	private void cosmos() {
		// Closed camera-centred sky, independent of the vanilla fog and view distance.
		float r = 15;
		for (int sign : new int[]{-1, 1}) {
			panel(SKY, x, y, z+sign*r, r, r, 0xffffff);
			for (int corner = 0; corner < 4; corner++) {
				float a = (corner == 0 || corner == 3) ? -r : r;
				float b = corner < 2 ? -r : r;
				point(SKY, x+sign*r, y+a, z+b, 0, 0, 0xffffff);
			}
			for (int corner = 0; corner < 4; corner++) {
				float a = (corner == 0 || corner == 3) ? -r : r;
				float b = corner < 2 ? -r : r;
				point(SKY, x+a, y+sign*r, z+b, 0, 0, 0xffffff);
			}
		}
	}

	private void bridge(float length) {
		float end = length + 3.2f;
		point(BRIDGE,-2.4f,.01f,-3.3f,0,0,0xffffff);
		point(BRIDGE, 2.4f,.01f,-3.3f,0,0,0xffffff);
		point(BRIDGE, 2.4f,.01f,end,0,0,0xffffff);
		point(BRIDGE,-2.4f,.01f,end,0,0,0xffffff);
	}

	// Independent arches with front and back faces, intrados and outer edge. The inlay
	// and the keystone highlights follow their local coordinates through every break.
	private void vaults(float length, boolean glow) {
		int count = Math.max(2, Math.round((length + 3) / 3.55f));
		for (int bay = 0; bay <= count; bay++) {
			float at = -1.65f + (length + 3.6f)*bay/count;
			boolean last = bay == count;
			float radius = last ? 2.43f : 3.32f + .19f*Mth.sin(2.47f*bay);
			float angle = bay*.57f + .038f*Mth.sin(seconds*.84f + bay);
			for (int i=0; i<64; i++) {
				float a = angle + i*Mth.TWO_PI/64;
				float b = a + Mth.TWO_PI/64;
				float lift = i%8 == 0 ? .145f : 0;
				float lo = radius - lift, hi = radius + .25f + lift;
				float depth = .135f + lift;
				if (glow) {
					arc(AURA, a,b,lo-.49f,lo+.24f,at,at,i,0xffffff);
					continue;
				}
				float gap = i%8 == 0 ? .006f : .001f;
				a += gap;
				b -= gap;
				int stone = (i%8 == 0 ? 0x00ff00 : 0) | (bay*81+i*61 & 255);
				arc(VAULT,a,b,lo,hi,at-depth,at-depth,i,0xff0000|stone);
				arc(VAULT,a,b,lo,hi,at+depth,at+depth,i,0xff0000|stone);
				arc(VAULT,a,b,lo,lo,at-depth,at+depth,i,0x880000|stone);
				arc(VAULT,a,b,hi,hi,at-depth,at+depth,i,0x240000|stone);
			}
			for (int sign : new int[]{-1,1}) {
				float px = sign*1.98f;
				float py = .84f+.095f*Mth.sin(1.4f*seconds+bay*2.7f+sign);
				if (glow) {
					panel(LANTERN,px,py,at,.82f,1.28f,0xffc479);
				} else {
					for (int i=0; i<6; i++) {
						float a = i*Mth.TWO_PI/6 + seconds*.36f + bay;
						float b = a + Mth.TWO_PI/6;
						float r = .119f;
						int light = (93 + (int)(81*Mth.cos(a*2.1f)))<<16;
						point(VAULT,px,py-.43f,at,0,-1,light|0xff95);
						point(VAULT,px+r*Mth.cos(a),py,at+r*Mth.sin(a),0,0,light|0xff95);
						point(VAULT,px,py+.43f,at,1,1,light|0xff95);
						point(VAULT,px+r*Mth.cos(b),py,at+r*Mth.sin(b),1,0,light|0xff95);
					}
				}
			}
		}
	}

	private void arc(int kind, float a, float b, float r, float s, float front, float back, int tile, int color) {
		point(kind, r*Mth.cos(a), 1.55f+r*Mth.sin(a),front,tile,0,color);
		point(kind, r*Mth.cos(b), 1.55f+r*Mth.sin(b),front,tile+1,0,color);
		point(kind, s*Mth.cos(b), 1.55f+s*Mth.sin(b),back,tile+1,1,color);
		point(kind, s*Mth.cos(a), 1.55f+s*Mth.sin(a),back,tile,1,color);
	}

	// Two facets per splinter. The shared edge is the ridge, the fourth vertex sits
	// behind it. Signed barycentric coordinates distinguish the two reflections.
	private void glass(float age, float aperture, float power, float at, boolean rear) {
		float release = ease(-1, 3, age);
		float scatter = 1 - (float)Math.exp(-Math.max(0, age) * .17);
		float fade = 1 - ease(9, 27, age);
		for (int i = 0; i < 112; i++) {
			boolean flying = i >= 40;
			if (flying && (fade*release*power <= 0)) break;
			float side = i%2 == 0 ? -1 : 1;
			float seed = i * 3.87496f;
			float height = (i*.7548777f % 1 - .5f)*2.66f;
			float energy = .5f + .5f*Mth.sin(i*41.73f);
			float drift = seconds*.87f + seed;
			float width = .75f * (1 - .48f*Math.abs(height));
			float x = .14f*height + side * (width + .04f + .39f*energy) * aperture;
			float y = 1.55f + height + .054f*Mth.cos(drift);
			float z = at + (rear ? 1 : -1)*(.14f + .145f*Mth.sin(drift*.7f));
			float size = (.034f + .083f*energy) * Math.min(1, aperture*3);
			float spin = drift + release*1.36f;
			if (flying) {
				x += side * (scatter*(.36f + .92f*energy) - .33f);
				y += scatter * Mth.sin(seed*3) * .72f - .00135f*age*age;
				z -= scatter * (.14f + .84f*Mth.cos(seed*2.92f));
				size *= fade * release * power * 1.48f;
				spin += age * (.22f + energy * .27f);
			}
			float angle = seed*2.83f + spin*.38f;
			float dx = size*Mth.cos(angle), dy = size*Mth.sin(angle);
			float nx = -.53f*dy*Mth.cos(spin), ny = .53f*dx*Mth.cos(spin), nz = .53f*size*Mth.sin(spin);
			int shade = Math.round(255*(.5f+.5f*Mth.sin(spin)));
			int tint = (shade<<16) | (Math.round(255*energy)<<8) | (i%5 == 0 ? 255 : 0);
			point(GLASS,x+dx,y+dy,z-.16f*size,0,0,tint);
			point(GLASS,x+nx-.33f*dx,y+ny-.33f*dy,z+nz,0,1,tint);
			point(GLASS,x-dx,y-dy,z-nz*.5f,1,0,tint);
			point(GLASS,x-.48f*nx-.62f*dx,y-.48f*ny-.62f*dy,z-.54f*nz+.15f*size,0,-1,tint);
		}
	}

	private void motes(float length, boolean inside, float at) {
		int count = inside ? 120 + (int)(length*6) : 36;
		for (int i = 0; i < count; i++) {
			float t = (i*.618034f + seconds * (inside ? .07f : .4f)) % 1;
			float a = i * 7.27f + seconds * .53f;
			float px = inside ? (2.6f + .76f*Mth.sin(i*12.5f))*Mth.cos(a) : (i%2==0 ? 1 : -1) * (.62f + .81f*t)*length;
			float py = inside ? 1.3f + 2.55f*Mth.sin(a) : 1.55f + 1.48f*Mth.sin(a);
			float pz = inside ? t * (length + 3) - 2 : at - .48f*t;
			float r = (.012f + .014f * (1+Mth.cos(a*3))) * (inside ? 1 : Mth.sin(t*Mth.PI) * .58f);
			panel(MOTE, px, py, pz, r, r * (inside ? 1.7f : 1), i%3==0 ? 0xffca7e : 0x76e6ff);
		}
	}

	private void panel(int type, float cx, float cy, float depth, float w, float h, int color) {
		point(type, cx-w, cy-h, depth,-1,-1, color);
		point(type, cx+w, cy-h, depth, 1,-1, color);
		point(type, cx+w, cy+h, depth, 1, 1, color);
		point(type, cx-w, cy+h, depth,-1, 1, color);
	}

	private void point(int type, float x, float y, float z, float u, float v, int rgb) {
		mesh.addVertex(x, y, z).setUv(u,v).setColor(type, rgb>>16&255, rgb>>8&255, rgb&255);
	}

	private void draw(boolean opaque) {
		var previous = RenderSystem.getShader();
		int texture = RenderSystem.getShaderTexture(0);
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(opaque);
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		try {
			if (scenery != null) RenderSystem.setShaderTexture(0, scenery.getColorTextureId());
			RenderSystem.setShader(() -> shader);
			BufferUploader.drawWithShader(mesh.buildOrThrow());
		} finally {
			RenderSystem.setShaderTexture(0, texture);
			RenderSystem.setShader(() -> previous);
			RenderSystem.defaultBlendFunc();
			RenderSystem.disableBlend();
			RenderSystem.enableCull();
			RenderSystem.depthMask(true);
		}
	}
}
