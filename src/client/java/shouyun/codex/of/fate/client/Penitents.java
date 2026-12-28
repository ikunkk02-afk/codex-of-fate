package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.BoggedModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.SkeletonModel;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import static shouyun.codex.of.fate.client.RiteScene.ease;

/** Animate separate instances of the game's baked layers, never a live mob's renderer. */
final class Penitents {
	// Leave the aisle between the altar and the viewer clear. The outside
	// rows are taller so the front row doesn't hide the scale of the crowd.
	record Site(float x,float z,int breach,float scale,int kind,int delay) {
		float yaw() { return (float)Math.atan2(-x,-z-1.4f); }
		// Stable across frames, camera cuts and the second clothing pass.
		float noise(int salt) {
			return RiteWeather.noise(Float.floatToIntBits(x)^Integer.rotateLeft(Float.floatToIntBits(z),11)^salt);
		}
		float drain(float t) { return ease(337+delay,385+delay,t); }
		float collapse() { return 386+delay+4*noise(19); }
		float fall(float t) { return ease(collapse(),collapse()+13+6*noise(29),t); }
		float death() { return collapse()+11+6*noise(29); }
	}
	static final Site[] SITES=sites();

	private static Site[] sites() {
		Site[] sites=new Site[60];
		int k=0;
		for (int row=0;row<3;row++) {
			int count=12+row*8;
			float radius=row==0?3:row==1?4.7f:6.3f;
			// A 270-degree fan open toward local -Z. Offset the middle rank so
			// its faces appear between the shoulders of the nearest rank.
			for (int j=0;j<count;j++,k++) {
				float slot=j+(row==1?.73f:.42f)+.12f*(RiteWeather.noise(k+51)-.5f);
				float a=(-135+270*slot/count)*Mth.DEG_TO_RAD;
				float r=radius+.21f*(RiteWeather.noise(k+102)-.5f);
				int tick=154+row*12+(j*13+5*row)%28;
				int kind=(5*j+row+2*(j/6))%6;
				float scale=.88f+row*.09f+.095f*RiteWeather.noise(k+13);
				if(kind==4) scale*=1.16f;
				sites[k]=new Site(r*Mth.sin(a),r*Mth.cos(a),tick,scale,kind,(int)(9*RiteWeather.noise(k+223)));
			}
		}
		return sites;
	}

	// Crossings, not equality: an art tick can span more than one client tick.
	static void smoke(ClientLevel world,Vec3 altar,float yaw,float previous,float t) {
		if (t<397 || previous>=415) return;
		for (Site site:SITES) {
			float death=site.death();
			if (previous>=death || t<death) continue;
			float turn=site.yaw();
			Vec3 point=new Vec3(site.x()+.58*Mth.sin(turn),.4,site.z()+.58*Mth.cos(turn))
					.yRot(-yaw*Mth.DEG_TO_RAD).add(altar);
			for (int j=0;j<2;j++) {
				world.addParticle(ParticleTypes.POOF,point.x+.38*(world.random.nextDouble()-.5),
						point.y+.2*j,point.z+.38*(world.random.nextDouble()-.5),
						world.random.nextGaussian()*.018,.025+.014*j,world.random.nextGaussian()*.018);
			}
		}
	}

	private record Layer(int kind, HumanoidModel<?> model, ResourceLocation texture) {
		Layer(int kind, ModelLayerLocation id, String path) {
			this(kind, bake(id), ResourceLocation.withDefaultNamespace("textures/entity/"+path+".png"));
		}
		private static HumanoidModel<?> bake(ModelLayerLocation id) {
			var root=Minecraft.getInstance().getEntityModels().bakeLayer(id);
			if (id==ModelLayers.BOGGED) return new BoggedModel(root);
			if (id==ModelLayers.ZOMBIE || id==ModelLayers.HUSK) return new ZombieModel<>(root);
			return new SkeletonModel<>(root);
		}
	}
	private final Layer[] layers={
		new Layer(0,ModelLayers.ZOMBIE,"zombie/zombie"),
		new Layer(1,ModelLayers.SKELETON,"skeleton/skeleton"),
		new Layer(2,ModelLayers.HUSK,"zombie/husk"),
		new Layer(3,ModelLayers.STRAY,"skeleton/stray"),
		new Layer(4,ModelLayers.WITHER_SKELETON,"skeleton/wither_skeleton"),
		new Layer(5,ModelLayers.BOGGED,"skeleton/bogged"),
		new Layer(3,ModelLayers.STRAY_OUTER_LAYER,"skeleton/stray_overlay"),
		new Layer(5,ModelLayers.BOGGED_OUTER_LAYER,"skeleton/bogged_overlay")
	};

