package shouyun.codex.of.fate;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** The client reports key edges only. The server picks the target and owns all cast timers. */
public record TravelCast(Action action, int slot) implements CustomPacketPayload {
	public enum Action { HOLD, RELEASE, OPEN, RETURN }
	public static final Type<TravelCast> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CodexOfFate.MOD_ID, "travel"));
	static final StreamCodec<RegistryFriendlyByteBuf, TravelCast> CODEC = StreamCodec.of((b, cast) -> {
		b.writeEnum(cast.action);
		b.writeVarInt(cast.slot);
	}, b -> new TravelCast(b.readEnum(Action.class), b.readVarInt()));

	@Override public Type<TravelCast> type() { return TYPE; }

	public static boolean busy(Player player) {
		return Shadow.active(player) || Passage.of(player) != null || player.level().dimension() == Passage.LEVEL;
	}

	static boolean ready(ServerPlayer player, int slot, Spell spell) {
		return player.isAlive() && !player.isSpectator() && !player.isSleeping() && !player.isPassenger()
				&& !player.isUsingItem() && !WatchersRite.active(player) && !busy(player)
				&& !player.getCooldowns().isOnCooldown(CodexOfFate.GRIMOIRE)
				&& slot >= 0 && slot == SelectSpell.heldSlot(player) && spell.selected(player.getInventory().getItem(slot));
	}

	static void register() {
		Shadow.register();
		Passage.register();
		PayloadTypeRegistry.playC2S().register(TYPE, CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TYPE, (cast, ctx) -> {
			var player = ctx.player();
			switch (cast.action) {
				case RELEASE -> Shadow.release(player);
				case HOLD -> {
					if (ready(player, cast.slot, Spell.SHADOW)) Shadow.hold(player, cast.slot);
				}
				case OPEN -> {
					if (ready(player, cast.slot, Spell.PASSAGE)) Passage.open(player);
				}
				case RETURN -> Passage.cancel(player);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (var player : server.getPlayerList().getPlayers()) {
				Shadow.tick(player);
				Passage.tick(player);
			}
		});
	}
}
