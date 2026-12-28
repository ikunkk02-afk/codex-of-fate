package shouyun.codex.of.fate.client;

import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import shouyun.codex.of.fate.WatchersRite;
import shouyun.codex.of.fate.RiteTimeline;

/** A private summoning sequence. All props are render-only. */
public final class RiteScene {
	static RiteScene current;
	final Vec3 altar;
	final float yaw;
	final float approach;
	final int shoulder;
	boolean guide;
	private int ticks;
	private final RiteAudio audio;
	private final Penitents undead=new Penitents();
	private final RiteOffering offering=new RiteOffering();
	final RiteBook gift = new RiteBook();
	private final ItemStack[] offerings = { new ItemStack(Items.ECHO_SHARD),
			new ItemStack(Items.BOOK), new ItemStack(Items.REDSTONE) };

	private RiteScene(Vec3 altar) {
		this.altar = altar;
		audio = new RiteAudio(altar);
		var mc = Minecraft.getInstance();
		var p = mc.player;
		Vec3 d = altar.subtract(p.position());
		float bearing=d.horizontalDistanceSqr()<.25 ? p.getYRot() : (float)Math.toDegrees(Math.atan2(-d.x,d.z));
		guide = mc.options.getCameraType().isFirstPerson() && mc.options.screenEffectScale().get() > 0;
		yaw=guide ? RiteCamera.chooseBearing(altar,bearing) : bearing;
		approach=Mth.wrapDegrees(bearing-yaw)*Mth.DEG_TO_RAD;
		shoulder=d.yRot(yaw*Mth.DEG_TO_RAD).x<-.1 ? -1 : 1;
	}

