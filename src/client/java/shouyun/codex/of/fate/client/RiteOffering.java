package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** The sacrifice is visual. The player's position, equipment and health are never touched. */
public final class RiteOffering {
	private PlayerModel<LocalPlayer> model;
	private boolean slim;

	public static boolean replaces(Entity entity,float partial) {
		var scene=RiteScene.current;
		if (scene==null || !scene.guide) return false;
		var mc=Minecraft.getInstance();
		float t=scene.time(partial);
		return RiteDirection.showsActor(t) && mc.screen==null && entity==mc.player && entity==mc.getCameraEntity()
				&& mc.options.getCameraType().isFirstPerson() && entity.isAlive() && !entity.isInvisible();
	}

	static float lift(float t) {
		float suspended=ease(298,349,t)*(1-ease(461,487,t));
		return suspended*(3.25f+.049f*Mth.sin(.15f*(t-349)));
	}

	// The moving camera follows this same visual anchor. Keep the chest and
	// altar distinct even when the offering is made from atop the lodestone.
	static Vec3 stage(float t,Vec3 feet) {
		float drift=ease(42,71,t)*(1-ease(487,513,t));
		Vec3 anchor=new Vec3(Math.clamp(feet.x,-1.48,1.48),feet.y,Math.clamp(feet.z,-4.18,-3.7));
		return feet.lerp(anchor,drift);
	}

	private static float facing(Vec3 feet) {
		return feet.horizontalDistanceSqr()<.09 ? 0 : (float)Math.atan2(-feet.x,-feet.z);
	}

	static Vec3 heart(float t,Vec3 feet) {
		float pull=ease(335,361,t), join=ease(361,406,t);
		float angle=facing(feet), forward=.15f+1.10f*pull;
		float bow=Mth.sin(join*Mth.PI);
		// Pull towards the camera shoulder first, so the chest never hides the
		// whole flight when the viewer is behind the player.
		int side=RiteScene.current.shoulder;
		float across=side*(.86f*ease(335,351,t)*(1-join)+.28f*bow);
		Vec3 chest=feet.add(forward*Mth.sin(angle),lift(t)+1.21f+.35f*pull,forward*Mth.cos(angle));
		return chest.lerp(new Vec3(0,3.25,0),join).add(across*Mth.cos(angle),.48*bow,-across*Mth.sin(angle));
	}

	void draw(WorldRenderContext ctx,float t,float partial) {
		if (!RiteDirection.showsActor(t)) return;
		var player=Minecraft.getInstance().player;
		var scene=RiteScene.current;
		var pose=ctx.matrixStack();
		Vec3 feet=player.getPosition(partial).subtract(scene.altar).yRot(scene.yaw*Mth.DEG_TO_RAD);
		Vec3 camera=ctx.camera().getPosition().subtract(scene.altar).yRot(scene.yaw*Mth.DEG_TO_RAD);
		boolean floating=replaces(player,partial);
		if (floating) feet=stage(t,feet);
		if (floating && camera.distanceToSqr(feet.add(0,lift(t)+1.28,0))>1.1) {
			body(ctx,player,t,feet);
			ascent(pose.last().pose(),ctx.consumers().getBuffer(RenderType.debugStructureQuads()),feet,t);
		}
		if (t<=335 || t>=441) return;
		// In free view the player stays on the ground and the heart starts in front of them.
		Vec3 origin=floating ? feet : feet.add(0,-lift(t),0);
		Vec3 center=heart(t,origin);
		if (camera.distanceToSqr(center)<.18) return;
		float phase=(t-320)%16;
		float pulse=.17f*(1-ease(0,4,phase))+.085f*(ease(4,6,phase)-ease(6,10,phase))+.17f*ease(14,16,phase);
		float size=(.91f+pulse+.17f*ease(406,427,t))*ease(335,352,t)
				*(1-.83f*ease(428,438,t))*(1-ease(438,441,t));
		if (size<.004f) return;
		var light=ctx.consumers().getBuffer(RenderType.debugStructureQuads());
		if (t<408) threads(pose.last().pose(),light,t,origin,center,camera);
		Vec3 view=camera.subtract(center);
		pose.pushPose();
		pose.translate(center.x,center.y,center.z);
		pose.mulPose(Axis.YP.rotation((float)Math.atan2(view.x,view.z)+.24f*Mth.sin(t*.093f)));
		pose.mulPose(Axis.XP.rotation((float)-Math.atan2(view.y,view.horizontalDistance())));
		pose.mulPose(Axis.ZP.rotation(.072f*Mth.sin(t*.15f)));
		pose.scale(size,size,size);
		var matrix=pose.last().pose();
		drawHeart(ctx,matrix,phase,t);
		pose.popPose();
	}

