package shouyun.codex.of.fate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class RiftChecks {
	public static void main(String[] args) {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		StrokeChecks.run();
		MeteorChecks.run();
		checkRiteTimeline();
		var book = new ItemStack(Items.BOOK);
		check(Spell.current(book) == Spell.JUDGMENT, "new book");
		check(Spell.WHEEL.size() == Spell.values().length && Spell.WHEEL.containsAll(List.of(Spell.values())), "wheel coverage");
		checkSeverance();
		checkWheelSelection(book);
		checkTravel();
		checkWake();
		check(new RiftRange(999, 99).equals(new RiftRange(256, 4)), "oversized swipe");
		check(new RiftRange(-1, -2).equals(new RiftRange(1, 0)), "negative swipe");
		check(RiftRange.DEFAULT.width() == 3 && RiftRange.DEFAULT.distance() == 32, "default cut");
		check(!RiftSnapshot.canCut(Blocks.CHEST.defaultBlockState()), "container protection");
		check(!RiftSnapshot.canCut(Blocks.AIR.defaultBlockState()), "ignore air");
		checkRestoration();
		checkLargeWave();
	}

	private static void checkSeverance() {
		check(Severance.inRange(Vec3.ZERO, new Vec3(14,0,0)), "radius included");
		check(!Severance.inRange(Vec3.ZERO, new Vec3(14,.1,0)), "vertical offset counts");
		check(!Severance.inRange(Vec3.ZERO, new Vec3(10,0,10)), "exclude corners of search box");
		check(!Severance.exposed(5,20) && !Severance.exposed(0,20) && Severance.exposed(Math.nextDown(5f),20),
				"strict quarter health threshold");
		check(Severance.exposed(24,100) && !Severance.exposed(26,100), "threshold relative to max health");
		int hits = 0, paid = 0, health = 500;
		int[] pattern = {0, 5, 0, 5, 0, 5, 0, 10, 0, 0};
		for (int t = 0; t < 200; t++) {
			if (t % Severance.INTERVAL == 0) paid += Spell.SEVERANCE.cost;
			int damage = Severance.damage(t);
			check(damage == pattern[t % 10] * (t < 10 ? 2 : t < 20 ? 3 : 5) / 5, "flurry cadence and ramp");
			if (damage > 0) {
				check(Severance.beat(t) == hits % 16, "blade order");
				hits++;
				health -= damage;
			}
			if (t < 161) check(!Severance.exposed(health,500), "no early execution");
			if (t == 157) check(health == 125, "warden at exactly one quarter");
			if (t == 161) check(health == 120 && Severance.exposed(health,500), "next cut executes warden");
		}
		check(hits == 80 && paid == Mana.MAX, "full mana duration independent of hit count");
		var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),
				net.minecraft.core.RegistryAccess.EMPTY);
		try {
			for (boolean owner : new boolean[]{false, true}) {
				for (int beat = 0; beat < 16; beat++) {
					var packet = new Severance(new Vec3(24,8,-23), beat, owner,
							List.of(new Severance.Mark(1234, true), new Severance.Mark(455,false)));
					check(packet.heavy() == (beat % 4 == 3), "fourth cut is accented");
					Severance.CODEC.encode(buf, packet);
					check(packet.equals(Severance.CODEC.decode(buf)) && !buf.isReadable(), "caster flag and blade direction");
				}
			}
		} finally {
			buf.release();
		}
	}

	private static void checkWheelSelection(ItemStack book) {
		CustomData.update(DataComponents.CUSTOM_DATA, book, tag -> tag.putString("owner", "test"));
		var other = book.copy();
		for (Spell from : Spell.values()) {
			check(from.cost > 0 && from.cost <= Mana.MAX, "unreachable spell cost");
			for (Spell to : Spell.values()) {
				from.select(book);
				to.select(book);
				check(Spell.current(book.copy()) == to, "direct spell change: " + from + " to " + to);
				var data = book.get(DataComponents.CUSTOM_DATA).copyTag();
				check(data.contains("codex-of-fate:rift") == (to == Spell.RIFT), "stale rift selection");
				check(data.contains("codex-of-fate:restore") == (to == Spell.RESTORE), "stale restore selection");
				check(data.contains("codex-of-fate:meteor") == (to == Spell.METEOR), "stale meteor selection");
				check(data.contains("codex-of-fate:severance") == (to == Spell.SEVERANCE), "stale deathmark selection");
				check(data.contains("codex-of-fate:shadow") == (to == Spell.SHADOW), "stale shadow selection");
				check(data.contains("codex-of-fate:passage") == (to == Spell.PASSAGE), "stale passage selection");
				check(data.getString("owner").equals("test"), "preserve unrelated data");
				check(Spell.current(other) == Spell.JUDGMENT, "selection leaked to another book");
			}
		}
	}

	private static void checkWake() {
		var ink = new ShadowWake();
		Vec3 feet = new Vec3(-30, 70, -4);
		ink.tick(feet, 179, 0);
		ink.tick(feet, -179, 0);
		check(Math.abs(ink.flow(1).turn()) < 2, "no spin crossing the yaw seam");
		ink.tick(feet, -107, 30);
		check(ink.flow(1).turn() > 35 && ink.flow(1).pitchLag() > 12, "stationary turn and pitch carry inertia");
		boolean rebound = false;
		for (int i=0; i<30; i++) {
			ink.tick(feet, -107, 30);
			rebound |= ink.flow(1).turn() < -1;
		}
		check(rebound && Math.abs(ink.flow(1).turn()) < .05, "damped recovery after turning");
		feet = feet.add(40,0,10);
		ink.tick(feet,0,0);
		for (int i=0; i<36; i++) {
			feet = feet.add(0,0,.47);
			ink.tick(feet,0,0);
		}
		var tail = ink.node(0,ShadowWake.LINKS,1);
		check(feet.z-tail.z > 3.4 && ink.flow(1).displacement().z < -.18, "wake stretches against movement");
		ink.tick(feet,0,0);
		check(ink.node(0,ShadowWake.LINKS,0).equals(tail) && ink.node(0,ShadowWake.LINKS,1).z > tail.z,
				"momentum carries the tip after stopping");
		for (int i=0; i<28; i++) ink.tick(feet,0,0);
		check(ink.flow(1).displacement().length() < .01 && feet.z-ink.node(0,ShadowWake.LINKS,1).z < 2,
				"ink returns to the caster");
		for (int i=0; i<60; i++) {
			feet = feet.add(i%2==0 ? .5 : -.5,i%7==0 ? 1 : 0,.15);
			ink.tick(feet, 55*i, i%3==0 ? -80 : 65);
			for (int line=0; line<ShadowWake.STRANDS; line++) {
				for (int j=1; j<=ShadowWake.LINKS; j++)
					check(ink.node(line,j,.375f).distanceTo(ink.node(line,j-1,.375f)) <= .311,
							"bounded strand length during fast turns on steps");
			}
		}
		feet = feet.add(800,50,-700);
		ink.tick(feet,30,0);
		check(ink.node(0,ShadowWake.LINKS,0).distanceTo(feet) < 2 && ink.flow(1).speed().lengthSqr()==0,
				"reset wake on teleport");
	}

	private static void checkTravel() {
		check(Spell.SHADOW.movement() && Spell.PASSAGE.movement() && !Spell.RIFT.movement(), "V only on movement spells");
		check(Shadow.DURATION == 200 && Shadow.HOLD == 8, "shadow lasts ten seconds after hold");
		check(Passage.SCALE == 8 && Passage.HANDS < Passage.WINDOW && Passage.RIP < Passage.HANDS, "door timing");
		check(TearTimeline.grip(9) == 1 && TearTimeline.reach(9) == 1 && TearTimeline.aperture(9) == 0, "catch the seam");
		int snap = TearTimeline.SNAP;
		check(Passage.WINDOW - Passage.RIP == 210, "full free-entry window after tear");
		float cut = TearTimeline.CUT;
		check(TearTimeline.aperture(cut) > .8f && TearTimeline.aperture(cut) < .9f &&
				TearTimeline.grip(cut) > .75f && TearTimeline.split(cut) < 1, "cut just before releasing the seam");
		check(TearTimeline.kick(snap-1) == 0 && TearTimeline.kick(snap) == 1 &&
				TearTimeline.kick(cut) > .5f && TearTimeline.kick(Passage.RIP+4) == 0, "one impulse spanning the cut");
		check(TearTimeline.strain(snap-7) > TearTimeline.strain(snap-2) && TearTimeline.split(snap-2) == 0, "resistance before break");
		check(TearTimeline.aperture(snap+3) > 1 && TearTimeline.split(Passage.RIP) == 1, "snap and overshoot");
		check(TearTimeline.spread(9) > .4 && TearTimeline.spread(snap-7) < 0 &&
				TearTimeline.spread(snap+3) < -1, "catch, pull against resistance and throw both arms apart");
		check(TearTimeline.reach(Passage.HANDS) == 0 && TearTimeline.aperture(Passage.HANDS) == 1, "portal settles");
		var home = new Vec3(7, 70, -30);
		var far = home.add(-60, 10, 35);
		var enter = new Passage(home, far, Passage.Phase.ENTER, 0);
		var exit = new Passage(home, far, Passage.Phase.EXIT, 0);
		var walk = new Passage(home, far, Passage.Phase.WALK, 0);
		var arrive = new Passage(home, far, Passage.Phase.ARRIVE, 0);
		check(Threshold.sample(exit, Passage.RIP-.25f) == null, "complete both grips before crossing");
		check(Threshold.sample(enter, 12).turn() == 1 && Threshold.sample(enter, 12).stride() > .8f
				&& Threshold.sample(enter, 22).stride() < 0, "shoulder first, then trailing leg");
		for (int frames : new int[]{24, 60, 144}) {
			int closeFlash = 0, wideFlash = 0;
			float lastPull = 0;
			for (int frame=0; frame*20 < frames*Passage.HANDS; frame++) {
				float t = 20f*frame/frames;
				float pull = TearTimeline.pullback(t);
				check(pull >= lastPull && pull <= 1 && (t >= cut || pull == 0), "no pullback before the late cut");
				if (t >= snap && t < cut) closeFlash++;
				if (t >= cut && t < snap+2.21f) wideFlash++;
				lastPull = pull;
			}
			check(closeFlash > 0 && wideFlash > 0 && lastPull == 1, "both impact poses survive retiming");
			float lastIn = 0, lastOut = 0;
			for (int frame = 0; frame*20 < frames*Passage.EMERGE; frame++) {
				float age = frame*20f/frames;
				var a = Threshold.sample(enter, age);
				var b = Threshold.sample(exit, age + Passage.RIP);
				var c = Threshold.sample(arrive, age);
				check(Math.abs(a.advance()-b.advance()) < .00001 && Math.abs(a.turn()-b.turn()) < .00001,
						"same side step at both doors");
				check(c.equals(Threshold.sample(walk, age)), "same emergence at both destinations");
				check(a.advance() >= lastIn && c.advance() >= lastOut && a.advance() <= 1 && c.advance() <= 1,
						"no foot reversal");
				lastIn = a.advance();
				lastOut = c.advance();
			}
			check(lastIn == 1 && lastOut == 1, "reach both marks");
		}
		check(Threshold.sample(arrive, Passage.EMERGE-4).weight() == 0
				&& Threshold.sample(walk, Passage.EMERGE) == null, "release pose before returning control");
		check(Wayfinder.hazard(Blocks.LAVA.defaultBlockState()) && Wayfinder.hazard(Blocks.CAMPFIRE.defaultBlockState())
				&& Wayfinder.hazard(Blocks.POWDER_SNOW.defaultBlockState()) && Wayfinder.hazard(Blocks.MAGMA_BLOCK.defaultBlockState())
				&& !Wayfinder.hazard(Blocks.GRASS_BLOCK.defaultBlockState()), "landing hazards");
		var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),
				net.minecraft.core.RegistryAccess.EMPTY);
		try {
			for (var action : TravelCast.Action.values()) {
				var packet = new TravelCast(action, 40);
				TravelCast.CODEC.encode(buf, packet);
				check(packet.equals(TravelCast.CODEC.decode(buf)) && !buf.isReadable(), "travel key codec");
			}
			for (var phase : Passage.Phase.values()) {
				var from = new Vec3(-123.75, 73, -42.25);
				var route = new Passage(from, from.add(96, 87, -128), phase, 4_000_000_000L);
				var end = route.start().add(route.direction().scale(route.length()));
				check(Math.abs(route.length() - 20) < 1e-7, "fold ignores vertical separation");
				check(Math.abs(end.x * 8 - route.landing().x) < 1e-7
						&& Math.abs(end.z * 8 - route.landing().z) < 1e-7, "negative coordinates at eight to one");
				check(Math.abs(route.progress(end) - route.length()) < 1e-7 && Math.abs(route.lateral(end)) < 1e-7,
						"diagonal arrival");
				check(route.direction().dot(Vec3.directionFromRotation(0, route.yaw()).normalize()) > .99999, "face exit");
				var saved = Passage.SAVE.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, route).getOrThrow();
				check(route.equals(Passage.SAVE.parse(net.minecraft.nbt.NbtOps.INSTANCE, saved).getOrThrow()), "route survives logout");
				Passage.WIRE.encode(buf, route);
				check(route.equals(Passage.WIRE.decode(buf)) && !buf.isReadable(), "synced passage");
			}
		} finally {
			buf.release();
		}
	}

	private static void checkRestoration() {
		var log = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
		var air = Blocks.AIR.defaultBlockState();
		var gold = Blocks.GOLD_BLOCK.defaultBlockState();
		var gap = new BlockPos(-32, -5, 17);
		var rebuilt = gap.above();
		var replaced = gap.east(4);
		var unloaded = gap.west(4);
		var blocked = gap.north(4);
		var distant = gap.east(80);
		var snapshot = new RiftSnapshot();
		snapshot.record(gap, log);
		snapshot.record(rebuilt, log);
		snapshot.record(replaced, log);
		snapshot.record(unloaded, log);
		snapshot.record(blocked, log);
		snapshot.record(distant, Blocks.DIRT.defaultBlockState());
		checkOwnership(snapshot);
		var world = new HashMap<>(Map.of(gap, air, rebuilt, gold, replaced, air, unloaded, air, blocked, air));
		var loaded = RiftSnapshot.load(snapshot.save());
		var wave = new RiftWave(loaded, gap.getCenter(), world::get);
		int first = -1;
		for (int tick = 0; tick < 200 && !wave.finished(); tick++) {
			var batch = wave.advance(world::get, (p, s) -> !p.equals(blocked) && world.put(p, s) != null);
			for (var cell : batch) {
				if (cell.pos().equals(gap)) {
					first = tick;
					var saved = RiftSnapshot.load(loaded.save());
					check(restore(saved, new HashMap<>(world)) == 4, "save includes flying and queued blocks");
				} else {
					check(first >= 0 && tick > first, "near blocks leave first");
					if (cell.pos().equals(replaced)) world.put(replaced, gold);
					if (cell.pos().equals(unloaded)) world.remove(unloaded);
				}
			}
			check(world.get(gap).isAir() == (first < 0 || tick - first < ReturningBlocks.FLIGHT_TICKS),
					"terrain changes only on landing");
		}
		check(wave.finished() && wave.restored() == 1, "restore count");
		check(world.get(gap) == log, "log orientation after reload");
		check(world.get(rebuilt) == gold && world.get(replaced) == gold, "protect builds before and during flight");
		world.replaceAll((pos, state) -> air);
		world.put(unloaded, air);
		world.put(distant, air);
		check(restore(loaded, world) == 3 && loaded.isEmpty(), "retry only unloaded and failed writes");
		check(world.get(unloaded) == log && world.get(blocked) == log && world.get(distant).is(Blocks.DIRT),
				"retry original states");
	}

	private static int restore(RiftSnapshot snapshot, Map<BlockPos, BlockState> world) {
		var wave = new RiftWave(snapshot, BlockPos.ZERO.getCenter(), world::get);
		for (int i = 0; i < 200 && !wave.finished(); i++)
			wave.advance(world::get, (p, s) -> world.put(p, s) != null);
		check(wave.finished(), "wave completes");
		return wave.restored();
	}

	private static void checkLargeWave() {
		var snapshot = new RiftSnapshot();
		int count = 0;
		for (var pos : BlockPos.betweenClosed(0, 0, 0, 35, 35, 35)) {
			snapshot.record(pos, Blocks.STONE.defaultBlockState());
			count++;
		}
		var air = Blocks.AIR.defaultBlockState();
		var wave = new RiftWave(snapshot, BlockPos.ZERO.getCenter(), p -> air);
		var arrivals = new HashMap<BlockPos, Integer>();
		for (int tick = 0; tick < 300 && !wave.finished(); tick++) {
			int now = tick;
			var batch = wave.advance(p -> air, (p, s) -> arrivals.remove(p) == now);
			check(batch.size() <= ReturningBlocks.MAX_CELLS, "bounded return packet");
			for (var cell : batch) arrivals.put(cell.pos(), tick + ReturningBlocks.FLIGHT_TICKS);
		}
		check(wave.finished() && wave.restored() == count && snapshot.isEmpty(), "full flight for every batch");
	}

	private static void checkOwnership(RiftSnapshot snapshot) {
		var saved = new CompoundTag();
		long legacy = new BlockPos(0, 7, 0).asLong();
		saved.putLongArray("columns", new long[]{legacy, 50});
		var histories = new ListTag();
		for (int i = 1; i <= 2; i++) {
			var entry = new CompoundTag();
			entry.putUUID("caster", new UUID(0, i));
			entry.put("blocks", snapshot.save());
			var swipe = new EarthRift.Swipe(List.of(new EarthRift.Point(0, 0), new EarthRift.Point(.6f, 0)),
					.77f, RiftRange.DEFAULT);
			entry.put("stroke", new RiftStroke(BlockPos.ZERO.getCenter(), new Vec3(0, 0, 1), 0, swipe).save());
			entry.putLongArray("slices", new long[]{new BlockPos(i, 64, 0).asLong(), 123});
			histories.add(entry);
		}
		var waiting = new CompoundTag();
		waiting.putUUID("caster", new UUID(0, 1));
		waiting.putLongArray("slices", new long[]{new BlockPos(300, 180, 0).asLong(), 190});
		histories.add(waiting);
		saved.put("history", histories);
		var roundTrip = EarthRift.load(saved, null).save(new CompoundTag(), null);
		check(roundTrip.getList("history", Tag.TAG_COMPOUND).size() == 3, "unloaded stroke preserves prior undo");
		var rifts = EarthRift.load(roundTrip, null);
		check(rifts.beginRestore(new UUID(0, 3)) == null, "unrelated caster");
		check(!rifts.beginRestore(new UUID(0, 1)).isEmpty(), "restore after world reload");
		var after = rifts.save(new CompoundTag(), null);
		check(after.getLongArray("columns")[0] == legacy, "retain legacy pending cuts");
		var remaining = after.getList("history", Tag.TAG_COMPOUND);
		check(remaining.size() == 2, "keep both snapshots until applied");
		for (int i = 0; i < remaining.size(); i++) {
			var entry = remaining.getCompound(i);
			long[] cuts = entry.getLongArray("slices");
			check(entry.contains("stroke") == entry.getUUID("caster").equals(new UUID(0, 2)), "cancel only own trace");
			if (entry.getUUID("caster").equals(new UUID(0, 1))) check(cuts.length == 0, "cancel own cuts");
			else check(cuts.length == 2 && BlockPos.of(cuts[0]).getX() == 2 && cuts[1] == 123, "keep other cuts");
		}
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}

	private static void checkRiteTimeline() {
		check(WatchersRite.ARRIVAL == 40 * 20, "ritual duration");
		int[][] cues = {{0,0}, {16,12}, {30,22}, {41,32}, {61,42}, {260,154},
				{430,282}, {518,335}, {629,406}, {663,441}, {681,455}, {690,461},
				{737,500}, {746,504}, {800,540}, {830,570}};
		for (var cue : cues) {
			check(RiteTimeline.frame(cue[0]) == cue[1], "missed ritual cue " + cue[1]);
		}
		float last = -1;
		for (int i = 0; i <= (WatchersRite.ARRIVAL + 30) * 12; i++) {
			float t = RiteTimeline.frame(i / 12f);
			check(t > last && t - last <= 1, "animation stutter at subframe " + i);
			last = t;
		}
		check(RiteTimeline.aperture(Math.nextDown((float)RiteTimeline.EYE_OPEN)) == 0, "eye opens early");
		check(RiteTimeline.aperture(RiteTimeline.frame(430)) == 1, "eye must snap open on the hit");
		check(RiteTimeline.aperture(478) == 1 && RiteTimeline.aperture(489) == .5f
				&& RiteTimeline.aperture(500) == 0, "ritual closing motion");
		check(RiteTimeline.frame(WatchersRite.ARRIVAL) == RiteTimeline.BOOK_IN_HAND, "server handoff");
	}
}
