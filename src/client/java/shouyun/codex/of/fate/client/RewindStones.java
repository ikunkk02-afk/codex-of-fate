package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.ReturningBlocks;
import shouyun.codex.of.fate.Rewind;

import static shouyun.codex.of.fate.client.RiteScene.ease;
import static shouyun.codex.of.fate.client.RiteWeather.noise;

/** Surface samples, in impact-relative metres. A single atlas pass draws the
 * solid debris, followed by a depth-tested pass of curved wakes and sparks. */
final class RewindStones {
	private static ShaderInstance rock, wake;
	private final List<Stone> flying = new ArrayList<>();
	private final Matrix4f model = new Matrix4f();
	private final Vector3f point = new Vector3f(), tail = new Vector3f(), side = new Vector3f();
	private final Vector3f previous = new Vector3f(), normal = new Vector3f();
	Stone hero;

	static void register() {
		CoreShaderRegistrationCallback.EVENT.register(ctx -> {
			ctx.register(CodexOfFate.id("rewind_stone"),DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,s -> rock=s);
			ctx.register(CodexOfFate.id("rewind_wake"),DefaultVertexFormat.POSITION_TEX_COLOR,s -> wake=s);
		});
	}

	static final class Stone {
		final float x,y,z,r,angle,twist,lift,source,scale,spin,delay;
		final int seed, born, tint;
		final boolean deep, gold;
		final BlockState state;

		Stone(ReturningBlocks.Cell cell, Rewind msg, boolean lead) {
			var d = cell.pos().getCenter().subtract(msg.focus());
			x=(float)d.x; y=(float)d.y; z=(float)d.z;
			r=(float)d.horizontalDistance();
			angle=(float)Math.atan2(z,x);
			born=msg.tick();
			seed=Long.hashCode(cell.pos().asLong()^msg.cast())*131;
			gold = lead || noise(seed+6)<.28;
			deep = !lead && noise(seed+4)<.37;
			delay = lead ? 0 : noise(seed+12)*17;
			twist = (deep ? 2.5f : .34f) + noise(seed+3)*(deep ? 4 : 1.25f);
			lift = (deep ? 26 : 32) + 72*noise(seed+2);
			source = deep ? 5+14*noise(seed+5) : 148+68*noise(seed+5);
			spin = (.6f+noise(seed+9)*2.3f)*(noise(seed+7)>.5 ? 1 : -1);
			float size = noise(seed+1);
			scale = lead ? 5.7f : .32f+.9f*size+2.9f*size*size*size*size*size*size*size*size;
			var original = cell.state();
			// An exposed surface can be a plant or water. Its earth travels as stone
			// dust, without leaking the states of buried ores or block entities.
			state = original.getRenderShape()==RenderShape.MODEL && original.canOcclude()
					&& !original.hasBlockEntity() && noise(seed+8)<.48 && !lead ? original :
					switch (Math.floorMod(seed,5)) {
						case 0 -> Blocks.DEEPSLATE.defaultBlockState();
						case 1 -> Blocks.TUFF.defaultBlockState();
						case 2 -> Blocks.BASALT.defaultBlockState();
						default -> Blocks.STONE.defaultBlockState();
					};
			tint = state.is(Blocks.GRASS_BLOCK) ? 0x92cb68 : 0xffffff;
		}

		float u(float t) { return Math.clamp((t-born-delay)/(Rewind.FLIGHT-delay),0,1); }

		void at(float t, Vector3f out) {
			float u=u(t);
			// Reverse ballistic arcs from across the valley, interleaved with a
			// helical updraft from below. The last tangent points down into the socket.
			float w = u*u*(3-2*u);
			float phase = deep ? ease(.34f,.97f,u) : w;
			float a = angle+twist*(1-w);
			float length = r+(source-r)*(1-phase);
			if (deep) length += (10+14*noise(seed+37))*Mth.sin(u*Mth.PI);
			float altitude = deep ? -136+163*ease(0,.66f,u) : 14+29*noise(seed+19);
			float h = Mth.lerp(w,altitude,y) + lift*4*u*(1-u)*(deep ? .55f : 1f);
			if (u>=1) out.set(x,y,z);
			else out.set(length*Mth.cos(a),h,length*Mth.sin(a));
		}

		Vec3 position(float t) {
			var p = new Vector3f();
			at(t,p);
			return new Vec3(p);
		}
	}

	void add(Rewind msg) {
		int stride = switch (Minecraft.getInstance().options.particles().get()) {
			case ALL -> 1;
			case DECREASED -> 2;
			case MINIMAL -> 5;
		};
		for (int i=0;i<msg.cells().size() && flying.size()<8200;i+=stride) {
			var cell=msg.cells().get(i);
			boolean lead = hero==null && msg.tick()>=83 && msg.tick()<=95
					&& Math.abs(cell.pos().getY()-msg.focus().y)<32;
			var piece=new Stone(cell,msg,lead);
			if (lead) hero=piece;
			flying.add(piece);
		}
	}

