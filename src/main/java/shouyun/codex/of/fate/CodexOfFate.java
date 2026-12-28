package shouyun.codex.of.fate;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

public class CodexOfFate implements ModInitializer {
	public static final String MOD_ID = "codex-of-fate";

	public static final ResourceLocation GRIMOIRE_ID = id("watching_grimoire");
	public static final WatchingGrimoireItem GRIMOIRE = Registry.register(
			BuiltInRegistries.ITEM, GRIMOIRE_ID, new WatchingGrimoireItem());
	public static final Item STAR_CORE = Registry.register(BuiltInRegistries.ITEM, id("star_core"),
			new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()
					.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)));

	@Override
	public void onInitialize() {
		Mana.register();
		TravelCast.register();
		SelectSpell.register();
		PayloadTypeRegistry.playS2C().register(Severance.TYPE, Severance.CODEC);
		EarthRift.register();
		Meteor.register();
		WatchersRite.register();
		PayloadTypeRegistry.playS2C().register(Judgment.TYPE, Judgment.CODEC);
		PayloadTypeRegistry.playS2C().register(Judgment.Marks.TYPE, Judgment.Marks.CODEC);
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries -> entries.accept(GRIMOIRE));
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
