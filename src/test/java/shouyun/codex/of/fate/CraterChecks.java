package shouyun.codex.of.fate;

import java.util.HashMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Deterministic coverage for the destructive footprint without opening an actual world. */
final class CraterChecks {
	static void run() {
		checkRepair();
		int area = 0, bedrock = 0;
		var center = new BlockPos(-67, 68, 39);
		var primary = new CraterCut(center, new Vec3(0,0,1));
		for (int x = -125; x <= 125; x++) for (int z = -125; z <= 125; z++) {
			int d = MeteorCrater.depth(x, z);
			check(d >= 0 && d <= 132, "normalized depth");
			if (x*x + z*z <= 25*25) check(d == 132, "bedrock footprint");
			if (x*x + z*z >= 119*119) check(d == 0, "outer limit");
			if (d == 132) bedrock++;
			if (d > 0) {
				area++;
				check(primary.overlaps(new ChunkPos(center.offset(x,0,z))), "outer rim must be scheduled");
			}
			check(CraterCut.floor(235, -60, d, 0) >= -60, "bedrock retained");
		}
		check(area > 38_000 && area < 40_500, "approximately 224 blocks across");
		check(bedrock == 1961, "25-block radius bedrock platform");
		for (int surface : new int[]{-60, 64, 187, 319}) {
			check(CraterCut.floor(surface, -63, 132, 0) == -63, "bedrock follows terrain");
			check(CraterCut.floor(surface, -63, 0, 0) == surface, "untouched edge");
		}
		check(CraterCut.floor(64, -60, 0, 8) == 56, "satellites are shallow");
		check(CraterCut.floor(-61, -64, 0, 8) == -64, "thin flat worlds keep bedrock");
		for (int angle = 0; angle < 360; angle += 15) {
			var forward = Vec3.directionFromRotation(0, angle);
			var cut = new CraterCut(center, forward);
			check(cut.overlaps(new ChunkPos(center)), "primary crater scheduled");
			for (int i = 1; i <= 4; i++) {
				var site = BlockPos.containing(StarfallPath.site(Vec3.atBottomCenterOf(center), forward, i));
				check(cut.overlaps(new ChunkPos(site)), "satellite chunk scheduled");
				int x = site.getX(), z = site.getZ();
				check(cut.scarDepth(x, z) >= 7 && cut.scarDepth(x + 12, z) == 0, "satellite footprint");
				check(MeteorCrater.depth(x-center.getX(), z-center.getZ()) == 0, "distinct secondary crater");
				for (int dx=-11; dx<=11; dx++) for (int dz=-11; dz<=11; dz++) {
					if (cut.scarDepth(x+dx,z+dz) == 0) continue;
					double r = Math.hypot(x+dx-center.getX(), z+dz-center.getZ());
					check(r < 140 && r < Meteor.MIN_RANGE, "satellite fits world border and caster clearance");
					check(cut.overlaps(new ChunkPos(site.offset(dx,0,dz))), "satellite rim scheduled");
				}
			}
		}
		for (int i = 0; i < 7; i++) {
			double[] angles = {-2.77, -2.01, -1.19, -.37, .22, 1.42, 2.35};
			boolean lit = false;
			for (int step = -25; step <= 25; step++) {
				double a = angles[i] + step * .01;
				lit |= CraterCut.channel((int)Math.round(60 * Math.cos(a)), (int)Math.round(60 * Math.sin(a)));
			}
			check(lit, "lava seam " + i);
		}
	}