	void expire(float t) {
		flying.removeIf(p -> t>p.born+Rewind.FLIGHT+5);
	}

	private static TextureAtlasSprite sprite(BlockState state) {
		return Minecraft.getInstance().getBlockRenderer().getBlockModel(state).getParticleIcon();
	}

	void draw(WorldRenderContext ctx, RewindScene scene, float t) {
		if (rock==null || wake==null) return;
		var eye=new Vector3f(ctx.camera().getPosition().subtract(scene.focus).toVector3f());
		if (eye.lengthSquared()>520*520) return;
		var view = ctx.camera().getLookVector();
		var transform = new Matrix4f(ctx.projectionMatrix()).mul(ctx.positionMatrix()).translate(-eye.x,-eye.y,-eye.z);
		float power = Minecraft.getInstance().options.screenEffectScale().get().floatValue();
		float split = ease(53,68,t);
		float fade = scene.guide == null ? .55f : 1;
		var previousShader=RenderSystem.getShader();
		int texture=RenderSystem.getShaderTexture(0);
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(true);
		RenderSystem.disableCull();
		RenderSystem.disableBlend();
		try {
			RenderSystem.setShaderTexture(0,TextureAtlas.LOCATION_BLOCKS);
			var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
			var shard=sprite(Blocks.DEEPSLATE.defaultBlockState());
			for (var p:flying) {
				float u=p.u(t);
				if (u<=0) continue;
				p.at(t,point);
				float distance=point.distance(eye);
				if (distance>375 || !front(eye,view,point,9)) continue;
				float turning=1-ease(.27f,.995f,u);
				float clear=ease(p.scale*.86f,p.scale*1.7f,distance);
				float s=clear*split*ease(0,.17f,u)*(1-ease(Rewind.FLIGHT,Rewind.FLIGHT+4,t-p.born))
						*Mth.lerp(ease(.79f,1,u),p.scale,1)*fade;
				if (p!=hero) s*=1-.27f*ease(175,240,t)*(1-ease(.93f,1,u));
				if (s<.04f || s<distance*.0028f) continue;
				model.translation(point).rotateYXZ(p.spin*turning*3.4f, p.twist*turning, 2.8f*turning);
				model.scale(.5f*s,.5f*s*(1-.22f*turning),.5f*s*(1+.25f*turning));
				float glow=power*turning;
				cube(b,sprite(p.state),p.tint,glow,p.gold);
				if (p.scale>2.4f && turning>.05f && distance<155) {
					model.translate(.67f,.63f,-.35f).scale(.64f*turning,.72f*turning,.65f*turning);
					cube(b,shard,0xffffff,glow,!p.gold);
				}
			}
			flush(b,rock,transform);
			if (power<=0) return;
			RenderSystem.depthMask(false);
			RenderSystem.enableBlend();
			RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
			var light=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
			for (var p:flying) {
				float u=p.u(t);
				if (u<=0 || (p.scale<1.14f && (p.seed&3)!=0)) continue;
				p.at(t,point);
				if (!front(eye,view,point,18)) continue;
				float distance=point.distance(eye);
				float strength=split*power*fade*ease(p.scale,3*p.scale,distance)*ease(0,.24f,u)
						*(1-ease(205,310,distance));
				strength*=1-.46f*ease(173,226,t);
				if (strength<.02f) continue;
				int rgb=p.gold ? 0xffbf51 : 0x36ffec;
				if (u>.89f) {
					float spark=strength*ease(.89f,1,u)*(1-ease(Rewind.FLIGHT,Rewind.FLIGHT+5,t-p.born));
					star(light,ctx,point,1.23f*p.scale,rgb,spark);
				}
				if (u>=1) continue;
				float width=(.11f+p.scale*.21f)*(1-ease(.88f,1,u));
				int segments=p==hero ? 9 : p.scale>2 ? 4 : 2;
				float span=p==hero ? 9 : p.scale>2 ? 5.4f : 3.6f;
				previous.set(point);
				for (int i=1;i<=segments;i++) {
					p.at(t-span*i/segments,tail);
					strip(light,eye,previous,tail,width,rgb,strength*(p==hero ? 1 : .67f),
							(i-1f)/segments,(float)i/segments);
					previous.set(tail);
				}
			}
			dust(light,ctx,t,power*fade,eye,view);
			flush(light,wake,transform);
		} finally {
			RenderSystem.setShaderTexture(0,texture);
			RenderSystem.setShader(() -> previousShader);
			RenderSystem.defaultBlendFunc();
			RenderSystem.depthMask(true);
			RenderSystem.enableCull();
			RenderSystem.disableBlend();
		}
	}

