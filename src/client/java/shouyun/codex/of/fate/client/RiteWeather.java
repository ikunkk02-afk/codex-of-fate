package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import static shouyun.codex.of.fate.client.RiteScene.ease;

/** Storm confined to the sanctuary. The ribbons are depth-tested against the ruin. */
final class RiteWeather {
	private static final ResourceLocation RAIN=ResourceLocation.withDefaultNamespace("textures/environment/rain.png");
	private static final int RED=OverlayTexture.pack(OverlayTexture.NO_WHITE_U,OverlayTexture.RED_OVERLAY_V);
	private final Matrix4f pose;
	private final VertexConsumer out;

	private RiteWeather(Matrix4f pose, VertexConsumer out) {
		this.pose=pose;
		this.out=out;
	}

	static void draw(Matrix4f pose,VertexConsumer out,float t,Vec3 camera,float gaze) {
		var weather=new RiteWeather(pose,out);
		if (t>57 && t<270) weather.drops(t,camera);
		if (t>=337 && t<447) weather.transfer(t,camera,gaze);
		for (int strike=12;strike<=42;strike+=10)
			if (t>=strike && t<strike+27) weather.sparks(t-strike,1.09f,false);
		if (t>=443 && t<470) weather.sparks(t-443,3.25f,true);
		if (t>428 && t<525) weather.embers(t);
	}

	private static int color(int rgb,float alpha) {
		return rgb | (int)(255*Math.clamp(alpha,0,1))<<24;
	}

	private void ribbon(float x,float y,float z,float u,float v,float w,float width,int a,int b) {
		out.addVertex(pose,x-width,y,z).setColor(a);
		out.addVertex(pose,x+width,y,z).setColor(a);
		out.addVertex(pose,u+width,v,w).setColor(b);
		out.addVertex(pose,u-width,v,w).setColor(b);
	}

	static float noise(int i) {
		int n=i*0x45d9f3b;
		n=(n^(n>>>16))*0x45d9f3b;
		return (n&65535)/65536f;
	}

	// The eight sockets are world-aligned, regardless of the player's approach.
	static final int[][] PILLARS={{3,8},{8,3},{8,-3},{3,-8},{-3,-8},{-8,-3},{-8,3},{-3,8}};

	static int firstPillar(float bearing) {
		return Math.floorMod(-Math.round(bearing/45),PILLARS.length);
	}

	// Start with the column in the tracking shot, then ignite opposite pairs in order.
	static int ignition(int index) {
		return 126+8*Math.floorMod(index-firstPillar(RiteScene.current.yaw),4);
	}

	// Older ruins have a brazier one block above the platform here.
	private static float pillarTop(ClientLevel world,BlockPos origin,int x,int z) {
		return world.getBlockState(origin.offset(x,4,z)).is(Blocks.CHISELED_POLISHED_BLACKSTONE)?5:1.45f;
	}

	static void pillars(Matrix4f pose,VertexConsumer out,float t,ClientLevel world,Vec3 altar) {
		if(t<107 || t>=543) return;
		var fx=new RiteWeather(pose,out);
		var origin=BlockPos.containing(altar);
		for(int i=0;i<8;i++) {
			int x=PILLARS[i][0],z=PILLARS[i][1];
			fx.ignite(x,z,pillarTop(world,origin,x,z),t,i);
		}
	}

	private void ignite(int x,int z,float top,float t,int index) {
		float age=t-ignition(index);
		if(age < -19) return;
		// Follow the floor and climb the inside face of the column, never its solid centre.
		for(int i=0;i<=56 && age<14;i++) {
			float u=i/56f, pulse=age+19*(1-u);
			if(pulse<0) break;
			float r=Math.min(1,u*1.5f)*.923f;
			float y=.18f+Math.max(0,3*u-2)*top;
			float s=(.055f+.13f*(1-ease(0,4,pulse)))*(1-ease(5,14,pulse));
			cube(x*r,y,z*r,s,pulse<3?0xffffef8d:0xffeb1835);
		}
		if(age<0) return;
		float fade=1-ease(517,543,t);
		// Solid voxel tongues. The roots stay anchored while the tips advect
		// upwards, shed sparks and curl independently on the eighth-block grid.
		float surge=1-.30f*ease(330,393,t)+.55f*ease(406,414,t)-.25f*ease(414,438,t);
		float strength=ease(0,6,age)*fade*surge*(1+.45f*(1-ease(6,16,age)));
		float clock=(float)Math.floor(age*.68f)*.36f+index*2.1f;
		for(int k=0;k<7;k++) {
			float a=k*2.4f+index;
			float r=k==0?0:.38f;
			float height=(k==0?3.15f:1.5f+.67f*Mth.sin(a+clock))*strength;
			int count=k==0?15:10;
			for(int j=0;j<count;j++) {
				float u=(float)j/count;
				float drift=u*(.18f+.24f*Mth.sin(a-clock+u*6));
				float dx=r*Mth.cos(a)+drift*Mth.sin(clock-u*4);
				float dz=r*Mth.sin(a)+drift*Mth.cos(clock-u*4);
				float s=(k==0?.86f:.51f)*(1-.79f*u)*strength;
				float v=u+.1f*Mth.sin(a+clock-u*5);
				int tint=v<.07f?0xffffc152:v<.24f?0xffff5123:v<.59f?0xffff1922:v<.81f?0xffed0325:0xffa30730;
				cube(x+Math.round(dx*8)/8f,top+height*u,z+Math.round(dz*8)/8f,s,tint);
			}
		}
		for(int j=0;j<22;j++) {
			float u=(age*.026f+noise(j+index*37))%1;
			float a=j*2.4f+u*3, r=.48f+u*.57f;
			cube(x+r*Mth.cos(a),top+u*4.3f*strength,z+r*Mth.sin(a),
					(.045f+.13f*noise(j+19))*(1-u*.65f)*strength,j%4==0?0xffffc049:0xffff1733);
		}
	}