	static void register() {
		RiteSeal.register();
		RiteSpirits.register();
		RiteLens.register();
		ClientPlayNetworking.registerGlobalReceiver(WatchersRite.Signal.ID, (msg, ctx) -> {
			clear();
			var player = ctx.client().player;
			if (!msg.start() || player == null || !player.isAlive()) return;
			current = new RiteScene(Vec3.atBottomCenterOf(msg.altar()));
			releaseKeys();
			player.setSprinting(false);
			// Stop the approach once. Leave gravity and subsequent knockback alone.
			if (player.onGround() && !player.isPassenger())
				player.setDeltaMovement(0, player.getDeltaMovement().y, 0);
		});
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, world) -> clear());
		ClientPlayConnectionEvents.DISCONNECT.register((connection, mc) -> clear());
		ClientTickEvents.START_CLIENT_TICK.register(mc -> {
			// Grabbing the mouse again after focus loss polls held keys directly.
			if (inputLocked()) releaseKeys();
		});
		ClientTickEvents.END_WORLD_TICK.register(world -> {
			if (current!=null) current.tick(Minecraft.getInstance());
		});
		WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
			if (current!=null) current.render(ctx);
		});
	}

	private static void releaseKeys() {
		KeyMapping.releaseAll();
		KeyMapping.resetToggleKeys();
	}

	// The four handoff ticks cover the inventory update. The lingering effects
	// can fade with controls restored, even when camera guidance was disabled.
	static boolean inputLocked() {
		return current != null && current.ticks < WatchersRite.ARRIVAL + 4;
	}

	public static boolean blocksGameInput() {
		// A screen opened by the game (e.g. on focus loss) must remain usable.
		return inputLocked() && Minecraft.getInstance().screen == null;
	}

	public static float frame(float partial) {
		if(current==null || !current.guide) return 0;
		float t=current.time(partial);
		return ease(2,12,t)*(1-ease(524,RiteTimeline.BOOK_IN_HAND,t));
	}

	// Inventory synchronisation follows the server's delivery tick. Hold the
	// final grip across that boundary so neither hand nor HUD shows a spent shard.
	public static boolean settling() {
		return lowerHands() && current.ticks >= WatchersRite.ARRIVAL;
	}

	public static boolean lowerHands() {
		return inputLocked() && current.guide;
	}

	public static boolean receiving() {
		return current != null && current.guide && current.ticks >= WatchersRite.ARRIVAL - 3
				&& current.ticks < WatchersRite.ARRIVAL + 9;
	}

	static float ease(float a,float b,float t) {
		float f=Math.clamp((t-a)/(b-a),0,1);
		return f*f*(3-2*f);
	}

	float elapsed(float partial) { return ticks+partial; }
	float time(float partial) { return RiteTimeline.frame(elapsed(partial)); }

	float red(float t) {
		return ease(24,79,t)*(.42f+.58f*ease(243,282,t))*(1-ease(504,553,t));
	}

	float gaze() {
		Vec3 d=Minecraft.getInstance().player.position().subtract(altar);
		float rad=yaw*Mth.DEG_TO_RAD;
		return Math.clamp((float)(-d.x*Mth.cos(rad)-d.z*Mth.sin(rad))*.095f,-.6f,.6f);
	}

	private static void clear() {
		if (current!=null) current.audio.stop();
		current=null;
	}

	private void tick(Minecraft mc) {
		var p=mc.player;
		if (p==null || !p.isAlive() || ++ticks>WatchersRite.ARRIVAL+30) { clear(); return; }
		if (p.hurtTime>0 || !mc.options.getCameraType().isFirstPerson()
				|| mc.getCameraEntity()!=p || mc.options.screenEffectScale().get()<=0) guide=false;
		float previous=time(-1), t=time(0);
		audio.tick(ticks,previous,t);
		Penitents.smoke(mc.level,altar,yaw,previous,t);
		for (int frame=(int)previous+1; frame<=(int)t && frame>=154 && frame<240; frame++) {
			for (var site:Penitents.SITES) {
				int age=frame-site.breach();
				if (age<0 || age>=20 || age%3!=0) continue;
				Vec3 at=altar.add(new Vec3(site.x(),.17,site.z()).yRot(-yaw*Mth.DEG_TO_RAD));
				mc.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.DEEPSLATE.defaultBlockState()),
						at.x,at.y,at.z,mc.level.random.nextGaussian()*.28,.44,mc.level.random.nextGaussian()*.28);
			}
		}
	}

	private void render(WorldRenderContext ctx) {
		float partial=ctx.tickCounter().getGameTimeDeltaPartialTick(false);
		float t=time(partial);
		var pose=ctx.matrixStack();
		var d=altar.subtract(ctx.camera().getPosition());
		pose.pushPose();
		pose.translate(d.x,d.y,d.z);
		var worldPose=new org.joml.Matrix4f(pose.last().pose());
		pose.mulPose(Axis.YP.rotationDegrees(-yaw));
		undead.draw(pose,ctx.consumers(),t);
		var out=ctx.consumers().getBuffer(RenderType.debugQuads());
		RiteWeather.pillars(worldPose,out,t,ctx.world(),altar);
		var camera=d.scale(-1).yRot(yaw*Mth.DEG_TO_RAD);
		if (guide) RiteLens.light(ctx,t,camera,yaw*Mth.DEG_TO_RAD,gaze());
		RiteWeather.draw(pose.last().pose(),out,t,camera,gaze());
		RiteWeather.rainLayer(ctx,pose.last().pose(),t,camera);
		RiteDebris.draw(ctx,t,camera);
		RiteLeaves.draw(ctx,t,shoulder);
		if (t<12) {
			for(int i=0;i<3;i++) {
				float a=t*.15f+i*Mth.TWO_PI/3, r=.72f*(1-ease(6,12,t));
				item(ctx,offerings[i],r*Mth.sin(a),1.32f+.49f*ease(0,11,t),r*Mth.cos(a),.65f,t*6);
			}
		}
		offering.draw(ctx,t,partial);
		if (t>=441 && (t<RiteTimeline.BOOK_IN_HAND || settling()))
			gift.draw(ctx,Math.min(t,RiteTimeline.BOOK_IN_HAND),eye(partial));
		pose.popPose();
	}

	Vec3 eye(float partial) {
		return Minecraft.getInstance().player.getEyePosition(partial).subtract(altar).yRot(yaw*Mth.DEG_TO_RAD);
	}

	private void item(WorldRenderContext ctx,ItemStack stack,float x,float y,float z,float scale,float angle) {
		var pose=ctx.matrixStack();
		pose.pushPose();
		pose.translate(x,y,z);
		pose.mulPose(Axis.YP.rotationDegrees(angle));
		pose.scale(scale,scale,scale);
		Minecraft.getInstance().getItemRenderer().renderStatic(stack,ItemDisplayContext.FIXED,
				LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,pose,ctx.consumers(),ctx.world(),0);
		pose.popPose();
	}
}
