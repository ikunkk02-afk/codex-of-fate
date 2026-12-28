package shouyun.codex.of.fate.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import shouyun.codex.of.fate.ReturningBlocks;

import static shouyun.codex.of.fate.ReturningBlocks.FLIGHT_TICKS;
import static shouyun.codex.of.fate.client.RiteScene.ease;
import static shouyun.codex.of.fate.client.RiteWeather.noise;

/** Render the original block models in transit. Only vanilla updates change the world. */
final class ReturningTerrain {
	private static final int LIMIT = 1024;
	private static final List<Flight> flights = new ArrayList<>();
	private static final RandomSource random = RandomSource.create();
	private static int soundDelay;

	static void register() {
		MendingLight.register(flights);
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, world) -> flights.clear());
		ClientPlayConnectionEvents.DISCONNECT.register((connection, mc) -> flights.clear());
		ClientPlayNetworking.registerGlobalReceiver(ReturningBlocks.TYPE, (msg, ctx) -> {
			var world = ctx.client().level;
			// Sample dense rings evenly and leave space for the next part of the wave.
			int count = msg.cells().size();
			int budget = Math.min(count, (LIMIT - flights.size() + 15) / 16);
			for (int i = 0; i < budget; i++) {
				var cell = msg.cells().get(i * count / budget);
				if (loaded(world, cell.pos()) && world.isEmptyBlock(cell.pos())
						&& cell.state().getRenderShape() == RenderShape.MODEL)
					flights.add(new Flight(world, cell, msg.origin()));
			}
		});
		ClientTickEvents.END_WORLD_TICK.register(world -> {
			if (soundDelay > 0) soundDelay--;
			if (!flights.isEmpty()) flights.removeIf(flight -> flight.tick(world));
		});
		WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
			if (flights.isEmpty()) return;
			float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
			for (var flight : flights) flight.render(ctx, partial);
		});
	}

	private static boolean loaded(ClientLevel world, BlockPos pos) {
		return world.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
	}

	// A flying cube has no opaque neighbours. Sample light along its path, while
	// keeping the destination's biome tint, model variant and texture rotation.
	private record AirLight(ClientLevel world, int sky, int block) implements BlockAndTintGetter {
		public int getBrightness(LightLayer layer, BlockPos pos) { return layer == LightLayer.SKY ? sky : block; }
		public float getShade(Direction side, boolean shade) { return world.getShade(side, shade); }
		public int getBlockTint(BlockPos pos, ColorResolver resolver) { return world.getBlockTint(pos, resolver); }
		public BlockState getBlockState(BlockPos pos) { return Blocks.AIR.defaultBlockState(); }
		public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
		public BlockEntity getBlockEntity(BlockPos pos) { return null; }
		public LevelLightEngine getLightEngine() { return world.getLightEngine(); }
		public int getHeight() { return world.getHeight(); }
		public int getMinBuildHeight() { return world.getMinBuildHeight(); }
	}

	static final class Flight {
		final BlockPos pos;
		final BlockState state;
		final AABB bounds;
		final Vec3 reach;
		final float phase, turn, pitch, radius;
		final boolean cube;
		final Matrix4f model = new Matrix4f();
		int age, landed = -1;
		float progress, glow;

		Flight(ClientLevel world, ReturningBlocks.Cell cell, Vec3 origin) {
			pos = cell.pos();
			state = cell.state();
			bounds = new AABB(pos).inflate(12);
			cube = state.canOcclude() && state.isCollisionShapeFullBlock(world, pos);
			int seed = (int)state.getSeed(pos);
			phase = (float)((pos.getX() * .56 + pos.getZ() * .43 + pos.getY() * .37) % Mth.TWO_PI) + noise(seed) * .72f;
			turn = (seed < 0 ? -1 : 1) * (.68f + noise(seed + 1) * 1.05f);
			pitch = noise(seed + 2) * 1.65f - .825f;
			radius = .48f + .51f * noise(seed + 3);
			// Pull wall fragments out towards the caster, and floor fragments up into the light.
			Vec3 from = origin.subtract(pos.getCenter());
			double horizontal = from.horizontalDistance();
			double lift = 3.7 + 3.6 * noise(seed + 4);
			if (horizontal < .5 || from.y > 1.25 && world.isEmptyBlock(pos.above()) && world.isEmptyBlock(pos.above(3)))
				reach = new Vec3(0, lift, 0);
			else
				reach = new Vec3(from.x / horizontal * lift, .58 + Math.clamp(from.y * .05, -.9, .9), from.z / horizontal * lift);
		}

		boolean tick(ClientLevel world) {
			if (++age > FLIGHT_TICKS + 8 || !loaded(world, pos)) return true;
			var actual = world.getBlockState(pos);
			if (actual.isAir()) return landed >= 0;
			if (actual != state || age < FLIGHT_TICKS - 4) return true;
			if (landed < 0) {
				landed = age;
				if (soundDelay == 0) {
					world.playLocalSound(pos, state.getSoundType().getPlaceSound(), SoundSource.BLOCKS,
							.32f, .96f + radius * .24f, false);
					soundDelay = 5;
				}
			}
			return false;
		}

		void render(WorldRenderContext ctx, float partial) {
			glow = 0;
			if (ctx.frustum() != null && !ctx.frustum().isVisible(bounds)) return;
			float t = age + partial;
			// Settle just ahead of the server. The final pose covers chunk mesh rebuilding.
			progress = landed >= 0 ? 1 : Math.min(1, t / (FLIGHT_TICKS - 2));
			float u = progress;
			float rise = (.38f + .62f * ease(0, .30f, u)) * (1 - ease(.30f, 1, u));
			float twist = 1 - ease(.07f, .86f, u);
			float a = phase - 3.7f * (1 - twist);
			float drift = (3.5f+2.5f*radius) * (1 - ease(.18f, .97f, u));
			Vec3 target = pos.getCenter().subtract(ctx.camera().getPosition());
			float x = (float)(target.x + rise * reach.x) + drift * Mth.cos(a);
			float y = (float)(target.y + rise * reach.y) + drift * .21f * Mth.sin(a);
			float z = (float)(target.z + rise * reach.z) + drift * Mth.sin(a);
			// Avoid covering the lens in transit, but reach full size before the terrain takes over.
			float distanceSq = x*x + y*y + z*z;
			float clear = Mth.lerp(ease(.68f, .98f, u), ease(.45f, 2.25f, distanceSq), ease(.18f, .64f, distanceSq));
			float scale = clear * (.67f * ease(0, .22f, u) + .33f * ease(.28f, .96f, u));
			if (landed < 0) scale *= 1 - ease(FLIGHT_TICKS + 3, FLIGHT_TICKS + 8, t);
			if (scale < .025f) return;
			glow = clear * ease(0, .15f, u) * (1 - ease(FLIGHT_TICKS - 1, FLIGHT_TICKS + 7, t));
			model.translation(x, y, z).rotateYXZ(turn * twist, pitch * twist, .38f * Mth.sin(a) * twist)
					.scale(scale);
			if (landed >= 0 && age > landed + 1) return;
			var pose = ctx.matrixStack();
			pose.pushPose();
			pose.mulPose(model);
			if (landed >= 0) pose.scale(.996f, .996f, .996f);
			pose.translate(-.5, -.5, -.5);
			var buffer = ctx.consumers().getBuffer(ItemBlockRenderTypes.getMovingBlockRenderType(state));
			BlockAndTintGetter light = ctx.world();
			if (u < .94f) {
				var camera = ctx.camera().getPosition();
				var sample = BlockPos.containing(x + camera.x, y + camera.y, z + camera.z);
				int ambient = (int)(10 * (1 - ease(.52f, .94f, u)));
				light = new AirLight(ctx.world(), light.getBrightness(LightLayer.SKY, sample),
						Math.max(ambient, light.getBrightness(LightLayer.BLOCK, sample)));
			}
			Minecraft.getInstance().getBlockRenderer().renderBatched(state, pos, light, pose, buffer, false, random);
			pose.popPose();
		}
	}
}
