package shouyun.codex.of.fate;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

/** The server only accepts a change to the book the player is still holding. */
public record SelectSpell(int slot, Spell previous, Spell choice) implements CustomPacketPayload {
	public static final Type<SelectSpell> TYPE = new Type<>(CodexOfFate.id("select_spell"));
	private static final StreamCodec<RegistryFriendlyByteBuf, SelectSpell> CODEC =
			StreamCodec.of((buf, msg) -> {
				buf.writeVarInt(msg.slot);
				buf.writeEnum(msg.previous);
				buf.writeEnum(msg.choice);
			}, buf -> new SelectSpell(buf.readVarInt(), buf.readEnum(Spell.class), buf.readEnum(Spell.class)));

	@Override public Type<SelectSpell> type() { return TYPE; }

	// Same priority as using an item when both hands hold a book.
	public static int heldSlot(Player player) {
		if (player.getMainHandItem().is(CodexOfFate.GRIMOIRE)) return player.getInventory().selected;
		return player.getOffhandItem().is(CodexOfFate.GRIMOIRE) ? Inventory.SLOT_OFFHAND : -1;
	}

	static void register() {
		PayloadTypeRegistry.playC2S().register(TYPE, CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TYPE, (msg, context) -> {
			var player = context.player();
			if (!player.isAlive() || player.isSpectator() || player.isUsingItem() || TravelCast.busy(player)
					|| msg.slot < 0 || msg.slot != heldSlot(player) || msg.previous == msg.choice) return;
			var book = player.getInventory().getItem(msg.slot);
			if (Spell.current(book) != msg.previous) return;
			msg.choice.select(book);
			player.inventoryMenu.broadcastChanges();
		});
	}
}
