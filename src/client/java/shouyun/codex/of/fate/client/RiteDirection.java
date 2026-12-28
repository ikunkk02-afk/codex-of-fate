package shouyun.codex.of.fate.client;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** Blocking in altar coordinates. Cuts share a sound cue or a subject, never a camera tween. */
final class RiteDirection {
	private RiteDirection() {}

	// Contacts are animation coordinates on RiteTimeline. Keep lens and rail cuts on the same frame.
	private static final int STORM=42, SOULS=78, BREACH=154, HOST=185, ASCENT=228,
			LIFT=297, HEART=331, DRAIN=363, FUSION=414, BIND=442, PAGES=478;

	record Rig(Vec3 lens,Vec3 focus) {}

	private static double arc(float a,float b,float t) {
		// Carry some velocity through an edit, easing off at the end of the rail.
		return .63*ease(a,b,t)+.37*Math.clamp((t-a)/(b-a),0,1);
	}

	static float fov(float t) {
		if (t<STORM) return 45+12*ease(11,41,t);
		if (t<SOULS) return 64-5*ease(STORM,SOULS,t);
		if (t<BREACH) return 49+11*ease(111,153,t);
		if (t<HOST) return 54;
		if (t<ASCENT) return 61;
		if (t<LIFT) return 66-23*ease(251,281,t)+3*ease(282,297,t);
		if (t<HEART) return 68-5*ease(LIFT,HEART,t);
		if (t<DRAIN) return 40+6*ease(342,363,t);
		if (t<FUSION) return 67-3*ease(389,414,t);
		if (t<BIND) return 52-8*ease(427,441,t);
		if (t<PAGES) return 48;
		return 48+13*ease(506,526,t);
	}

	static boolean showsActor(float t) {
		return t>=STORM && t<SOULS || t>=HOST && t<ASCENT || t>=LIFT && t<518;
	}

	static Rig compose(float t,Vec3 eye,Vec3 feet,RiteScene scene) {
		int side=scene.shoulder;
		if (t<STORM) {
			// Push along the approach before arcing to the opposite side on the thunder.
			double u=arc(6,STORM,t), angle=Mth.lerp(u,scene.approach,side*.52), radius=2.32+2.29*u;
			return new Rig(new Vec3(Math.sin(angle)*radius,1.69-.65*u,-Math.cos(angle)*radius),
					new Vec3(0,1.5+.96*u,0));
		}
		if (t<SOULS) {
			// Frame the sky above a shoulder. Keep the ruin and the player as scale references.
			double u=arc(STORM,SOULS,t);
			Vec3 lens=feet.add(side*(1.43-.58*u),.87-.48*u,-2.4-.34*u);
			return new Rig(lens,lens.add(-side*(2.15-.8*u),2.08+4.6*u,11));
		}
		if (t<BREACH) {
			// Match the actual socket, even if a neighbouring gap was chosen for the eye.
			Vec3 pillar=socket(scene.yaw);
			double u=arc(SOULS,BREACH,t);
			double angle=.58-1.28*u, radius=4.8+2.7*ease(110,154,t);
			// Give the tall initial flame headroom, then settle back onto the pair.
			double tilt=3.83*ease(94,133,t)+1.68*ease(112,132,t)-1.79*ease(134,154,t);
			Vec3 lens=pillar.add(radius*Math.sin(angle),.55+4.26*u,-radius*Math.cos(angle));
			return new Rig(lens,pillar.add(-.73+2.13*u,1.15+tilt,0));
		}
		if (t<HOST) {
			// Low track through the empty aisle, facing the first claw to pierce the floor.
			var first=Penitents.SITES[0];
			double u=arc(BREACH,HOST,t);
			return new Rig(new Vec3(.64-1.28*u,.43+.4*u,-3.45+.94*u),
					new Vec3(first.x()+.45*u,.29+1.04*u,first.z()+1.45*u));
		}
		if (t<ASCENT) {
			// High reverse of the same action. The entire wheel comes into view before it breaks.
			double u=arc(HOST,ASCENT,t), azimuth=-.67+.90*u;
			double distance=9.05-5.26*u;
			Vec3 lens=new Vec3(distance*Math.sin(azimuth),8.45+11.65*u,-distance*Math.cos(azimuth));
			return new Rig(lens,new Vec3(0,.81+.38*u,-.64*u));
		}
		if (t<LIFT) {
			// The upward cut is on the moving souls. The track settles before the eyelid opens.
			double u=arc(228,273,t);
			Vec3 lens=new Vec3(-1.04+1.04*u,.56+2.47*u,-3.05+1.63*u);
			double altitude=27.04+13*ease(228,245,t)-13*ease(246,268,t);
			return new Rig(lens,lens.add(0,10*Math.tan(Math.toRadians(altitude)),10));
		}
		double lift=RiteOffering.lift(t);
		if (t<HEART) {
			// Along the axis of the pupil: the small silhouette rises into the lower third.
			double u=arc(LIFT,HEART,t);
			Vec3 lens=feet.add(side*(.92+1.02*u),.62+1.39*u,-3.02-.40*u);
			return new Rig(lens,lens.add(-side*(.54+1.21*u),3.21+1.42*u,10));
		}
		if (t<DRAIN) {
			// Reverse to a three-quarter portrait, with the heart crossing into open space.
			double u=arc(HEART,DRAIN,t);
			Vec3 chest=feet.add(0,lift+1.23,0);
			Vec3 target=chest.lerp(RiteOffering.heart(t,feet),.39+.11*u);
			Vec3 forward=new Vec3(-feet.x,0,-feet.z).normalize();
			Vec3 across=new Vec3(forward.z,0,-forward.x);
			Vec3 lens=chest.add(forward.scale(1.97-.86*u)).add(across.scale(-side*(1.65+1.13*u)));
			return new Rig(lens.add(0,-.27+.44*u,0),target.add(0,.05,0));
		}
		if (t<FUSION) {
			// Re-establish the eye, offering and crowd together, then follow its discharge.
			double u=arc(DRAIN,FUSION,t);
			double x=Math.clamp(feet.x+side*(1.77+.63*u),-2.04,2.04);
			Vec3 lens=new Vec3(x,3.36+.65*feet.y-.43*u,feet.z-3.67);
			return new Rig(lens,lens.add(-.35*side,1.69+1.02*u,10));
		}
		Vec3 book=RiteBook.position(t,eye);
		if (t<BIND) {
			double u=arc(FUSION,BIND,t);
			double angle=.4+.39*u, radius=5.45-1.62*u;
			Vec3 lens=new Vec3(side*radius*Math.sin(angle),3.90-.98*u,-radius*Math.cos(angle));
			return new Rig(lens,book);
		}
		if (t<PAGES) {
			// Cut on the impact to give both the landing and the new book room.
			double u=arc(BIND,PAGES,t);
			Vec3 chest=feet.add(0,lift+1.05,0);
			Vec3 focus=book.lerp(chest,.46);
			Vec3 lens=new Vec3(side*(5.76-.76*u)+feet.x*.4,4.84-1.79*u,-6.09-.24*u);
			return new Rig(lens,focus);
		}
		// Cut on a turned leaf. A shortened rail hands the book back to the real camera.
		double u=arc(PAGES,508,t);
		return new Rig(new Vec3(.59*side*(1-u),RiteBook.height(t)+.29-.27*u,-2.57+.41*u),book);
	}

	private static Vec3 socket(float bearing) {
		int[] block=RiteWeather.PILLARS[RiteWeather.firstPillar(bearing)];
		return new Vec3(block[0],0,block[1]).yRot(bearing*Mth.DEG_TO_RAD);
	}
}