	private static void checkRepair() {
		for (int count : new int[] {40, 193, 234}) {
			int previous = -1;
			for (int i=0; i<count; i++) {
				int launch = Rewind.launch(i,count);
				check(launch>=previous && launch>=Rewind.LIFT && launch+Rewind.FLIGHT<=Rewind.LAST,"inward clock");
				if (i>2) check(launch>Rewind.launch(i-3,count),"at most three arrivals per tick");
				previous = launch;
			}
			check(previous+Rewind.FLIGHT==Rewind.LAST,"last arrival marks seal");
		}
		var center = new BlockPos(-277,81,-3);
		var pos = new ChunkPos(center);
		var snapshot = new CraterSnapshot(center,400);
		var patch = snapshot.new Patch();
		var air = Blocks.AIR.defaultBlockState();
		var stone = Blocks.STONE.defaultBlockState();
		var wood = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
		var lava = Blocks.LAVA.defaultBlockState();
		var cave = Blocks.CAVE_AIR.defaultBlockState();
		var sample = new CraterSnapshot(center,402);
		var sheet = sample.new Patch();
		for (int x=0; x<16; x++) for (int z=0; z<16; z++) {
			var top = new BlockPos(pos.getMinBlockX()+x,64,pos.getMinBlockZ()+z);
			sheet.record(top,wood,air);
			sheet.record(top.below(),stone,air);
		}
		sheet.commit(pos);
		var pieces = sample.surface(pos,0x11);
		check(pieces.size()==64 && sample.surface(pos).size()==16,"bounded surface packet");
		check(pieces.stream().allMatch(cell -> cell.pos().getY()==64 && cell.state()==wood),"only exposed samples");
		check(!CraterSnapshot.requiresClearance(Blocks.SHORT_GRASS.defaultBlockState())
				&& !CraterSnapshot.requiresClearance(Blocks.TALL_GRASS.defaultBlockState()),"grazing mobs do not block grass");
		var snow = Blocks.SNOW.defaultBlockState();
		check(!CraterSnapshot.requiresClearance(snow)
				&& CraterSnapshot.requiresClearance(snow.setValue(SnowLayerBlock.LAYERS,2))
				&& CraterSnapshot.requiresClearance(Blocks.POWDER_SNOW.defaultBlockState()),"only thin snow can share a cell");
		for (var half : DoubleBlockHalf.values()) {
			var sunflower = Blocks.SUNFLOWER.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,half);
			check(!CraterSnapshot.requiresClearance(sunflower),"sunflowers can return around grazing mobs");
		}
		check(CraterSnapshot.requiresClearance(lava) && CraterSnapshot.requiresClearance(stone),"unsafe blocks wait");
		check(!CraterSnapshot.requiresClearance(Blocks.DANDELION.defaultBlockState())
				&& CraterSnapshot.requiresClearance(Blocks.WITHER_ROSE.defaultBlockState()),"only harmless flowers can share a cell");
		var wall = center.offset(1,-132,0);
		var other = wall.below();
		var delayed = center.below(14);
		var later = center.below(28);
		var world = new HashMap<BlockPos,BlockState>();
		patch.record(center,wood,air);
		world.put(center,air);
		for (int y=80; y>=-57; y--) {
			if (y == -5) continue;
			var p = new BlockPos(center.getX(),y,center.getZ());
			patch.record(p,stone,air);
			world.put(p,air);
		}
		patch.record(wall,cave,lava);
		patch.record(other,stone,Blocks.BASALT.defaultBlockState());
		patch.commit(pos);
		world.put(wall,lava);
		world.put(other,Blocks.BASALT.defaultBlockState());
		world.put(later,Blocks.DIAMOND_BLOCK.defaultBlockState());
		check(snapshot.save().getList("chunks",Tag.TAG_COMPOUND).getCompound(0).getIntArray("runs").length==20,
				"five vertical runs, natural gaps stay open");
		var data = new CraterHistory();
		var owner = UUID.randomUUID();
		var neighbor = UUID.randomUUID();
		data.record(owner,snapshot);
		data.record(owner,snapshot);
		data.record(neighbor,snapshot);
		var reloaded = CraterHistory.load(data.save(new CompoundTag(),null),null);
		check(reloaded.latest(UUID.randomUUID()) == null && reloaded.latest(owner).time==400,"caster and clock");
		var undo = reloaded.latest(owner);
		check(undo.contains(new net.minecraft.world.phys.AABB(center.below(20))),"do not entomb a player");
		check(!undo.contains(new net.minecraft.world.phys.AABB(center.above())),"safe above the old roof");
		var landing = undo.footing(pos,new net.minecraft.world.phys.AABB(center.below(20)));
		check(landing.pos().equals(center) && landing.original()==wood && landing.impact()==air,"top of returning column");
		check(undo.footing(pos,new net.minecraft.world.phys.AABB(center.above()))==null,"leave unobstructed mobs alone");
		undo.restore(pos,(p,before,after) -> {
			check(world.containsKey(p),"no writes outside recorded edits");
			if (p.equals(delayed)) return false;
			if (CraterSnapshot.replaceable(world.get(p),after)) world.put(p.immutable(),before);
			return true;
		});
		check(world.get(center)==wood && world.get(wall)==cave && world.get(other)==stone,"state and lava rollback");
		check(world.get(later).is(Blocks.DIAMOND_BLOCK) && world.get(delayed)==air,"keep new builds and defer collisions");
		check(!undo.isEmpty() && !reloaded.latest(neighbor).isEmpty(),"pending cells and independent owners");
		var retry = CraterSnapshot.load(undo.save());
		retry.restore(pos,(p,before,after) -> {
			check(p.equals(delayed) && before==stone && after==air,"only retry deferred blocks");
			return true;
		});
		check(retry.isEmpty(),"undo can be consumed");
		check(!CraterSnapshot.replaceable(Blocks.CHEST.defaultBlockState(),air),"protected container");
		for (int i=1; i<=3; i++) {
			var next = new CraterSnapshot(center,400+i);
			var single = next.new Patch();
			single.record(center,wood,air);
			single.commit(pos);
			data.record(owner,next);
		}
		var entries = data.save(new CompoundTag(),null).getList("impacts",Tag.TAG_COMPOUND);
		check(entries.size()==4 && data.latest(owner).time==403 && data.latest(neighbor).time==400,
				"three impact records per caster");
		for (var tag : entries) {
			var entry = (CompoundTag)tag;
			check(!entry.getUUID("owner").equals(owner) || entry.getLong("time")>400,"oldest crater evicted");
		}
	}

	private static void check(boolean value, String message) {
		if (!value) throw new AssertionError(message);
	}
}
