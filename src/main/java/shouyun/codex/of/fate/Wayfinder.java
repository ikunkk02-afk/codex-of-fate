package shouyun.codex.of.fate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shared preview and authoritative ray. Never generate terrain by pointing into the distance. */
public final class Wayfinder {
	public static final int MIN = 16, RANGE = 256;

	public static Vec3 aim(Player player) {
		Level level = player.level();
		if (level.dimension() != Level.OVERWORLD) return null;
		var start = player.getEyePosition();
		var end = start.add(player.getLookAngle().scale(RANGE));
		var ray = new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
		BlockPos hit = BlockGetter.traverseBlocks(start, end, ray, (ctx, pos) -> {
			if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)) return BlockPos.ZERO;
			var state = level.getBlockState(pos);
			if (state.isAir()) return null;
			var shape = ctx.getBlockShape(state, level, pos);
			return shape.clip(start, end, pos) == null ? null : pos.immutable();
		}, ctx -> null);
		if (hit == null || hit == BlockPos.ZERO || hit.distToCenterSqr(start) < (MIN-1)*(MIN-1)) return null;
		// A ray often meets the side of a ridge one or two blocks below the top.
		var target = nearby(level, hit.above(), 2, 5);
		if (target == null) return null;
		double distance = target.subtract(player.position()).horizontalDistance();
		return distance >= MIN && distance <= RANGE ? target : null;
	}

	static boolean hazard(BlockState block) {
		return !block.getFluidState().isEmpty() || block.getBlock() instanceof BaseFireBlock
				|| block.getBlock() instanceof CampfireBlock
				|| block.is(Blocks.MAGMA_BLOCK) || block.is(Blocks.CACTUS) || block.is(Blocks.WITHER_ROSE)
				|| block.is(Blocks.POWDER_SNOW) || block.is(Blocks.SWEET_BERRY_BUSH) || block.is(Blocks.POINTED_DRIPSTONE)
				|| block.is(Blocks.NETHER_PORTAL) || block.is(Blocks.END_PORTAL) || block.is(Blocks.END_GATEWAY);
	}

	static boolean safe(Level level, BlockPos feet) {
		if (level.isOutsideBuildHeight(feet.below()) || level.isOutsideBuildHeight(feet.above())
				|| !level.getWorldBorder().isWithinBounds(feet) || !level.hasChunkAt(feet)) return false;
		var base = level.getBlockState(feet.below());
		if (hazard(base) || !base.isFaceSturdy(level, feet.below(), Direction.UP)) return false;
		if (hazard(level.getBlockState(feet)) || hazard(level.getBlockState(feet.above()))) return false;
		double x = feet.getX() + .5, y = feet.getY(), z = feet.getZ() + .5;
		var body = new AABB(x-.31, y, z-.31, x+.31, y+1.85, z+.31);
		return level.getWorldBorder().isWithinBounds(body) && level.noCollision(body);
	}

	static Vec3 nearby(Level level, BlockPos feet, int radius, int rise) {
		if (safe(level, feet)) return Vec3.atBottomCenterOf(feet);
		for (int y = 1; y <= rise; y++) {
			if (safe(level, feet.above(y))) return Vec3.atBottomCenterOf(feet.above(y));
		}
		for (var pos : BlockPos.withinManhattan(feet, radius, rise, radius)) {
			if (pos.getY() >= feet.getY() - 2 && safe(level, pos)) return Vec3.atBottomCenterOf(pos);
		}
		return null;
	}
}
