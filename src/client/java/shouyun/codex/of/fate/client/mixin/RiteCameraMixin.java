package shouyun.codex.of.fate.client.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.RiteCamera;
import shouyun.codex.of.fate.client.MeteorCamera;
import shouyun.codex.of.fate.client.TravelView;
import shouyun.codex.of.fate.client.PassageCamera;

@Mixin(Camera.class)
abstract class RiteCameraMixin {
	@Shadow protected abstract void setPosition(Vec3 position);
	@Shadow protected abstract void setRotation(float yaw, float pitch);
	@Shadow private boolean detached;

	@Inject(method="setup", at=@At("TAIL"))
	private void codexOfFate$rite(BlockGetter level, Entity subject, boolean thirdPerson,
			boolean mirrored, float partial, CallbackInfo ci) {
		var camera = (Camera)(Object)this;
		var shot = thirdPerson ? null : RiteCamera.shot(camera, partial);
		boolean meteor = shot == null;
		if (meteor) shot = MeteorCamera.shot(camera, partial);
		if (shot == null) {
			var gate = PassageCamera.shot(camera, partial);
			if (gate != null) {
				setPosition(gate.position());
				setRotation(gate.yaw(), gate.pitch());
				gate.bank(camera);
				detached = gate.showPlayer();
			} else {
				Vec3 lowered = TravelView.lower(camera, partial);
				if (lowered != null) setPosition(lowered);
			}
			return;
		}
		setPosition(shot.position());
		setRotation(shot.yaw(), shot.pitch());
		if (meteor) MeteorCamera.roll(camera);
		detached = shot.showPlayer();
	}
}
