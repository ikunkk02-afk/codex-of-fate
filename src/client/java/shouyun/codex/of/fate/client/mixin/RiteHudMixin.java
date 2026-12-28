package shouyun.codex.of.fate.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import shouyun.codex.of.fate.client.RiteScene;
import shouyun.codex.of.fate.client.MeteorCamera;
import shouyun.codex.of.fate.client.MeteorEffects;
import shouyun.codex.of.fate.client.SpellWheel;
import shouyun.codex.of.fate.client.TravelView;

@Mixin(Gui.class)
abstract class RiteHudMixin {
	@WrapWithCondition(method="render", at=@At(value="INVOKE",
			target="Lnet/minecraft/client/gui/LayeredDraw;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"))
	private boolean codexOfFate$frame(LayeredDraw hud, GuiGraphics gui, DeltaTracker timer) {
		if (Minecraft.getInstance().screen instanceof SpellWheel) return false;
		if (TravelView.cinematic(timer.getGameTimeDeltaPartialTick(false))) return false;
		if (MeteorEffects.cinematic(timer.getGameTimeDeltaPartialTick(false))) {
			MeteorCamera.frame(gui, timer.getGameTimeDeltaPartialTick(false));
			return false;
		}
		float frame=RiteScene.frame(timer.getGameTimeDeltaPartialTick(false));
		if(frame<=0) return !RiteScene.settling();
		int w=gui.guiWidth(), h=gui.guiHeight(), bar=Math.round(h*.066f*frame);
		int shadow=((int)(136*frame)<<24)|0x11000a;
		gui.fillGradient(0,bar,w,bar+h/5,shadow,0x0011000a);
		gui.fillGradient(0,h-bar-h/5,w,h-bar,0x0011000a,shadow);
		gui.fill(0,0,w,bar,0xff000000);
		gui.fill(0,h-bar,w,h,0xff000000);
		return false;
	}
}
