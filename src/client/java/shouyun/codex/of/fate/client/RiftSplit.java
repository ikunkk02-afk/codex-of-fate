package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import shouyun.codex.of.fate.EarthRift;

import java.util.HashMap;
import java.util.Map;

public final class RiftSplit {
	private static final int REST = 100, FADE = 30, MAX_FALL = 200;
	private static final int SEVERED_LIFE = 5*20, SEVERED_FADE = 8;
	private static final Map<Integer,RiftSplit> bodies = new HashMap<>();
	private final EarthRift.Split cut;
	private final boolean severed;
	private final long birth;
	private final Vec3 origin;
	private final double size;
	private Piece upper, lower;
	private final Vec3 center;

	static float debrisScale(Vec3 camera, Vec3 delta) {
		if (bodies.isEmpty()) return 1;
		for (var body : bodies.values()) {
			Vec3 ray = body.center.subtract(camera);
			double depth = delta.dot(ray)/Math.max(.01,ray.lengthSqr());
			if (depth > 0 && depth < 1.18 && delta.distanceToSqr(ray.scale(depth)) < 2.25*depth*depth)
				return .12f;
		}
		return 1;
	}

	public static boolean hasPieces(Entity entity) {
		var body = bodies.get(entity.getId());
		return body != null && body.upper != null;
	}

	private RiftSplit(Mob mob, EarthRift.Split cut, boolean severed) {
		this.cut = cut;
		this.severed = severed;
		origin = mob.position();
		center = mob.getBoundingBox().getCenter();
		birth = mob.level().getGameTime();
		size = Math.clamp(mob.getBbHeight()*.43+mob.getBbWidth()*.28,.45,2.5);
	}

	static void sever(Mob mob, EarthRift.Split cut) {
		if (!mob.isInvisible() && bodies.size() < 96)
			bodies.put(mob.getId(), new RiftSplit(mob, cut, true));
	}