	private void body(WorldRenderContext ctx,LocalPlayer player,float t,Vec3 feet) {
		var skin=player.getSkin();
		boolean narrow=skin.model()==PlayerSkin.Model.SLIM;
		if (model==null || slim!=narrow) {
			slim=narrow;
			var layer=slim?ModelLayers.PLAYER_SLIM:ModelLayers.PLAYER;
			model=new PlayerModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(layer),slim);
			model.young=false;
		}
		float hover=ease(298,338,t)*(1-ease(461,487,t));
		float reach=ease(319,349,t)*(1-ease(352,398,t));
		float drift=Mth.sin(t*.116f)*hover;
		float arms=.06f+.73f*hover+.37f*reach;
		float look=(ease(43,62,t)-ease(80,98,t))*.53f+(ease(217,254,t)-ease(298,338,t))*.58f;
		float recoil=ease(333,339,t)-ease(339,348,t);
		float follow=ease(339,353,t)-ease(376,403,t);
		float side=RiteScene.current.shoulder;
		model.head.xRot=-look-.34f*hover-.24f*recoil+.45f*follow+
				.48f*ease(376,404,t)*(1-ease(463,510,t));
		model.head.yRot=.08f*drift+.38f*(ease(90,128,t)-ease(154,196,t))-.48f*side*follow;
		model.leftArm.zRot=-arms+.09f*drift;
		model.rightArm.zRot=arms+.09f*drift;
		model.leftArm.xRot=-.22f*hover+.18f*drift;
		model.rightArm.xRot=-.22f*hover-.18f*drift;
		var reaching=side>0 ? model.leftArm : model.rightArm;
		reaching.xRot-=1.03f*follow;
		reaching.zRot+=side*.61f*follow;
		model.leftLeg.xRot=hover*.34f+.11f*drift;
		model.rightLeg.xRot=hover*.03f-.085f*drift;
		model.leftLeg.zRot=-.10f*hover;
		model.rightLeg.zRot=.18f*hover;
		model.hat.copyFrom(model.head);
		model.leftSleeve.copyFrom(model.leftArm);
		model.rightSleeve.copyFrom(model.rightArm);
		model.leftPants.copyFrom(model.leftLeg);
		model.rightPants.copyFrom(model.rightLeg);
		model.hat.visible=player.isModelPartShown(PlayerModelPart.HAT);
		model.jacket.visible=player.isModelPartShown(PlayerModelPart.JACKET);
		model.leftSleeve.visible=player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
		model.rightSleeve.visible=player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE);
		model.leftPants.visible=player.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG);
		model.rightPants.visible=player.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG);

		var pose=ctx.matrixStack();
		pose.pushPose();
		pose.translate(feet.x,feet.y+lift(t)+.703,feet.z);
		pose.mulPose(Axis.YP.rotation(facing(feet)));
		pose.mulPose(Axis.XP.rotation(-.09f*hover-.23f*recoil+.07f*follow));
		pose.mulPose(Axis.ZP.rotation(.045f*drift));
		pose.scale(.9375f,-.9375f,-.9375f);
		pose.translate(0,-.75,0);
		var out=ctx.consumers().getBuffer(RenderType.entityCutoutNoCull(skin.texture()));
		model.renderToBuffer(pose,out,LightTexture.pack(15,12),OverlayTexture.NO_OVERLAY,-1);
		pose.popPose();
	}

	// Read the same two layers used by the HUD. The outline and extrusion
	// follow the active resource pack and are rebuilt only on sprite reload.
	private static final ResourceLocation CONTAINER=ResourceLocation.withDefaultNamespace("hud/heart/container");
	private static final ResourceLocation FULL=ResourceLocation.withDefaultNamespace("hud/heart/full");
	private static final float DEPTH=.094f;
	private record Edge(float x,float y,float u,float v) {}
	private final List<Edge> outline=new ArrayList<>();
	private TextureAtlasSprite silhouette;

	private void trace(TextureAtlasSprite sprite) {
		silhouette=sprite;
		outline.clear();
		var image=sprite.contents();
		int cols=Math.min(64,image.width()), rows=Math.min(64,image.height());
		boolean[][] pixels=new boolean[rows+2][cols+2];
		for (int j=0;j<rows;j++) for (int i=0;i<cols;i++) {
			int x=(2*i+1)*image.width()/(2*cols), y=(2*j+1)*image.height()/(2*rows);
			pixels[j+1][i+1]=!image.isTransparent(0,x,y);
		}
		for (int j=1;j<=rows;j++) for (int i=1;i<=cols;i++) {
			if (!pixels[j][i]) continue;
			float x=(i-1f)/cols-.5f, u=(float)i/cols-.5f;
			float y=.5f-(j-1f)/rows, v=.5f-(float)j/rows;
			if (!pixels[j-1][i]) outline.add(new Edge(x,y,u,y));
			if (!pixels[j][i+1]) outline.add(new Edge(u,y,u,v));
			if (!pixels[j+1][i]) outline.add(new Edge(u,v,x,v));
			if (!pixels[j][i-1]) outline.add(new Edge(x,v,x,y));
		}
	}

	private void drawHeart(WorldRenderContext ctx,Matrix4f m,float phase,float t) {
		var gui=Minecraft.getInstance().getGuiSprites();
		var rim=gui.getSprite(CONTAINER);
		var full=gui.getSprite(FULL);
		if (rim!=silhouette) trace(rim);
		var texture=ctx.consumers().getBuffer(RenderType.entityCutoutNoCull(rim.atlasLocation()));
		layer(m,texture,rim,-DEPTH);
		layer(m,texture,rim,DEPTH);
		layer(m,texture,full,DEPTH+.004f);
		var solid=ctx.consumers().getBuffer(RenderType.debugQuads());
		for (var edge:outline) {
			int color=edge.u>edge.x?0xffe74239:edge.u<edge.x?0xff510c20:0xff982131;
			band(m,solid,edge,1,DEPTH,1,-DEPTH,color,0xff451021);
		}
		var light=ctx.consumers().getBuffer(RenderType.debugStructureQuads());
		float wave=phase/16f, size=1.04f+.42f*wave;
		for (var edge:outline) {
			band(m,light,edge,1,0,1.30f,0,0x92ff1926,0x00ff1525);
			band(m,light,edge,size,0,size+.033f,0,((int)(170*(1-wave))<<24)|0xffb256,0x00ff8823);
		}
		// Leave one hot pixel at the convergence point before the cover forms.
		if (t>432) {
			float heat=ease(432,439,t), r=.08f+.27f*heat;
			int color=((int)(255*heat)<<24)|0xffedaf;
			float z=DEPTH+.01f;
			light.addVertex(m,-r,-r,z).setColor(color);
			light.addVertex(m, r,-r,z).setColor(color);
			light.addVertex(m, r, r,z).setColor(color);
			light.addVertex(m,-r, r,z).setColor(color);
		}
	}

	private static void layer(Matrix4f m,VertexConsumer out,TextureAtlasSprite sprite,float z) {
		for (int i=0;i<4;i++) {
			float u=i==1 || i==2 ? 1:0, v=i<2 ? 1:0;
			out.addVertex(m,u-.5f,.5f-v,z).setColor(-1).setUv(sprite.getU(u),sprite.getV(v))
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0,1,0);
		}
	}

	private static void band(Matrix4f m,VertexConsumer out,Edge e,float u,float z,float v,float w,int c,int d) {
		out.addVertex(m,e.x*u,e.y*u,z).setColor(c);
		out.addVertex(m,e.u*u,e.v*u,z).setColor(c);
		out.addVertex(m,e.u*v,e.v*v,w).setColor(d);
		out.addVertex(m,e.x*v,e.y*v,w).setColor(d);
	}

	private static void threads(Matrix4f m,VertexConsumer out,float t,Vec3 origin,Vec3 center,Vec3 camera) {
		float turn=facing(origin);
		Vec3 root=origin.add(.12*Mth.sin(turn),lift(t)+1.21,.12*Mth.cos(turn));
		Vec3 normal=center.subtract(root).cross(camera.subtract(root)).normalize();
		float cut=ease(380,408,t), fade=ease(335,350,t)*(1-cut);
		for (int i=0;i<3;i++) {
			float px=0,py=0,pz=0;
			for (int j=0;j<=36;j++) {
				float u=Mth.lerp(j/36f,cut,1);
				float angle=i*2.0944f+t*.26f-u*10;
				float r=.15f*Mth.sin(Mth.PI*u)*fade;
				float x=(float)Mth.lerp(u,root.x,center.x)+r*Mth.cos(angle)*Mth.cos(turn);
				float y=(float)Mth.lerp(u,root.y,center.y)+r*Mth.sin(angle);
				float z=(float)Mth.lerp(u,root.z,center.z)-r*Mth.cos(angle)*Mth.sin(turn);
				if (j>0) {
					float w=.014f*fade*(1.3f+.48f*Mth.cos(angle*3));
					float dx=w*(float)normal.x,dy=w*(float)normal.y,dz=w*(float)normal.z;
					int c=i==0 ? 0xffffdd8a : 0xdfff2440;
					out.addVertex(m,px-dx,py-dy,pz-dz).setColor(c);
					out.addVertex(m,px+dx,py+dy,pz+dz).setColor(c);
					out.addVertex(m,x+dx,y+dy,z+dz).setColor(c);
					out.addVertex(m,x-dx,y-dy,z-dz).setColor(c);
				}
				px=x; py=y; pz=z;
			}
		}
	}

	private static void ascent(Matrix4f m,VertexConsumer out,Vec3 feet,float t) {
		float up=lift(t), fade=ease(297,312,t)*(1-ease(493,504,t));
		for (int i=0;i<56;i++) {
			float u=(t*.022f+i*.618034f)%1, a=t*.037f+2.4f*i+u*2;
			float r=.73f+.24f*Mth.sin(i*14.32f);
			float x=(float)feet.x+r*Mth.cos(a),z=(float)feet.z+r*Mth.sin(a);
			float h=(float)feet.y+.15f+(up+1.08f)*u;
			float size=fade*.021f*Mth.sin(u*Mth.PI);
			int tint=i%3==0 ? 0xffffa74c : 0xfffc314b;
			out.addVertex(m,x-size,h,z).setColor(tint);
			out.addVertex(m,x,h+size*2,z+size).setColor(0xfffff3b3);
			out.addVertex(m,x+size,h,z).setColor(tint);
			out.addVertex(m,x,h-size*13,z-size).setColor(0x00fb1838);
		}
	}
}
