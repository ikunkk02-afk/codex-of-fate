package shouyun.codex.of.fate;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Frozen cast geometry shared by immediate mob hits and incremental terrain sampling. */
final class RiftStroke {
	private record Sector(Vec3 start, Vec3 tangent, double radians, Vec3 normal) {
		Vec3 direction(double fraction) {
			double angle = radians * fraction;
			return start.scale(Math.cos(angle)).add(tangent.scale(Math.sin(angle)));
		}
	}

	final Vec3 eye;
	final RiftRange range;
	private final Vec3 look;
	private final float yaw;
	private final EarthRift.Swipe swipe;
	private final List<Sector> sectors = new ArrayList<>();
	private final double densityLimit;
	private int half = 2, sector, index;
	private final LongLinkedOpenHashSet seen = new LongLinkedOpenHashSet();
	// At radius d all samples lie within [d, d + 4]. Six blocks of travel
	// exceed the widest offset plus a voxel diagonal, so older keys can expire.
	private final int[] layers = new int[12];

	RiftStroke(Vec3 eye, Vec3 look, float yaw, EarthRift.Swipe swipe) {
		this.eye = eye;
		this.look = look;
		this.yaw = yaw;
		this.swipe = swipe;
		range = swipe.range();
		Vec3 forward = look.normalize();
		double angle = Math.toRadians(yaw);
		Vec3 right = new Vec3(-Math.cos(angle), 0, -Math.sin(angle));
		Vec3 up = right.cross(forward).normalize();
		Vec3 previous = forward;
		double total = 0;
		for (var point : swipe.points()) {
			Vec3 next = forward.add(right.scale(point.x() * swipe.tangent()))
					.add(up.scale(point.y() * swipe.tangent())).normalize();
			double dot = previous.dot(next);
			Vec3 tangent = next.subtract(previous.scale(dot));
			double radians = Math.atan2(tangent.length(), dot);
			if (radians > 1e-6) {
				sectors.add(new Sector(previous, tangent.normalize(), radians, previous.cross(tangent).normalize()));
				total += radians;
				previous = next;
			}
		}
		densityLimit = 3072 / total;
	}

	private int steps(Sector s, int half) {
		return (int)Math.ceil(s.radians * Math.min(half, densityLimit));
	}

	private int width(int half) {
		return Math.min(range.halfWidth() * 2, Math.max(0, half - 4));
	}

	// Apply the width perpendicular to the arc before rounding to a block.
	private boolean sample(Sector s, double fraction, int half, int width, BlockPos.MutableBlockPos pos,
			Predicate<BlockPos> visit) {
		Vec3 dir = s.direction(fraction);
		double d = half * .5;
		double x = eye.x + dir.x * d, y = eye.y + dir.y * d, z = eye.z + dir.z * d;
		for (int n = -width; n <= width; n++) {
			double offset = n * .5;
			pos.set(x + s.normal.x * offset, y + s.normal.y * offset, z + s.normal.z * offset);
			if (visit.test(pos)) return true;
		}
		return false;
	}

	boolean finished() { return sectors.isEmpty() || half > range.distance() * 2; }

	// Finish the current width even at the budget boundary. Charge duplicates too.
	int advance(int budget, int maxHalf, Consumer<BlockPos> sample) {
		int used = 0;
		var pos = new BlockPos.MutableBlockPos();
		Predicate<BlockPos> emit = p -> {
			if (seen.add(p.asLong())) {
				layers[half % layers.length]++;
				sample.accept(p);
			}
			return false;
		};
		while (used < budget && half <= maxHalf && !finished()) {
			var s = sectors.get(sector);
			int steps = steps(s, half), width = width(half);
			while (index <= steps && used < budget) {
				sample(s, index++ / (double)steps, half, width, pos, emit);
				used += 2 * width + 1;
			}
			if (index <= steps) break;
			index = 1; // Adjacent sectors share the endpoint.
			if (++sector == sectors.size()) {
				sector = index = 0;
				int expired = ++half % layers.length;
				for (int j = 0; j < layers[expired]; j++) seen.removeFirstLong();
				layers[expired] = 0;
			}
		}
		return used;
	}