	static void rainLayer(WorldRenderContext ctx,Matrix4f pose,float t,Vec3 camera) {
		if(t<=57 || t>=270) return;
		var rain=ctx.consumers().getBuffer(RenderType.entityTranslucentEmissive(RAIN,false));
		new RiteWeather(pose,rain).rain(t,camera);
	}

	private void tex(float x,float y,float z,float u,float v,int tint,int overlay) {
		out.addVertex(pose,x,y,z).setColor(tint).setUv(u,v).setOverlay(overlay)
				.setLight(LightTexture.FULL_BRIGHT).setNormal(0,1,0);
	}

	private void cube(float x,float y,float z,float size,int tint) {
		if(size<.008f) return;
		float s=size*.5f,l=x-s,r=x+s,b=y-s,h=y+s,n=z-s,f=z+s;
		for(int i=0;i<2;i++) {
			float a=i==0?l:r,c=i==0?b:h,d=i==0?n:f;
			out.addVertex(pose,a,b,n).setColor(tint); out.addVertex(pose,a,b,f).setColor(tint);
			out.addVertex(pose,a,h,f).setColor(tint); out.addVertex(pose,a,h,n).setColor(tint);
			out.addVertex(pose,l,c,n).setColor(tint); out.addVertex(pose,r,c,n).setColor(tint);
			out.addVertex(pose,r,c,f).setColor(tint); out.addVertex(pose,l,c,f).setColor(tint);
			out.addVertex(pose,l,b,d).setColor(tint); out.addVertex(pose,r,b,d).setColor(tint);
			out.addVertex(pose,r,h,d).setColor(tint); out.addVertex(pose,l,h,d).setColor(tint);
		}
	}

	private static float rainAmount(float t) {
		return ease(57,81,t)*(1-ease(231,270,t));
	}

	// Use the game's rain texture for fine distant streaks. The red overlay warms
	// its blue-grey pixels without changing the weather or the source texture.
	private void rain(float t,Vec3 camera) {
		float wet=rainAmount(t);
		for(int i=0;i<81;i++) {
			float x=(i%9-4)*2.9f+noise(4*i+1)-.5f;
			float z=(i/9-4)*2.9f+noise(4*i+2)-.5f;
			float dx=x-(float)camera.x,dz=z-(float)camera.z;
			float distance=Mth.sqrt(dx*dx+dz*dz);
			if(distance<3.5f || x*x+z*z<7) continue;
			float width=.88f/distance, a=dz*width,b=-dx*width;
			float v=noise(4*i+3)-t*(.049f+.023f*noise(4*i+4));
			int tint=color(0xff192d,wet*.72f*ease(3.5f,6,distance));
			tex(x-a,.16f,z-b,0,v,tint,RED);
			tex(x+a,.16f,z+b,1,v,tint,RED);
			tex(x+a+1.42f,20,z+b,1,v-2,tint,RED);
			tex(x-a+1.42f,20,z-b,0,v-2,tint,RED);
		}
	}

	// A few brighter drops hit the altar and break into two tiny arcs.
	private void drops(float t,Vec3 camera) {
		float wet=rainAmount(t);
		for (int i=0;i<360;i++) {
			float x=noise(7*i+1)*22-11,z=noise(7*i+2)*22-11;
			float radius=x*x+z*z;
			if (radius<1.4f || (x-camera.x)*(x-camera.x)+(z-camera.z)*(z-camera.z)<3.8) continue;
			float speed=.59f+noise(7*i+3)*.29f;
			float cycle=18/speed;
			float age=(t+cycle*noise(7*i+4))%cycle;
			float y=.16f+(cycle-age)*speed;
			float alpha=wet*(.58f+noise(7*i+5)*.36f);
			float w=.011f+.01f*noise(7*i+6);
			float px=x+.075f*y;
			ribbon(px,y,z,px+.055f,y+speed,z,w,color(i%3==0?0xff2736:0xd30928,alpha),color(0x790520,0));
			if(age>4 || radius>72 || i%3!=0) continue;
			float u=age*.25f;
			for(int side=-1;side<=1;side+=2) {
				float a=i*2.4f+side*.31f;
				float r=side*u*.26f, h=.17f+u*(1-u)*(side==1?.66f:.44f);
				float sx=x+r*Mth.cos(a),sz=z+r*Mth.sin(a);
				ribbon(sx,h,sz,sx-.029f*side,h+.045f,sz,.024f*(1-u),
						color(0xd60021,alpha*(1-u)),color(0xff533f,alpha*(1-u)));
			}
		}
	}