	private static boolean front(Vector3f eye,Vector3f view,Vector3f p,float margin) {
		return (p.x-eye.x)*view.x+(p.y-eye.y)*view.y+(p.z-eye.z)*view.z > -margin;
	}

	private static void flush(BufferBuilder b, ShaderInstance shader, Matrix4f transform) {
		var mesh=b.build();
		if (mesh==null) return;
		shader.safeGetUniform("Transform").set(transform);
		RenderSystem.setShader(() -> shader);
		BufferUploader.drawWithShader(mesh);
	}

	private void cube(BufferBuilder b,TextureAtlasSprite tex,int tint,float glow,boolean gold) {
		for(int face=0;face<6;face++) {
			switch(face) {
				case 0 -> normal.set(1,0,0);
				case 1 -> normal.set(-1,0,0);
				case 2 -> normal.set(0,1,0);
				case 3 -> normal.set(0,-1,0);
				case 4 -> normal.set(0,0,1);
				default -> normal.set(0,0,-1);
			}
			model.transformDirection(normal).normalize();
			float shade=.61f+.19f*normal.x+.26f*normal.y-.14f*normal.z;
			int red=(int)((tint>>16&255)*shade),green=(int)((tint>>8&255)*shade),blue=(int)((tint&255)*shade);
			int light=(int)(126*glow)+(gold?128:0);
			for(int k=0;k<4;k++) {
				int u=k==1||k==2 ? 1 : -1, v=k<=1 ? 1 : -1, f=face%2==0 ? 1 : -1;
				int x=face<2 ? f : u, y=face/2==1 ? f : v, z=face>=4 ? f : face<2 ? u : v;
				b.addVertex(model,x,y,z).setColor(red,green,blue,light)
						.setUv(u<0 ? tex.getU0() : tex.getU1(),v>0 ? tex.getV0() : tex.getV1()).setUv2(u,v);
			}
		}
	}

	private void strip(BufferBuilder b,Vector3f eye,Vector3f a,Vector3f end,float width,int rgb,float strength,float u,float v) {
		side.set(end).sub(a).cross(normal.set(eye).sub(a));
		if (side.lengthSquared()<.000001f) return;
		side.normalize(width);
		int color=(int)(strength*255)<<24|rgb;
		b.addVertex(a.x-side.x,a.y-side.y,a.z-side.z).setUv(-1,u).setColor(color);
		b.addVertex(a.x+side.x,a.y+side.y,a.z+side.z).setUv(1,u).setColor(color);
		b.addVertex(end.x+side.x,end.y+side.y,end.z+side.z).setUv(1,v).setColor(color);
		b.addVertex(end.x-side.x,end.y-side.y,end.z-side.z).setUv(-1,v).setColor(color);
	}

	private void star(BufferBuilder b,WorldRenderContext ctx,Vector3f p,float size,int rgb,float alpha) {
		if (alpha<.01f) return;
		int color=Math.min(255,(int)(alpha*255))<<24|rgb;
		model.translation(p).rotate(ctx.camera().rotation()).scale(size);
		b.addVertex(model,-1,-1,0).setUv(3,-1).setColor(color);
		b.addVertex(model, 1,-1,0).setUv(5,-1).setColor(color);
		b.addVertex(model, 1, 1,0).setUv(5,1).setColor(color);
		b.addVertex(model,-1, 1,0).setUv(3,1).setColor(color);
	}

	private void dust(BufferBuilder b, WorldRenderContext ctx,float t,float power,Vector3f eye,Vector3f look) {
		float force=power*ease(55,78,t)*(1-ease(284,320,t))*(.58f-.43f*ease(190,242,t));
		float close=ease(127,281,t);
		int count=switch(Minecraft.getInstance().options.particles().get()) {
			case ALL -> 1800;
			case DECREASED -> 850;
			case MINIMAL -> 240;
		};
		for(int i=0;i<count;i++) {
			float life=(noise(i+15)+.011f*t)%1;
			float a=i*2.4f-1.95f*life-.016f*t;
			float r=(12+127*noise(i+202))*(1-.85f*life)*(1-.78f*close);
			float h=-121+217*life+62*noise(i+6);
			float rise=ease(249,Rewind.LAST+10,t);
			r+=rise*noise(i+632)*26+ease(Rewind.LAST,323,t)*noise(i+632)*125;
			h=Mth.lerp(rise,h,11+life*42);
			point.set(r*Mth.cos(a),h,r*Mth.sin(a));
			if (!front(eye,look,point,1)) continue;
			float size=.4f+1.12f*noise(i*31);
			star(b,ctx,point,size,i%3==0 ? 0x73fdff : 0xffcf62,force*Mth.sin(life*Mth.PI));
		}
	}
}
