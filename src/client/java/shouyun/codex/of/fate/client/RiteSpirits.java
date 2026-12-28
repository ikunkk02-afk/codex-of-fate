package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import shouyun.codex.of.fate.CodexOfFate;

import static shouyun.codex.of.fate.client.RiteScene.ease;
import static shouyun.codex.of.fate.client.RiteWeather.noise;

/** The same souls climb the braziers, form a crown in the sky and spiral into the heart. */
final class RiteSpirits {
	private static final int PER_PILLAR=8;
	private static final int LINKS=12;
	private static final ResourceLocation[] FRAMES=new ResourceLocation[11];
	static {
		for (int i=0;i<FRAMES.length;i++) FRAMES[i]=ResourceLocation.withDefaultNamespace("sculk_soul_"+i);
	}
	private static ShaderInstance shader;

	static void register() {
		CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(CodexOfFate.id("rite_spirit"),
				DefaultVertexFormat.POSITION_TEX_COLOR, loaded -> shader=loaded));
		WorldRenderEvents.LAST.register(ctx -> {
			var scene=RiteScene.current;
			if (scene==null || shader==null) return;
			float t=scene.time(ctx.tickCounter().getGameTimeDeltaPartialTick(false));
			if (t>78 && t<440) draw(ctx,scene,t);
		});
	}

	private static void draw(WorldRenderContext ctx,RiteScene scene,float t) {
		// ParticleEngine owns this atlas. Resolve it after reload instead of retaining sprite UVs.
		var texture=Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
		if (!(texture instanceof TextureAtlas atlas)) return;
		var d=scene.altar.subtract(ctx.camera().getPosition());
		float yaw=scene.yaw*Mth.DEG_TO_RAD;
		shader.safeGetUniform("Transform").set(new Matrix4f(ctx.projectionMatrix()).mul(ctx.positionMatrix())
				.translate((float)d.x,(float)d.y,(float)d.z).rotateY(-yaw));
		shader.safeGetUniform("SpiritTime").set(t);
		var previous=RenderSystem.getShader();
		int oldTexture=RenderSystem.getShaderTexture(0);
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		try {
			RenderSystem.setShaderTexture(0,atlas.getId());
			RenderSystem.setShader(() -> shader);
			var buffer=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
			var field=new RiteSpirits(ctx,buffer,yaw,atlas);
			var eye=d.scale(-1).yRot(yaw);
			for (int i=0;i<RiteWeather.PILLARS.length;i++) {
				int[] socket=RiteWeather.PILLARS[i];
				// The ring is world-aligned. The open sky and the heart are in shot space.
				float x=socket[0]*Mth.cos(yaw)+socket[1]*Mth.sin(yaw);
				float z=socket[1]*Mth.cos(yaw)-socket[0]*Mth.sin(yaw);
				for (int k=0;k<PER_PILLAR;k++)
					field.soul(t,i,k,x,z,(float)eye.x,(float)eye.y,(float)eye.z);
			}
			var mesh=buffer.build();
			if (mesh!=null) BufferUploader.drawWithShader(mesh);
		} finally {
			RenderSystem.setShaderTexture(0,oldTexture);
			RenderSystem.setShader(() -> previous);
			RenderSystem.defaultBlendFunc();
			RenderSystem.disableBlend();
			RenderSystem.enableCull();
			RenderSystem.depthMask(true);
		}
	}

	private final BufferBuilder out;
	private final TextureAtlas atlas;
	private final Vector3f left,up,forward;
	private final Vector3f[] chain=new Vector3f[LINKS+1];
	private int tint;

	private RiteSpirits(WorldRenderContext ctx,BufferBuilder out,float yaw,TextureAtlas atlas) {
		this.out=out;
		this.atlas=atlas;
		left=new Vector3f(ctx.camera().getLeftVector()).rotateY(yaw);
		up=new Vector3f(ctx.camera().getUpVector()).rotateY(yaw);
		forward=new Vector3f(ctx.camera().getLookVector()).rotateY(yaw);
		for (int k=0;k<chain.length;k++) chain[k]=new Vector3f();
	}

	private void soul(float t,int i,int k,float x,float z,float ex,float ey,float ez) {
		int id=i*PER_PILLAR+k;
		float seed=noise(id+11);
		float birth=78+2*k+(i%3);
		float lift=218+(k%4)*2+seed;
		float dive=398+2*((3*k+i)%8);
		float age=t-birth;
		float fuse=ease(dive,dive+28,t);
		if (age<=0 || fuse>=1) return;
		float sky=ease(244,274,t)*(1-ease(dive,dive+13,t));
		float size=(.81f+.19f*seed)*(.67f+.33f*ease(0,10,age))*(1-.33f*sky)*(1-.81f*fuse);
		float phase=seed*Mth.TWO_PI;
		float rise=ease(lift,247,t);
		// The trail samples the same path and contracts as the soul reaches the heart.
		for (int j=0;j<=LINKS;j++) {
			float u=j/(float)LINKS;
			float past=t-u*(6-2*rise)*(1-fuse);
			position(chain[j],past,i,k,x,z,phase,birth,lift,dive);
			chain[j].y-=size*u*(.88f-.46f*rise);
		}
		Vector3f h=chain[0];
		float dx=h.x-ex,dy=h.y-ey,dz=h.z-ez;
		float distance=forward.x*dx+forward.y*dy+forward.z*dz;
		size*=.22f+.78f*ease(1.4f,5.8f,distance);
		float opacity=ease(0,6,age)*ease(1.35f,3.65f,distance)*(1-.36f*sky)*(1-ease(.66f,1,fuse));
		// Keep the ruby readable even when a nearer strand crosses the camera's sightline.
		if (t>398 && distance>.8f) {
			float depth=forward.y*3.25f-forward.x*ex-forward.y*ey-forward.z*ez;
			if (depth>0) {
				float q=depth/distance;
				float gap=Mth.sqrt(Mth.square(ex+dx*q)+Mth.square(ey+dy*q-3.25f)+Mth.square(ez+dz*q));
				opacity*=1-ease(398,405,t)*(1-ease(.48f,.94f,gap));
			}
		}
		if (opacity<.025f) return;
		// Vertex colour carries the individual phase, sky fade, fusion and opacity.
		tint=((int)(255*opacity)<<24)|((int)(255*seed)<<16)|((int)(255*sky)<<8)|(int)(255*fuse);

		float roll=.095f*Mth.sin(t*.13f+phase);
		float c=Mth.cos(roll)*size,s=Mth.sin(roll)*size;
		float lastW=0,lastX=0,lastY=0;
		for (int j=0;j<=LINKS;j++) {
			float u=j/(float)LINKS;
			float wave=Mth.sin(t*.23f+phase-8*u);
			float w=(.21f+.13f*ease(0,.22f,u))*(1-.77f*u);
			float ax=.08f*u*wave,ay=-.13f;
			if (j>0) {
				float v=(j-1)/(float)LINKS;
				corner(chain[j-1],lastX-lastW,lastY,0,c,s,3,v);
				corner(chain[j-1],lastX+lastW,lastY,0,c,s,5,v);
				corner(chain[j],ax+w,ay,0,c,s,5,u);
				corner(chain[j],ax-w,ay,0,c,s,3,u);
			}
			lastX=ax; lastY=ay; lastW=w;
		}
		for (int j=0;j<2;j++) {
			float q=seed+j*.5f+t*.031f;
			float u=q-Mth.floor(q);
			float w=(j==0?.06f:.04f)*Mth.sin(u*Mth.PI);
			float ax=(.17f+.31f*u)*Mth.cos(phase+9*u+j*3);
			for (int n=0;n<4;n++) {
				float a=n<2?-1:1,b=n==0 || n==3?-1:1;
				corner(chain[j*2+1],ax+a*w,u*.4f+b*w,0,c,s,8+a,b);
			}
		}
		// Play the emergence once, sustain the two fully luminous frames, then dissipate.
		// Compensate for the upward drift inside the vanilla sprite to hold the face steady.
		int frame=age<12 ? 2+Mth.floor(age*.5f) : fuse>.74f ? 10 : 8+(Mth.floor(t*.19f+6*seed)&1);
		var sprite=atlas.getSprite(FRAMES[frame]);
		float top=frame<=6 ? 8 : frame==7 ? 5 : frame==8 ? 4 : frame==9 ? 3 : 2;
		for (int n=0;n<4;n++) {
			float a=n<2?-1:1,b=n==0 || n==3?-1:1;
			corner(h,a*.55f,b*.55f,0,c,s,11+a,b);
		}
		for (int n=0;n<4;n++) {
			boolean right=n<2, bottom=n==0 || n==3;
			float a=right ? -8.5f : 7.5f, b=bottom ? top-16 : top;
			corner(h,a*.105f,b*.105f,-.025f,c,s,right?sprite.getU1():sprite.getU0(),
					bottom?sprite.getV1():sprite.getV0());
		}
	}

	private static void position(Vector3f p,float t,int i,int k,float x,float z,float seed,
			float birth,float lift,float dive) {
		float age=t-birth;
		// Offset consecutive heights by three eighths of a turn to avoid stacking faces.
		float a=(i%2==0?1:-1)*(.066f*(t-78)+i*1.75f+3*k*Mth.TWO_PI/PER_PILLAR);
		float r=1.55f+.19f*Mth.cos(.085f*t+seed);
		float y=.91f+k*.52f+.15f*Mth.sin(t*.13f+seed)+.18f*ease(117,158,t);
		p.set(x+r*Mth.cos(a),Mth.lerp(ease(0,17+k,age),-.46f,y),z+r*Mth.sin(a));
		if (t<=lift) return;
		float ascent=ease(lift,247,t);
		// Depart tangentially from each actual socket, avoiding an artificial
		// crossing of all 64 heads through the middle on the way up.
		float orbit=(float)Math.atan2(z,x)+k*.105f+.068f*(t-220);
		float radius=2.9f+.29f*k;
		p.set(Mth.lerp(ascent,p.x,radius*Mth.cos(orbit)),
				Mth.lerp(ascent,p.y,5.1f+.52f*k+.36f*Mth.sin(seed+t*.1f)),
				Mth.lerp(ascent,p.z,1.7f+radius*.65f*Mth.sin(orbit)));
		if (t<=247) return;
		// Leave a dark opening at the centre so the great eye can stare through it.
		float crown=ease(247+k%4,274,t);
		float arc=(i*PER_PILLAR+k)*Mth.TWO_PI/(8*PER_PILLAR)+.021f*(t-260);
		float flutter=(k%2==0?.42f:-.42f)+.16f*Mth.sin(t*.092f+seed);
		p.set(Mth.lerp(crown,p.x,(8.05f+flutter)*Mth.cos(arc)),
				Mth.lerp(crown,p.y,8.64f+(4.47f+flutter)*Mth.sin(arc)),
				Mth.lerp(crown,p.z,8.3f+.64f*Mth.sin(arc*3+seed)));
		if (t<=dive) return;
		float u=ease(dive,dive+28,t);
		float pull=ease(0,.58f,u);
		float twist=arc+u*5.24f;
		float width=(1-u)*(4.65f+.52f*Mth.sin(seed));
		p.set(Mth.lerp(pull,p.x,width*Mth.cos(twist)),
				Mth.lerp(pull,p.y,3.25f+(1-u)*(2.4f+1.74f*Mth.sin(twist))),
				Mth.lerp(pull,p.z,.56f*width*Mth.sin(twist)));
	}

	private void corner(Vector3f p,float x,float y,float z,float c,float s,float u,float v) {
		float a=x*c-y*s,b=x*s+y*c;
		out.addVertex(p.x+left.x*a+up.x*b+forward.x*z,p.y+left.y*a+up.y*b+forward.y*z,
				p.z+left.z*a+up.z*b+forward.z*z).setUv(u,v).setColor(tint);
	}
}
