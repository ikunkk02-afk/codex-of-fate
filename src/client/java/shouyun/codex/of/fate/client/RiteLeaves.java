package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import shouyun.codex.of.fate.CodexOfFate;

import static shouyun.codex.of.fate.client.RiteScene.ease;
import static shouyun.codex.of.fate.client.RiteWeather.noise;

/** Two counterpoised fans of loose pages curl into the binding. */
final class RiteLeaves {
	private static final ResourceLocation INK=CodexOfFate.id("textures/restore/rift_leaves.png");
	private RiteLeaves() {}

	static void draw(WorldRenderContext ctx,float t,int side) {
		if (t<=412 || t>=459) return;
		var buffer=ctx.consumers().getBuffer(RenderType.entityCutoutNoCull(INK));
		var pose=ctx.matrixStack();
		for (int i=0;i<12;i++) {
			float begin=412+i*1.37f;
			float end=440+i*1.63f;
			if (t<=begin || t>=end) continue;
			float u=(t-begin)/(end-begin);
			float angle=(i%2)*Mth.PI+.67f*i+u*3.92f;
			float size=ease(0,.24f,u)*(1-ease(.67f,1,u))*(.58f+.36f*noise(i+111));
			float r=(2.4f+.58f*noise(i+9))*(1-ease(.16f,1,u));
			float x=r*Mth.cos(angle), y=r*Mth.sin(angle)*.74f;
			float depth=.68f*r*Mth.sin(angle*2+i*.35f);
			pose.pushPose();
			pose.translate(0,3.25,0);
			pose.mulPose(Axis.YP.rotation(-.72f*side));
			pose.translate(x,y,depth);
			pose.mulPose(Axis.ZP.rotation(angle+.56f));
			pose.mulPose(Axis.YP.rotation(.94f*Mth.sin(angle*2+i)+.33f));
			pose.mulPose(Axis.XP.rotation(.54f*Mth.sin(9*u+i)));
			pose.scale(size,size,size);
			sheet(buffer,pose.last().pose(),i%6,1.32f*Mth.cos(angle*2.6f+i));
			pose.popPose();
		}
	}

	private static void sheet(VertexConsumer out,Matrix4f matrix,int cell,float curl) {
		// Integrate the angle of each strip so the sheet bends without stretching its ink.
		float x=-.32f,z=0;
		for (int k=0;k<8;k++) {
			float slope=curl*(k-3.5f)/7;
			float nextX=x+.08f*Mth.cos(slope), nextZ=z+.08f*Mth.sin(slope);
			for (int corner=0;corner<4;corner++) {
				boolean far=corner==1 || corner==2;
				int bottom=corner<2?1:0;
				float u=(cell%2+(k+(far?1:0))*.125f)*.5f;
				out.addVertex(matrix,far?nextX:x,.416f-.832f*bottom,far?nextZ:z)
						.setColor(-1).setUv(u,(cell/2+bottom)/3f)
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
						.setNormal(0,1,0);
			}
			x=nextX;
			z=nextZ;
		}
	}
}