	void draw(PoseStack pose, MultiBufferSource buffers,float t) {
		if(t<154 || t>=430) return;
		// Batch by texture, with the rag and moss overlays drawn last.
		for (Layer layer:layers) {
			var vertices=buffers.getBuffer(RenderType.entityCutoutNoCull(layer.texture));
			drawLayer(layer,vertices,pose,t);
		}
	}

	private static void drawLayer(Layer layer,VertexConsumer vertices,PoseStack pose,float t) {
		for(Site site:SITES) {
			if (site.kind()!=layer.kind) continue;
			float age=t-site.breach();
			if(age<0) continue;
			float sink=ease(site.death()+2,site.death()+14,t);
			if (sink>=1) continue;
			float end=Math.min(218-site.breach(),29+14*site.noise(31));
			float crawl=ease(0,end*.67f,age), rise=ease(end*.34f,end,age);
			float fall=site.fall(t);
			float height=.035f+site.scale()*(.20f+.55f*rise*(1-fall)-.95f*(1-ease(0,end*.39f,age))-sink*1.55f);
			pose.pushPose();
			pose.translate(site.x(),height,site.z());
			pose.mulPose(Axis.YP.rotation(site.yaw()));
			pose.translate(0,0,.78f*crawl-.50f);
			pose.scale(site.scale(),-site.scale(),-site.scale());
			animate(layer.model,pose,vertices,site,t,rise,fall);
			pose.popPose();
		}
	}

	private static void animate(HumanoidModel<?> model,PoseStack pose,VertexConsumer vertices,
			Site site,float t,float rise,float fall) {
		float phase=site.noise(67)*Mth.TWO_PI, age=t-site.breach();
		float side=site.noise(79)<.5f?-1:1;
		float clock=phase+age*(.13f+.08f*site.noise(83));
		float drain=site.drain(t);
		float look=ease(245+15*site.noise(89),269+16*site.noise(97),t)*(1-fall);
		float strain=drain*(1-fall);
		float stride=Mth.sin(clock*2.3f)*(1-rise);
		float lean=Mth.lerp(fall,1.40f-1.19f*rise-.27f*strain+.055f*Mth.sin(clock),1.42f);
		float shiver=strain*.065f*Mth.sin(clock*7.4f);
		float struggle=strain*(.27f*Mth.sin(clock*2.5f)+.13f*Mth.sin(clock*4.3f));
		int light=LightTexture.pack(12+(int)(rise*3),9);
		int overlay=OverlayTexture.NO_OVERLAY;
		int red=255-(int)(drain*189), cool=242-(int)(drain*212);
		int tint=0xff000000 | red<<16 | cool<<8 | cool;

		// Hip pivot. Feet trail behind the chest and the hands pull alternately.
		float knees=1.34f*(1-rise)+1.18f*fall;
		model.leftLeg.xRot=knees+.13f*stride+.12f*side*fall;
		model.rightLeg.xRot=knees-.13f*stride-.12f*side*fall;
		pose.pushPose();
		pose.translate(0,-.75,0);
		model.leftLeg.render(pose,vertices,light,overlay,tint);
		model.rightLeg.render(pose,vertices,light,overlay,tint);
		pose.popPose();
		pose.pushPose();
		pose.mulPose(Axis.XP.rotation(lean));
		pose.mulPose(Axis.ZP.rotation(.09f*stride+shiver+.53f*side*fall));
		pose.translate(0,-.75,0);
		model.head.xRot=-lean+.14f-look*(.88f+.42f*site.noise(101))+.23f*fall+shiver;
		model.head.yRot=.17f*Mth.sin(clock)+side*(.29f*look+.34f*fall);
		model.hat.copyFrom(model.head);
		float arms=-lean-1.16f-.32f*rise-.55f*look-.64f*strain+.78f*fall;
		float pull=.34f*stride+struggle+shiver+side*(.16f*rise+.34f*fall);
		model.leftArm.xRot=arms+pull;
		model.rightArm.xRot=arms-pull;
		float spread=.13f+.23f*look+.17f*strain+.11f*Mth.sin(clock);
		model.leftArm.zRot=-spread+.18f*struggle;
		model.rightArm.zRot=spread+.18f*struggle;
		model.body.render(pose,vertices,light,overlay,tint);
		model.head.render(pose,vertices,light,overlay,tint);
		model.hat.render(pose,vertices,light,overlay,tint);
		model.leftArm.render(pose,vertices,light,overlay,tint);
		model.rightArm.render(pose,vertices,light,overlay,tint);
		pose.popPose();
	}
}