	BlockPos hit(AABB box, Predicate<BlockPos> allowed) {
		// Match the original voxel test, including every touched air cell. Project
		// their enclosing sphere onto each arc, then verify with the exact sampler.
		var cells = new AABB(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
				Mth.ceil(box.maxX), Mth.ceil(box.maxY), Mth.ceil(box.maxZ));
		Vec3 center = cells.getCenter().subtract(eye);
		double r = cells.getCenter().distanceTo(new Vec3(cells.minX, cells.minY, cells.minZ)) + .0001;
		var pos = new BlockPos.MutableBlockPos();
		Predicate<BlockPos> match = p -> cells.contains(p.getX(), p.getY(), p.getZ()) && allowed.test(p);
		for (int k = 0; k < sectors.size(); k++) {
			var s = sectors.get(k);
			if (Math.abs(center.dot(s.normal)) > r + range.halfWidth()) continue;
			double x = center.dot(s.start), y = center.dot(s.tangent);
			double distance = Math.hypot(x, y), from = 0, to = 1;
			if (distance > r && s.tangent.lengthSqr() > 0) {
				double angle = Math.atan2(y, x), span = Math.asin(r / distance);
				if (angle < -Math.PI / 2) angle += 2 * Math.PI;
				from = Math.max(0, (angle - span) / s.radians);
				to = Math.min(1, (angle + span) / s.radians);
				if (from > to) continue;
			}
			int end = Math.min(range.distance() * 2, Mth.floor((distance + r) * 2));
			for (int h = Math.max(2, Mth.ceil((distance - r) * 2)); h <= end; h++) {
				int steps = steps(s, h), width = width(h);
				for (int i = Math.max(k == 0 ? 0 : 1, Mth.ceil(from * steps)); i <= to * steps; i++)
					if (sample(s, i / (double)steps, h, width, pos, match)) return pos.immutable();
			}
		}
		return null;
	}

	EarthRift.Split splitFor(Mob mob) {
		Vec3 ray = mob.getBoundingBox().getCenter().subtract(eye).normalize();
		double best = -Double.MAX_VALUE;
		EarthRift.Split split = null;
		for (Sector s : sectors) {
			double angle = Math.atan2(ray.dot(s.tangent), ray.dot(s.start));
			Vec3 dir = s.direction(Math.clamp(angle / s.radians, 0, 1));
			double score = ray.dot(dir);
			if (score > best) {
				best = score;
				split = new EarthRift.Split(mob.getId(), s.normal, s.normal.cross(dir).normalize());
			}
		}
		return split;
	}

	CompoundTag save() {
		var tag = new CompoundTag();
		tag.putDouble("x", eye.x);
		tag.putDouble("y", eye.y);
		tag.putDouble("z", eye.z);
		tag.putDouble("dx", look.x);
		tag.putDouble("dy", look.y);
		tag.putDouble("dz", look.z);
		tag.putFloat("yaw", yaw);
		tag.putFloat("tangent", swipe.tangent());
		tag.putInt("distance", range.distance());
		tag.putInt("halfWidth", range.halfWidth());
		var path = new ListTag();
		for (var p : swipe.points()) {
			path.add(FloatTag.valueOf(p.x()));
			path.add(FloatTag.valueOf(p.y()));
		}
		tag.put("path", path);
		tag.putInt("half", half);
		tag.putInt("sector", sector);
		tag.putInt("index", index);
		tag.putIntArray("layers", layers.clone());
		tag.putLongArray("seen", seen.toLongArray());
		return tag;
	}

	static RiftStroke load(CompoundTag tag) {
		var eye = new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
		var look = new Vec3(tag.getDouble("dx"), tag.getDouble("dy"), tag.getDouble("dz"));
		var range = new RiftRange(tag.getInt("distance"), tag.getInt("halfWidth"));
		var path = tag.getList("path", Tag.TAG_FLOAT);
		var points = new ArrayList<EarthRift.Point>();
		for (int i = 0; i + 1 < path.size(); i += 2)
			points.add(new EarthRift.Point(path.getFloat(i), path.getFloat(i + 1)));
		var swipe = new EarthRift.Swipe(points, tag.getFloat("tangent"), range);
		var stroke = new RiftStroke(eye, look, tag.getFloat("yaw"), swipe);
		stroke.half = tag.getInt("half");
		stroke.sector = tag.getInt("sector");
		stroke.index = tag.getInt("index");
		System.arraycopy(tag.getIntArray("layers"), 0, stroke.layers, 0, stroke.layers.length);
		for (long key : tag.getLongArray("seen")) stroke.seen.add(key);
		return stroke;
	}
}