	// Project the sky shader's pupil onto a virtual plane so the streams meet
	// the moving iris, even if the player steps sideways during the ritual.
	static Vec3 pupil(Vec3 camera,float gaze) {
		return camera.add(-9.1f*Mth.sin(.46f*gaze),6.36,12);
	}

	private void transfer(float t,Vec3 camera,float gaze) {
		var pupil=pupil(camera,gaze);
		float ex=(float)pupil.x,ey=(float)pupil.y,ez=(float)pupil.z;
		float charge=ease(347,402,t)*(1-ease(407,430,t));
		for(int i=0;i<Penitents.SITES.length;i++) {
			var mob=Penitents.SITES[i];
			float age=t-337-mob.delay();
			if(age<0 || age>66) continue;
			float sx=mob.x()+.43f*Mth.sin(mob.yaw()),sy=1.34f*mob.scale(),sz=mob.z()+.43f*Mth.cos(mob.yaw());
			float ash=ease(0,12,age)*(1-ease(46,66,age));
			for(int j=0;j<13;j++) {
				float u=(noise(121*j+i)+age*.026f)%1;
				float a=j*2.4f+u*5, r=.46f*(1-u);
				cube(sx+r*Mth.cos(a),sy+1.47f*u-.52f,sz+r*Mth.sin(a),
						ash*(.022f+noise(j)*.047f),j%4==0?0xffffc382:0xfffd1531);
			}
		}
		// A bright pulse rolls out through the ring as the eye discharges.
		float burst=ease(405,425,t);
		if(burst>0 && burst<1) {
			for(int i=0;i<142;i++) {
				float a=Mth.TWO_PI*i/142;
				float r=burst*6;
				cube(ex+r*Mth.cos(a),ey+r*Mth.sin(a),ez,.16f*(1-burst),0xffffde84);
			}
		}
		if(charge>0) {
			for(int i=0;i<78;i++) {
				float a=i*2.4f+t*.24f;
				float r=(.25f+noise(i)*1.2f)*(1-.82f*charge);
				cube(ex+r*Mth.cos(a),ey+r*Mth.sin(a),ez+.45f*Mth.cos(a*3),
						charge*(.06f+noise(77+i)*.17f),i%2==0?0xffff5a28:0xffffed97);
			}
		}
	}

	private void embers(float t) {
		float pulse=ease(428,451,t)*(1-ease(503,525,t));
		float y=RiteBook.height(t);
		for(int i=0;i<68;i++) {
			float u=(noise(i+1)+t*.017f)%1;
			float a=i*2.4f+t*.053f;
			float r=.92f+noise(i*3)*.56f;
			float x=Mth.cos(a)*r, h=y+3.6f*u-.9f, d=Mth.sin(a)*r;
			if (d<0 && Math.abs(x)<.63f) continue;
			float s=(.008f+.018f*noise(i+33))*Mth.sin(u*Mth.PI);
			ribbon(x,h-s*3,d,x,h+s,d,s,color(0xffaa36,0),color(0xffedab,pulse));
		}
	}

	// Heated fragments leave the point of impact on ballistic arcs. Stretch
	// the leading edge along the instantaneous velocity, then cool the tail.
	private void sparks(float age,float height,boolean gold) {
		for (int i=0;i<(gold?112:61);i++) {
			float life=12+15*noise(i+37), u=age/life;
			if (u>=1) continue;
			float angle=i*2.39996f, speed=(gold?4:6)*(.33f+noise(2*i));
			float x=speed*Mth.cos(angle), z=speed*Mth.sin(angle);
			float rise=(gold?5:9)*noise(3*i+21);
			float h=height+u*rise*(1-u)-height*u*u;
			float back=Math.min(u,.085f*(1-u));
			float y=h-back*(rise-2*u*(height+rise));
			int tint=gold?0xffad2e:0xff1932;
			float w=(.008f+.023f*noise(i+19))*(1-u);
			ribbon(x*(u-back),y,z*(u-back),x*u,h,z*u,w,color(tint,.1f),color(tint,.85f));
			cube(x*u,h,z*u,w*1.6f,i%3==0?0xfffff5c7:gold?0xffffb43d:0xffff5a21);
		}
	}
}
