package shouyun.codex.of.fate.client;

import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static shouyun.codex.of.fate.client.RiteScene.ease;
import static shouyun.codex.of.fate.client.RiteWeather.noise;

/** Render-only fragments. Every trajectory is a function of the shared ritual clock. */
final class RiteDebris {
	private RiteDebris() {}

	static void draw(WorldRenderContext ctx,float t,Vec3 camera) {
		if (t>=154 && t<218) {
			for (int i=0;i<Penitents.SITES.length;i++) {
				var site=Penitents.SITES[i];
				float age=t-site.breach();
				if (age<0 || age>=14) continue;
				chip(ctx,camera,site,i,age,t);
				if (i%3==0) chip(ctx,camera,site,i+83,age-1.3f,t);
			}
		} else if (t>=282 && t<410) {
			for (int i=0;i<28;i++) suspended(ctx,camera,t,i);
		}
	}

	// Short ballistic arcs from the same breach points as the rising creatures.
	private static void chip(WorldRenderContext ctx,Vec3 camera,Penitents.Site site,int i,float age,float t) {
		float duration=8+4*noise(331+i);
		if (age<=0 || age>=duration) return;
		float u=age/duration, angle=noise(71+i)*Mth.TWO_PI;
		float travel=.18f+u*(.67f+noise(144+i)*.68f);
		float x=site.x()+travel*Mth.cos(angle), z=site.z()+travel*Mth.sin(angle);
		float height=.13f+.017f*age*(duration-age);
		float scale=(.094f+.117f*noise(937+i))*ease(0,.13f,u)*(1-ease(.75f,1,u))
				*(1-ease(215,218,t));
		Block block=i%5==0 ? Blocks.COARSE_DIRT : i%2==0 ? Blocks.DEEPSLATE : Blocks.TUFF;
		piece(ctx,camera,block,x,height,z,scale,.55f,.76f,angle+u*4.1f,u*5.6f,11);
	}

	// Two broken arcs along the outer ranks. Larger stones lag behind the loose
	// shale, briefly hang still, then surge upwards in the wake of the draining souls.
	private static void suspended(WorldRenderContext ctx,Vec3 camera,float t,int i) {
		int slot=i/2;
		float side=i%2==0 ? -1 : 1;
		float seed=noise(i+613), phase=noise(i+374)*Mth.TWO_PI;
		boolean slab=slot%5==2;
		float start=282+7*seed+(slab?4:0);
		if (t<=start) return;
		float release=388+4*noise(i+240);
		float age=Math.min(t,release)-start;
		float rise=ease(start,start+(slab?31:22)+8*seed,t);
		float pull=ease(337+8*seed,379+5*seed,t);
		float size=slab?.42f+.17f*seed:.13f+.17f*seed;
		float angle=(41+slot*5.8f+noise(i+812)*3)*Mth.DEG_TO_RAD;
		float radius=5.76f+1.36f*noise(i+319);
		float drift=rise*(.057f*Mth.sin(phase+age*.056f)+.087f*pull);
		float x=side*(radius*Mth.sin(angle+drift)-pull*.48f);
		float z=radius*Mth.cos(angle+drift)+.61f*pull;
		float lift=rise*(1.78f+2.1f*noise(i+508)+.14f*Mth.sin(phase+age*.14f));
		lift+=pull*(1.19f+1.37f*seed);

		// Release in waves. Heavier slabs land with one shallow rebound while
		// the fragments shrink back into the floor before the heart takes focus.
		float duration=Mth.sqrt(2*lift/.079f);
		float falling=Math.max(0,t-release), hit=falling-duration;
		if (hit>=4) return;
		float bounce=Math.max(0,hit);
		float y=.15f+.37f*size+Math.max(0,lift-.0395f*falling*falling)
				+.035f*bounce*(4-bounce);
		float scale=size*ease(0,6,age)*(1-ease(0,4,hit))*(1-ease(407,410,t));
		// Thin out the line of sight to the pupil on an oblique approach.
		float offset=Math.abs(x-(float)camera.x);
		scale*=ease(.055f,.19f,offset/Math.max(1,z-(float)camera.z));
		float spin=phase+side*(1.31f*rise+1.72f*pull+.096f*falling);
		int light=11+Math.round(4*(ease(337,379,t)-ease(388,404,t)));
		Block block=slab ? Blocks.GILDED_BLACKSTONE : i%3==0 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.COBBLED_DEEPSLATE;
		piece(ctx,camera,block,x,y,z,scale,.41f+.47f*noise(i+160),.67f+.32f*seed,
				spin,phase*.5f+rise*.56f+pull+falling*.153f,light);
	}

	private static void piece(WorldRenderContext ctx,Vec3 camera,Block block,float x,float y,float z,
			float scale,float thin,float depth,float yaw,float pitch,int light) {
		scale*=ease(1.4f,6.25f,(float)camera.distanceToSqr(x,y,z));
		if (scale<.022f) return;
		var pose=ctx.matrixStack();
		pose.pushPose();
		pose.translate(x,y,z);
		pose.mulPose(Axis.YP.rotation(yaw));
		pose.mulPose(Axis.XP.rotation(pitch));
		pose.scale(scale,scale*thin,scale*depth);
		pose.translate(-.5,-.5,-.5);
		Minecraft.getInstance().getBlockRenderer().renderSingleBlock(block.defaultBlockState(),pose,
				ctx.consumers(),LightTexture.pack(light,8),OverlayTexture.NO_OVERLAY);
		pose.popPose();
	}
}
