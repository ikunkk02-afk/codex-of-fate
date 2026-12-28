package shouyun.codex.of.fate.client.mixin;

import java.io.File;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shouyun.codex.of.fate.client.PunchyPack;

@Mixin(Options.class)
abstract class PunchyPackMixin {
	@Shadow public List<String> resourcePacks;

	// Options are populated, but Minecraft has not scanned the pack directory yet.
	@Inject(method = "<init>", at = @At("RETURN"))
	private void codexOfFate$installPack(Minecraft client, File gameDir, CallbackInfo ci) {
		resourcePacks = PunchyPack.install(client.getResourcePackDirectory(), resourcePacks);
	}
}