	static void register() {
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc,world) -> bodies.clear());
		ClientTickEvents.END_WORLD_TICK.register(world ->
				bodies.values().removeIf(body -> body.expired(world.getGameTime()-body.birth)));
		ClientPlayNetworking.registerGlobalReceiver(EarthRift.Split.TYPE,(msg,ctx) -> {
			if (ctx.player().level().getEntity(msg.id()) instanceof Mob mob && !mob.isInvisible()
					&& mob.distanceToSqr(ctx.player()) < 96*96 && bodies.size()<96)
				bodies.put(msg.id(),new RiftSplit(mob,msg,false));
		});
		WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
			float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
			for (var it = bodies.values().iterator(); it.hasNext();) {
				var body = it.next();
				// The aura can kill behind the camera. Capture before vanilla removes that mob.
				if (body.upper == null && body.severed && ctx.world().getEntity(body.cut.id()) instanceof Mob mob) {
					var dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
					if (!body.capture(mob, mob.getViewYRot(partial), partial, dispatcher.getPackedLightCoords(mob, partial))) {
						it.remove();
						continue;
					}
				}
				if (body.upper == null) continue;
				float t = ctx.world().getGameTime()-body.birth+partial;
				body.upper.draw(ctx,t);
				body.lower.draw(ctx,t);
			}
		});
	}

	public static boolean replace(Entity entity,float yaw,float partial,int light) {
		if (bodies.isEmpty() || !(entity instanceof Mob mob)) return false;
		var body = bodies.get(mob.getId());
		if (body == null) return false;
		if (body.upper != null) return true;
		if (!body.capture(mob,yaw,partial,light)) {
			bodies.remove(mob.getId());
			return false;
		}
		return true;
	}

	private boolean capture(Mob mob,float yaw,float partial,int light) {
		var mesh = new SplitMesh(cut.normal(),cut.tangent(),mob.getBbHeight());
		int death = mob.deathTime, hurt = mob.hurtTime;
		try {
			mob.deathTime = mob.hurtTime = 0;
			var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(mob);
			renderer.render(mob,yaw,partial,new PoseStack(),mesh,light);
		} catch (ClassCastException unsupportedBuffer) {
			return false;
		} finally {
			mob.deathTime = death;
			mob.hurtTime = hurt;
		}
		if (!mesh.finish()) return false;
		upper = new Piece(mesh.positive,1);
		lower = new Piece(mesh.negative,-1);
		return true;
	}

	private static float ease(float u) {
		u = Math.clamp(u,0f,1f);
		return u*u*(3-2*u);
	}

	private boolean expired(long age) {
		if (severed && age >= SEVERED_LIFE) return true;
		if (upper == null) return age >= 22;
		upper.tick(age);
		lower.tick(age);
		return upper.gone(age) && lower.gone(age);
	}

	private final class Piece {
		final SplitMesh.Half half;
		final int sign;
		final double pivot;
		final Vec3 axis = cut.tangent().cross(cut.normal());
		final float delay;
		final int fallTicks = severed ? 11 : 20;
		long landed = -1;
		Vec3 base, previous, lastShift = Vec3.ZERO, velocity = Vec3.ZERO;
		float yaw, previousYaw, spin;
		double previousBottom;
		Quaternionf previousRotation;
		int kickCooldown;
		long simulated;
		final double radius = Math.clamp(size*.30,.12,.6);
		Quaternionf rotation;
		double bottom;

		Piece(SplitMesh.Half half,int sign) {
			this.half = half;
			this.sign = sign;
			pivot = (half.low+half.high)*.5;
			delay = severed ? (sign > 0 ? 4 : 2) : (sign*cut.normal().y > .25 ? 14 : 9);
			base = previous = origin.add(0,half.low,0);
			rotation = previousRotation = new Quaternionf();
			bottom = previousBottom = half.low-pivot;
		}

		boolean gone(float t) {
			if (severed) return t >= SEVERED_LIFE;
			return landed < 0 ? t >= MAX_FALL : t >= landed+REST+FADE;
		}

		void tick(long age) {
			while (simulated < age && !gone(simulated)) step(++simulated);
		}

		private void kick() {
			if (kickCooldown > 0) { kickCooldown--; return; }
			for (var player : Minecraft.getInstance().level.players()) {
				if (player.isSpectator() || player.distanceToSqr(base) > (radius+.58)*(radius+.58)) continue;
				var motion = player.position().subtract(player.xo,player.yo,player.zo).multiply(1,0,1);
				if (motion.lengthSqr() < (severed ? .0001 : .0025) || motion.dot(base.subtract(player.position())) < 0) continue;
				double speed = Math.clamp(motion.length()*.85, severed ? .10 : 0, .24);
				velocity = motion.normalize().scale(speed).add(0,.07+speed*.45,0);
				spin = sign*(float)speed*.55f;
				kickCooldown = 13;
				break;
			}
		}

		private void step(long t) {
			previous = base;
			previousBottom = bottom;
			previousRotation = rotation;
			previousYaw = yaw;
			Vec3 shift = lastShift;
			if (t <= delay+fallTicks) shift = poseAt(t);
			if (landed >= 0 && t < landed+REST) kick();
			if (t > delay) velocity = velocity.add(0,-.028,0);
			Vec3 movement = shift.subtract(lastShift).add(velocity).add(0,bottom-previousBottom,0);
			lastShift = shift;
			// Sweep a compact collision box along the motion, even on thin blocks.
			var box = new AABB(base.x-radius,base.y,base.z-radius,base.x+radius,base.y+radius*1.4,base.z+radius);
			Vec3 actual = Entity.collideBoundingBox(null,movement,box,Minecraft.getInstance().level,List.of());
			base = base.add(actual);
			boolean floor = movement.y < 0 && actual.y > movement.y+1e-7;
			double vx = Math.abs(actual.x-movement.x)>1e-7 ? -velocity.x*.24 : velocity.x;
			double vz = Math.abs(actual.z-movement.z)>1e-7 ? -velocity.z*.24 : velocity.z;
			double vy = velocity.y;
			if (floor) {
				vy = vy < -.13 ? Math.min(.17,-vy*.31) : 0;
				if (t >= delay+fallTicks && vy == 0 && vx*vx+vz*vz < .000025) {
					vx = vz = 0;
					spin = 0;
					if (landed < 0) landed = t;
				}
			} else if (movement.y > actual.y+1e-7) vy = 0;
			double friction = floor ? .68 : .985;
			velocity = new Vec3(vx*friction,vy,vz*friction);
			yaw += spin;
			spin *= floor ? .67f : .98f;
		}

		private Vec3 poseAt(float t) {
			Vec3 n = cut.normal(), tangent = cut.tangent();
			float slide = severed ? ease(t/6) : ease((t-2)/19);
			float fall = Math.max(0,t-delay);
			float turn = ease(fall/fallTicks);
			float tilt = sign*(.11f*slide+((float)Math.PI/2-.11f)*turn);
			rotation = new Quaternionf().rotationAxis(tilt,(float)axis.x,(float)axis.y,(float)axis.z);
			// Keep the lowest rotated vertex on the floor, including long legs and arms.
			var up = rotation.transformInverse(new org.joml.Vector3f(0,1,0));
			bottom = Double.POSITIVE_INFINITY;
			for (var layer : half.surfaces.values()) for (var v : layer) {
				Vec3 p = v.p();
				bottom = Math.min(bottom,up.x*p.x+up.y*(p.y-pivot)+up.z*p.z);
			}
			float split = ease(t/(severed ? 5 : 13));
			double gap = size*(.023+.20*split) + Math.abs(Math.sin(tilt))*(half.high-pivot);
			Vec3 shift = n.scale(sign*size*(.023+.17*split))
					.add(tangent.scale(sign*size*(.48*slide+.27*turn)));
			shift = shift.add(n.x*sign*gap,0,n.z*sign*gap);
			if (t == delay+fallTicks/2) {
				Vec3 drift = shift.multiply(1,0,1).normalize().scale(.042*size);
				velocity = velocity.add(drift);
				spin = sign*.019f;
			}
			return shift;
		}

		void draw(WorldRenderContext ctx,float t) {
			if (gone(t)) return;
			float blend = Math.clamp(t-simulated,0f,1f);
			float scale = severed ? ease((SEVERED_LIFE-t)/SEVERED_FADE)
					: landed < 0 ? 1 : 1-ease((t-landed-REST)/FADE);
			var pose = ctx.matrixStack();
			var delta = previous.lerp(base,blend).subtract(ctx.camera().getPosition());
			pose.pushPose();
			pose.translate(delta.x,delta.y-(previousBottom+(bottom-previousBottom)*blend)*scale,delta.z);
			pose.mulPose(new Quaternionf().rotationY(previousYaw+(yaw-previousYaw)*blend));
			pose.mulPose(previousRotation.slerp(rotation,blend,new Quaternionf()));
			pose.scale(scale,scale,scale);
			pose.translate(0,-pivot,0);
			half.draw(pose.last(),ctx.consumers(),t);
			pose.popPose();
		}
	}
}
