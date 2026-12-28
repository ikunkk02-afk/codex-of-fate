package shouyun.codex.of.fate.client;

import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

final class RiftRubble {
	private record Piece(Vec3 origin, Vec3 velocity, float scale, float spin, BlockState state, long birth) {}
	private static final List<Fragment> fragments = new ArrayList<>();

	// Keep just a few larger chunks after the fast debris clears. Their swept
	// collision uses the client world and never places blocks or spawns drops.
	private static final class Fragment {
		final BlockState state;
		final float scale, spin;
		Vec3 previous, pos, velocity;
		int age;
		boolean bounced;

		Fragment(Vec3 start, BlockState state) {
			var random = Minecraft.getInstance().level.random;
			this.state = state;
			scale = .39f+random.nextFloat()*.34f;
			spin = random.nextFloat()*.14f-.07f;
			previous = pos = start;
			Vec3 toward = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(start).normalize();
			velocity = new Vec3(random.nextGaussian()*.082,.14+random.nextDouble()*.092,random.nextGaussian()*.082)
					.add(toward.x*.095,0,toward.z*.095);
		}

		boolean tick(net.minecraft.client.multiplayer.ClientLevel world) {
			previous = pos;
			if (++age > 60) return true;
			velocity = velocity.add(0,-.009,0);
			var next = pos.add(velocity);
			var hit = world.clip(new ClipContext(pos,next,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,
					Minecraft.getInstance().player));
			if (hit.getType() == HitResult.Type.BLOCK && velocity.y < 0) {
				if (bounced) return true;
				bounced = true;
				pos = hit.getLocation().add(0,scale*.45,0);
				velocity = velocity.multiply(.62,-.23,.62);
				age = Math.max(49,age);
			} else pos = next;
			return false;
		}
	}

	private static final List<Piece> pieces = new ArrayList<>();
	private static int soundDelay;

	static void scatter(ClientLevel world, Vec3 at, int stateId, Vec3 normal) {
		if (at.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > 40 * 40) return;
		var state = Block.stateById(stateId);
		var random = world.random;
		if (soundDelay == 0) {
			world.playLocalSound(at.x, at.y, at.z, SoundEvents.DEEPSLATE_BREAK, SoundSource.BLOCKS, 1.25f, .62f, false);
			soundDelay = 4;
		}
		if (fragments.size() < 6) fragments.add(new Fragment(at, state));
		if (pieces.size() >= 42) return;
		var velocity = new Vec3(random.nextGaussian()*.092, .22+random.nextDouble()*.24, random.nextGaussian()*.092)
				.add(normal.scale(.14));
		pieces.add(new Piece(at, velocity, .14f+random.nextFloat()*.25f, random.nextFloat()*.58f-.29f,
				state, world.getGameTime()));
		world.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y, at.z,
				velocity.x, velocity.y * .55, velocity.z);
	}

	static void register() {
		RiftScars.register();
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, world) -> { pieces.clear(); fragments.clear(); });
		ClientTickEvents.END_WORLD_TICK.register(world -> {
			if (soundDelay > 0) soundDelay--;
			pieces.removeIf(p -> world.getGameTime()-p.birth >= 17);
			fragments.removeIf(p -> p.tick(world));
		});
		WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
			if (pieces.isEmpty() && fragments.isEmpty()) return;
			float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
			for (var f : fragments) {
				float t = f.age+partial;
				draw(ctx,f.previous.lerp(f.pos,partial),f.state,f.scale*Math.clamp((60-t)/10,0f,1f),t*f.spin,t*.073f);
			}
			for (var p : pieces) {
				float t = ctx.world().getGameTime()-p.birth+partial;
				var pos = p.origin.add(p.velocity.scale(t)).add(0,-.026*t*t,0);
				draw(ctx,pos,p.state,p.scale*Math.clamp((17-t)/8,0f,1f),t*p.spin,t*.23f);
			}
		});
	}

	private static void draw(net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext ctx,
			Vec3 pos, BlockState state, float scale, float yaw, float roll) {
		if (scale <= 0) return;
		var pose = ctx.matrixStack();
		var blocks = Minecraft.getInstance().getBlockRenderer();
		var delta = pos.subtract(ctx.camera().getPosition());
		if (delta.lengthSqr() > 48*48 || delta.lengthSqr() < .5
				|| delta.dot(new Vec3(ctx.camera().getLookVector())) < -1) return;
		scale *= RiftSplit.debrisScale(ctx.camera().getPosition(),delta);
		pose.pushPose();
		pose.translate(delta.x,delta.y,delta.z);
		pose.mulPose(Axis.YP.rotation(yaw));
		pose.mulPose(Axis.XP.rotation(roll));
		pose.scale(scale,scale,scale);
		pose.translate(-.5,-.5,-.5);
		int light = LevelRenderer.getLightColor(ctx.world(),net.minecraft.core.BlockPos.containing(pos));
		blocks.renderSingleBlock(state,pose,ctx.consumers(),light,OverlayTexture.NO_OVERLAY);
		pose.popPose();
	}
}
