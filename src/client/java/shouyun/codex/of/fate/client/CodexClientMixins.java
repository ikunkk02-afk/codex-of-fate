package shouyun.codex.of.fate.client;

import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Select render hooks before Mixin validates injection points in overwritten methods. */
public final class CodexClientMixins implements IMixinConfigPlugin {
	private boolean sodium;

	@Override public void onLoad(String mixinPackage) {
		sodium = FabricLoader.getInstance().isModLoaded("sodium");
	}

	@Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (mixinClassName.endsWith(".SodiumMeteorViewMixin")) return sodium;
		// Sodium replaces setupRender and owns terrain culling. It follows the camera
		// directly, so neither the vanilla ViewArea nor its occlusion graph needs moving.
		return !sodium || !(mixinClassName.endsWith(".MeteorViewMixin")
				|| mixinClassName.endsWith(".MeteorDepthMixin"));
	}

	@Override public String getRefMapperConfig() { return null; }
	@Override public List<String> getMixins() { return null; }
	@Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
	@Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
	@Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
