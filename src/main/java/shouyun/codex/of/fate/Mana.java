package shouyun.codex.of.fate;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Shared by both hands and all copies of the grimoire. Only the server writes it. */
public final class Mana {
	public static final int MAX = 100;
	private static final int TICKS_PER_POINT = 4;
	private static final AttachmentType<Integer> MANA = AttachmentRegistry.create(CodexOfFate.id("mana"),
			builder -> builder.persistent(Codec.intRange(0, MAX)).copyOnDeath()
					.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));

	public static int current(Player player) {
		return player.getAttachedOrElse(MANA, MAX);
	}

	static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % TICKS_PER_POINT != 0) return;
			for (var player : server.getPlayerList().getPlayers()) {
				if (Shadow.active(player) || player.isUsingItem() && Spell.SEVERANCE.selected(player.getUseItem())) continue;
				int value = current(player);
				if (value < MAX && player.isAlive()) player.setAttached(MANA, value + 1);
			}
		});
	}

	static boolean available(Player player, Spell spell) {
		if (current(player) >= spell.cost) return true;
		if (player instanceof ServerPlayer) {
			player.displayClientMessage(Component.translatable("mana.codex-of-fate.insufficient", spell.cost), true);
		}
		return false;
	}

	static boolean spend(ServerPlayer player, Spell spell) {
		if (!available(player, spell)) return false;
		player.setAttached(MANA, current(player) - spell.cost);
		return true;
	}
}
