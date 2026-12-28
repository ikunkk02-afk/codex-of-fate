package shouyun.codex.of.fate.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.MeteorCamera;

@Mixin(SectionOcclusionGraph.class)
abstract class MeteorDepthMixin {
	// The graph expands on a worker. Publish an immutable snapshot from the render thread.
	@Unique private volatile BlockPos codexOfFate$grid;

	@Inject(method="update", at=@At("HEAD"), require=0)
	private void codexOfFate$camera(CallbackInfo ci) {
		var center = MeteorCamera.gridCenter();
		codexOfFate$grid = center == null ? null : BlockPos.containing(center);
	}

	// Keep the graph's horizontal clipping circle inside the grid even from the rim.
	@ModifyVariable(method="isInViewDistance", at=@At("HEAD"), argsOnly=true, ordinal=0, require=0)
	private BlockPos codexOfFate$origin(BlockPos original) {
		var center = codexOfFate$grid;
		return center == null ? original : center;
	}

	// The normal vertical cutoff can discard the crater bottom when the camera climbs above
	// the build limit. Keep the horizontal render distance and the section grid unchanged.
	@ModifyExpressionValue(method="getRelativeFrom", at=@At(value="INVOKE",
			target="Lnet/minecraft/client/renderer/ViewArea;getViewDistance()I"), require=0)
	private int codexOfFate$verticalRange(int original) {
		return codexOfFate$grid != null ? Math.max(48,original) : original;
	}
}
