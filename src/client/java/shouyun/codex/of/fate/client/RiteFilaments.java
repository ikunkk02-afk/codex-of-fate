package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import static shouyun.codex.of.fate.client.RiteScene.ease;
import static shouyun.codex.of.fate.client.RiteWeather.noise;

/** Contiguous strips. Across each strip the seal shader shades a white core and a soft falloff. */
final class RiteFilaments {
	private final BufferBuilder out;
	private final Matrix4f local;
	private float px,py,pz,nx,ny,power;

	RiteFilaments(BufferBuilder out,Matrix4f local) {
		this.out=out;
		this.local=local;
	}

	private void point(boolean first,float x,float y,float z,float dx,float dy,float energy) {
		if (!first) {
			out.addVertex(local,px-nx,py-ny,pz).setUv(15,power);
			out.addVertex(local,px+nx,py+ny,pz).setUv(17,power);
			out.addVertex(local,x+dx,y+dy,z).setUv(17,energy);
			out.addVertex(local,x-dx,y-dy,z).setUv(15,energy);
		}
		px=x; py=y; pz=z; nx=dx; ny=dy; power=energy;
	}

	void lightning(float t,boolean dim) {
		for(int i=0;i<4;i++) {
			float age=t-12-i*10;
			if(age>=-2 && age<18) bolt(age,i,dim);
		}
	}

	private void bolt(float age,int index,boolean dim) {
		int seed=index*191;
		float energy=(dim?.51f:1)*ease(-2,0,age)*(1-ease(3,18,age));
		float azimuth=index*2.4f+.28f;
		float x=0,z=0,slope=0;
		for (int i=0;i<=144;i++) {
			float y=1.09f+i*.1875f;
			// Each stepped leader descends along a separate azimuth to the same stone.
			float reach=(y-1)*(.42f+.12f*index);
			float dx=reach*Mth.cos(azimuth), dz=reach*Mth.sin(azimuth);
			if (age<0 && y<1-age*11) continue;
			if (i%5==0) slope=i==0?.38f:i==5?-.78f:1.64f*(noise(seed+i)-.5f)-x*.36f;
			if (i>0) {
				x+=.1875f*slope+.136f*(noise(seed+i+3)-.5f);
				z+=.12f*(noise(seed+i+31)-.5f)-.055f*z;
			}
			float width=(.37f+.17f*noise(i+seed+8))*(.57f+.43f*energy);
			point(i==0 || age<0 && y-.1875f<1-age*11,x+dx,y,z+dz,width,0,energy);
			if (i%7==3) {
				float bx=x+dx,by=y,bz=z+dz,side=i%2==0?1:-1;
				for (int j=0;j<=19;j++) {
					float fade=1-j/19f;
					point(j==0,bx,by,bz,.084f*fade,-side*.16f*fade,energy*(.32f+.59f*fade));
					bx+=side*(.0625f+.13f*noise(seed+i+j));
					by+=.12f+.29f*(noise(i*19+j)-.5f);
					bz+=.2f*(noise(seed+i+j+73)-.5f);
				}
				point(true,x+dx,y,z+dz,width,0,energy);
			}
		}
	}

	// Every victim has a strand. Stagger the moving front and let the tail
	// detach from each chest as the body collapses, then return the charge.
	void harvest(float t,Vec3 camera,float gaze) {
		Vec3 eye=RiteWeather.pupil(camera,gaze);
		for (int i=0;i<Penitents.SITES.length;i++) {
			var site=Penitents.SITES[i];
			float age=t-337-site.delay();
			if (age<0 || age>=60) continue;
			float x=site.x()+.43f*Mth.sin(site.yaw()),z=site.z()+.43f*Mth.cos(site.yaw());
			stream(x,1.34f*site.scale(),z,(float)eye.x,(float)eye.y,(float)eye.z,age,i,false);
		}
		if(t>406 && t<446) for(int i=0;i<3;i++)
			stream((float)eye.x,(float)eye.y,(float)eye.z,0,3.25f,0,t-406,i,true);
	}

	private void stream(float x,float y,float z,float ex,float ey,float ez,float age,int i,boolean gold) {
		float head=ease(0,gold?14:21,age),tail=gold?ease(24,40,age):ease(42,60,age);
		int steps=gold?58:30;
		for (int j=0;j<=steps;j++) {
			float u=Mth.lerp(j/(float)steps,tail,head), bow=Mth.sin(u*Mth.PI);
			float a=age*.16f-u*10+i*2.39996f;
			float bend=gold?(i==0?0:.72f*Mth.cos(a)):x*.17f+.25f*Mth.cos(a);
			float px=Mth.lerp(u,x,ex)+bow*bend;
			float py=Mth.lerp(u,y,ey)+bow*(gold?.28f*Mth.sin(a):1.38f+.32f*Mth.sin(a));
			float pz=Mth.lerp(u,z,ez)+bow*(gold?.68f:.82f)*Mth.sin(a);
			float pulse=Mth.cos(u*26-age*.76f+i);
			float size=(gold?(i==0?.56f:.27f):.101f)*(.89f+.38f*pulse)*Math.min(1,(head-tail)*5);
			float glow=gold?(i==0?-1.5f:-.92f):(.57f+.18f*pulse)*(1-.63f*ease(.76f,1,u));
			point(j==0,px,py,pz,size,.24f*size*Mth.cos(a),glow);
		}
	}

	// Two spirals peel off the aureole and follow the book to the hand.
	void delivery(float t,Vec3 eye) {
		float fade=ease(504,512,t)*(1-ease(532,540,t));
		for (int i=0;i<2;i++) {
			for (int j=0;j<=56;j++) {
				float u=j/56f, past=t-(1-u)*13;
				Vec3 pos=RiteBook.position(past,eye);
				float r=(1.19f-.72f*u)*(1-.77f*ease(513,539,past));
				float a=(t-504)*.24f+u*4.4f+i*Mth.PI;
				float c=Mth.cos(a),s=Mth.sin(a),w=.144f*Mth.sin(u*Mth.PI);
				point(j==0,(float)pos.x+r*c,(float)pos.y+r*s,(float)pos.z+.4f*(1-u),w*c,w*s,-fade);
			}
		}
	}
}
