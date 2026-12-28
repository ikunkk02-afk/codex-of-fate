package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.EarthRift;

public final class RiftImpact {
	private static ShaderInstance shader;
	private static TextureTarget copy;
	private static Vec3 hit;
	private static long birth;
	private static float cx, cy;
	private static boolean sounded;
	private static boolean celestial;
	private static float firstFrame;

	// The pupil is .02 above the centre of the sky quad, which rises to 32 degrees.
	static void judgment(float yaw) {
		start(Vec3.directionFromRotation(-33.15f,yaw),true);
	}

	private static void start(Vec3 target, boolean eye) {
		hit = target;
		celestial = eye;
		birth = Minecraft.getInstance().level.getGameTime();
		firstFrame = -1;
		sounded = eye; // Judgment already plays its strike sound on the server.
		cx = cy = .5f;
	}

	static void register() {
		CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(CodexOfFate.id("rift_impact"),
				DefaultVertexFormat.POSITION_TEX, loaded -> shader = loaded));
		ClientPlayNetworking.registerGlobalReceiver(EarthRift.Impact.TYPE,
				(packet,ctx) -> start(packet.pos().getCenter(),false));
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc,world) -> {
			hit = null;
			if (copy != null) copy.destroyBuffers();
			copy = null;
		});
		WorldRenderEvents.LAST.register(ctx -> {
			// Allocate the screen copy while the book is open, before terrain and debris arrive.
			var mc = Minecraft.getInstance();
			if (mc.options.screenEffectScale().get() > 0) {
				if (RiftGesture.active()) prepareCopy(mc, false);
				else if ((copy == null || !copy.useDepth) && mc.player != null && Deathmark.active(mc.player)
						&& !mc.options.hideLightningFlash().get()) prepareCopy(mc, true);
			}
			if (hit == null) return;
			Vec3 d = celestial ? hit : hit.subtract(ctx.camera().getPosition());
			var q = new Vector4f((float)d.x,(float)d.y,(float)d.z,celestial ? 0 : 1)
					.mul(ctx.positionMatrix()).mul(ctx.projectionMatrix());
			cx = cy = .5f;
			if (q.w > .01f && (!celestial || (Math.abs(q.x) < q.w && Math.abs(q.y) < q.w))) {
				cx = Math.clamp(.5f+.5f*q.x/q.w,.08f,.92f);
				cy = Math.clamp(.5f+.5f*q.y/q.w,.08f,.92f);
			}
		});
	}

	private static void prepareCopy(Minecraft mc, boolean depth) {
		var main = mc.getMainRenderTarget();
		if (copy == null || depth && !copy.useDepth) {
			if (copy != null) copy.destroyBuffers();
			copy = new TextureTarget(main.width, main.height, depth, Minecraft.ON_OSX);
		}
		else if (copy.width != main.width || copy.height != main.height)
			copy.resize(main.width, main.height, Minecraft.ON_OSX);
		else return;
		main.bindWrite(true);
	}

	// Vanilla clears the world depth before rendering first-person hands.
	static void captureDepth(Minecraft mc) {
		prepareCopy(mc, true);
		var main = mc.getMainRenderTarget();
		copy.copyDepthFrom(main);
		main.bindWrite(true);
	}

	// Sample the actual scene (including hands), before vanilla draws the HUD.
	public static void draw(float partial) {
		var mc = Minecraft.getInstance();
		if (mc.level == null) return;
		if (hit == null) {
			DeathmarkImpact.draw(mc);
			return;
		}
		DeathmarkImpact.cancel();
		float t = mc.level.getGameTime()-birth+partial;
		if (firstFrame < 0) {
			if (!celestial && t < 3) return;
			firstFrame = t;
		}
		t -= firstFrame;
		if (t >= 11) { hit = null; return; }
		if (!sounded) {
			sounded = true;
			mc.level.playLocalSound(mc.player.getX(),mc.player.getY(),mc.player.getZ(),
					SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS,.7f,.73f,false);
		}
		float strength = mc.options.screenEffectScale().get().floatValue();
		if (shader == null || strength <= 0) return;
		shader.safeGetUniform("Phase").set(t,strength,mc.options.hideLightningFlash().get() ? 0f : 1f,celestial ? 1f : 0f);
		composite(mc, shader, cx, cy, false);
	}

	// Share a single scene texture. Only Deathmark holds its initial contact frame.
	static void composite(Minecraft mc, ShaderInstance program, float x, float y, boolean hold) {
		var main = mc.getMainRenderTarget();
		int w = main.width, h = main.height;
		if (!hold || copy == null || copy.width != w || copy.height != h) {
			prepareCopy(mc, false);
			main.bindWrite(true);
			copy.bindRead();
			GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,0,0,w,h);
			copy.unbindRead();
		}

		var previous = RenderSystem.getShader();
		int texture = RenderSystem.getShaderTexture(0), depth = RenderSystem.getShaderTexture(1);
		program.safeGetUniform("Focus").set(x,y,1f/w,1f/h);
		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableBlend();
		try {
			RenderSystem.setShaderTexture(0,copy.getColorTextureId());
			if (copy.useDepth) RenderSystem.setShaderTexture(1,copy.getDepthTextureId());
			RenderSystem.setShader(() -> program);
			var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
			b.addVertex(-1,-1,0).setUv(0,0);
			b.addVertex(1,-1,0).setUv(1,0);
			b.addVertex(1,1,0).setUv(1,1);
			b.addVertex(-1,1,0).setUv(0,1);
			BufferUploader.drawWithShader(b.buildOrThrow());
		} finally {
			RenderSystem.setShaderTexture(0,texture);
			RenderSystem.setShaderTexture(1,depth);
			RenderSystem.setShader(() -> previous);
			RenderSystem.depthMask(true);
			RenderSystem.enableDepthTest();
		}
	}
}
