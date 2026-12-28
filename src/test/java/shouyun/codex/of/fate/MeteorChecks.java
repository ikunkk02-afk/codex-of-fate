package shouyun.codex.of.fate;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

final class MeteorChecks {
	static void run() {
		check(Meteor.CAST == 120 && Meteor.IMPACT - Meteor.CAST == 120 && Meteor.END == 480,
				"meteor timeline drifted");
		check(Meteor.COOLDOWN == 180 * 20 && Spell.METEOR.cost == Mana.MAX, "meteor cost and cooldown");
		check(StarfallPath.radius(0) == 48, "96-block main meteor");
		checkAim();
		checkPackets();
		checkBlast();
		CraterChecks.run();
	}

	private static void checkAim() {
		var eye = new Vec3(.5, 65.62, .5);
		Meteor.Ground flat = (x,z) -> 64;
		var forward = new Vec3(0, 0, 1);
		var down = new Vec3(0, -1, 0);
		check(new Vec3(.5, 64, 156.5).equals(Meteor.aim(eye, down, 0, flat)), "near aim keeps caster safe");
		check(new Vec3(.5, 64, 210.5).equals(Meteor.aim(eye, forward, 0, flat)), "empty sky fallback");
		check(new Vec3(-209.5, 64, .5).equals(Meteor.aim(eye, down.reverse(), 90, flat)), "zenith uses yaw");
		Vec3 aim = Meteor.aim(eye, new Vec3(0,-.009,1).normalize(), 0, flat);
		check(aim.z >= 180 && aim.z <= 181.5, "ray crosses horizontal ground inside annulus");
		check(Meteor.aim(eye, forward, 0, (x,z) -> 120) == null, "underground target");
		check(Meteor.aim(eye, forward, 0, (x,z) -> Integer.MIN_VALUE) == null, "unloaded caster");
		check(new Vec3(.5, 64, 210.5).equals(Meteor.aim(eye, forward, 0,
				(x,z) -> z >= 40 ? Integer.MIN_VALUE : 64)), "unseen ground awaits server survey");
	}

	private static void checkPackets() {
		var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
		try {
			for (int phase = Meteor.START; phase <= Meteor.HIT; phase++) {
				var event = new Meteor(513, new Vec3(-2024.5, -42, 91.5), 7_000_000_000L, phase,
						Vec3.directionFromRotation(0, -23), java.util.List.of(65, 64, 75, 67, 62, 73), phase != 0);
				for (int i=0; i<7; i++) {
					Vec3 p = StarfallPath.position(event.target(), event.forward(), event.sites(), i, StarfallPath.hit(i));
					check(p.subtract(event.sites()[i]).horizontalDistance() < .001, "trajectory and crater must agree");
					double altitude = p.y-event.sites()[i].y;
					check(altitude >= .9*StarfallPath.radius(i) && altitude <= StarfallPath.radius(i),
							"contact at the lower surface of each meteor");
					check(StarfallPath.hit(i) > Meteor.CAST && StarfallPath.hit(i) < Meteor.END, "contact clock");
				}
				Meteor.CODEC.encode(buffer, event);
				check(Meteor.CODEC.decode(buffer).equals(event) && !buffer.isReadable(), "meteor network phase " + phase);
			}
		} finally {
			buffer.release();
		}
	}

	private static void checkBlast() {
		check(Meteor.CORE == 56 && Meteor.SHOCK == 136 && Meteor.SHOCK < Meteor.MIN_RANGE,
				"expanded blast stays clear of caster");
		double radius = Meteor.shockRadius(-1);
		for (int tick = 1; tick <= Meteor.WAVE_TICKS; tick++) {
			double next = Meteor.shockRadius(tick);
			check(next > radius && next <= Meteor.SHOCK, "shock front must advance");
			radius = next;
		}
		check(radius == Meteor.SHOCK && Meteor.shockRadius(100) == radius, "shock boundary");
		check(MeteorBlast.damage(0) == 100 && MeteorBlast.damage(Meteor.CORE) == 36
				&& MeteorBlast.damage(Meteor.SHOCK) == 4 && MeteorBlast.damage(Meteor.SHOCK+.001) == 0, "blast falloff");
	}

	private static void check(boolean value, String message) {
		if (!value) throw new AssertionError(message);
	}
}
