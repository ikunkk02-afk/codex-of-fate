package shouyun.codex.of.fate.client;

import net.fabricmc.api.ClientModInitializer;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.WatchingGrimoireItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public class CodexOfFateClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ModMenuIcon.register();
		JudgmentEffects.register();
		RiteScene.register();
		MeteorEffects.register();
		RiftOptions.register();
		SpellWheel.register();
		ManaHud.register();
		TravelView.register();
		CastingHands.register();
		RestorationSeal.register();
		ReturningTerrain.register();
		RewindScene.register();
		RiftGesture.register();
		RiftRubble.register();
		RiftSplit.register();
		Deathmark.register();
		RiftImpact.register();
		CodexOfFate.GRIMOIRE.setRenderProvider(new GeoRenderProvider() {
			private GrimoireRenderer renderer;

			@Override
			public GeoItemRenderer<WatchingGrimoireItem> getGeoItemRenderer() {
				if (renderer == null) renderer = new GrimoireRenderer();
				return renderer;
			}
		});
	}
}
