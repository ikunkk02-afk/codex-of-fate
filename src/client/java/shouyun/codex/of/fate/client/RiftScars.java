package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.EarthRift;

import static shouyun.codex.of.fate.client.RiteScene.ease;
import static shouyun.codex.of.fate.client.RiteWeather.noise;

/** Find the lips of the actual cut, including turns, vertical walls and overhangs. */
final class RiftScars {
	private static final Direction[] SIDES = Direction.values();
	private static final int LIFE = 30, LIMIT = 640;
	private static final List<Edge> edges = new ArrayList<>();
	private static final List<Batch> pending = new ArrayList<>();
	private static ShaderInstance shader;

	private record Batch(List<EarthRift.Chip> chips, long birth) {}
	private record Edge(BlockPos support, Vec3 center, Vec3 outward, Vec3 face, Vec3 along, float seed, long birth) {}

	static void register() {
		CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(CodexOfFate.id("rift_scar"),
				DefaultVertexFormat.POSITION_TEX_COLOR, loaded -> shader = loaded));
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, world) -> { pending.clear(); edges.clear(); });
		ClientPlayNetworking.registerGlobalReceiver(EarthRift.Rubble.TYPE, (msg, ctx) -> {
			if (pending.size() < 8) pending.add(new Batch(new ArrayList<>(msg.chips()), ctx.client().level.getGameTime()));
		});
		ClientTickEvents.END_WORLD_TICK.register(RiftScars::tick);
		WorldRenderEvents.LAST.register(ctx -> {
			if (!edges.isEmpty() && shader != null) draw(ctx);
		});
	}

	private static void tick(ClientLevel world) {
		if (edges.isEmpty() && pending.isEmpty()) return;
		long now = world.getGameTime();
		edges.removeIf(e -> now - e.birth >= LIFE || world.isEmptyBlock(e.support));
		int debris = 6;
		for (var it = pending.iterator(); it.hasNext();) {
			var batch = it.next();
			// The vanilla section update can arrive one or two ticks after our packet.
			if (now - batch.birth < 1) continue;
			int keep = 0;
			for (var chip : batch.chips) {
				if (!world.isEmptyBlock(chip.pos())) {
					batch.chips.set(keep++, chip);
					continue;
				}
				int start = edges.size();
				findEdges(world, chip.pos(), now);
				if (debris > 0 && (edges.size() > start || chip.pos().hashCode() % 13 == 0)) {
					var direction = edges.size() == start ? new Vec3(0, 1, 0) : edges.get(start).face;
					RiftRubble.scatter(world, chip.pos().getCenter().add(direction.scale(.46)), chip.state(), direction);
					debris--;
				}
			}
			if (keep == 0 || now - batch.birth >= 5) it.remove();
			else batch.chips.subList(keep, batch.chips.size()).clear();
		}
		if (edges.size() > LIMIT) edges.subList(0, edges.size() - LIMIT).clear();
	}

	private static void findEdges(ClientLevel world, BlockPos gap, long now) {
		var test = new BlockPos.MutableBlockPos();
		for (Direction side : SIDES) {
			test.setWithOffset(gap, side);
			if (!world.getBlockState(test).isSolidRender(world, test)) continue;
			BlockPos support = test.immutable();
			for (Direction open : SIDES) {
				if (side.getAxis() == open.getAxis()) continue;
				test.setWithOffset(support, open);
				if (world.getBlockState(test).isSolidRender(world, test)) continue;
				test.setWithOffset(gap, open);
				if (world.getBlockState(test).isSolidRender(world, test)) continue;
				Vec3 n = Vec3.atLowerCornerOf(side.getOpposite().getNormal());
				Vec3 f = Vec3.atLowerCornerOf(open.getNormal());
				Vec3 center = support.getCenter().add(n.add(f).scale(.505));
				edges.add(new Edge(support, center, n, f, n.cross(f),
						noise(support.hashCode() * 31 + open.ordinal()), now));
			}
		}
	}

	private static void draw(WorldRenderContext ctx) {
		var options = Minecraft.getInstance().options;
		float power = options.screenEffectScale().get().floatValue() * (options.hideLightningFlash().get() ? .6f : 1);
		if (power <= 0) return;
		var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
		var camera = ctx.camera().getPosition();
		var forward = new Vec3(ctx.camera().getLookVector());
		float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
		long now = ctx.world().getGameTime();
		for (Edge e : edges) {
			Vec3 d = e.center.subtract(camera);
			if (d.dot(forward) < -1 || d.lengthSqr() > 58*58) continue;
			float t = now - e.birth + partial;
			float strength = power * (1 - ease(9 + 7*e.seed, LIFE, t));
			int color = (int)(255*strength) << 24 | (int)(255*e.seed) << 16 | (int)(255*t/LIFE) << 8;
			var left = d.subtract(e.along.scale(.5));
			var right = left.add(e.along);
			// Fold a single glowing line over both sides of the exposed corner.
			if (d.dot(e.face) < 0) band(b, left, right, e.outward.scale(-.42), color);
			if (d.dot(e.outward) < 0) band(b, left, right, e.face.scale(-.42), color);
			float launch = e.seed > .67f ? (e.seed-.67f)*24 + 4 : 0;
			if (t >= launch && t - launch < 18) spark(b, d, forward, e, t - launch, color);
		}
		var mesh = b.build();
		if (mesh == null) return;
		shader.safeGetUniform("Transform").set(new Matrix4f(ctx.projectionMatrix()).mul(ctx.positionMatrix()));
		var previous = RenderSystem.getShader();
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		try {
			RenderSystem.setShader(() -> shader);
			BufferUploader.drawWithShader(mesh);
		} finally {
			RenderSystem.setShader(() -> previous);
			RenderSystem.defaultBlendFunc();
			RenderSystem.disableBlend();
			RenderSystem.enableCull();
			RenderSystem.depthMask(true);
		}
	}

	private static void band(BufferBuilder b, Vec3 a, Vec3 z, Vec3 depth, int color) {
		vertex(b, a, 0, 0, color);
		vertex(b, z, 1, 0, color);
		vertex(b, z.add(depth), 1, 1, color);
		vertex(b, a.add(depth), 0, 1, color);
	}

	// Hot splinters shoot away from the rim, then fall in short, tapering arcs.
	private static void spark(BufferBuilder b, Vec3 d, Vec3 forward, Edge e, float t, int color) {
		float life = 10 + e.seed*10;
		if (t >= life) return;
		Vec3 v = e.face.scale(.11 + .25*e.seed).add(e.outward.scale(.14))
				.add(e.along.scale(.29 * Mth.sin(e.seed*47))).add(0, .16 + .18*e.seed, 0);
		Vec3 head = d.add(v.scale(t)).add(0, -.017*t*t, 0);
		Vec3 velocity = v.add(0, -.034*t, 0);
		Vec3 tail = head.subtract(velocity.scale(2.65 - 1.6*t/life));
		Vec3 w = velocity.cross(forward).normalize().scale(.135 * (1-t/life));
		vertex(b, head.subtract(w), 3, 0, color);
		vertex(b, head.add(w), 5, 0, color);
		vertex(b, tail.add(w), 5, 1, color);
		vertex(b, tail.subtract(w), 3, 1, color);
	}

	private static void vertex(BufferBuilder b, Vec3 p, float u, float v, int color) {
		b.addVertex((float)p.x, (float)p.y, (float)p.z).setUv(u, v).setColor(color);
	}
}
