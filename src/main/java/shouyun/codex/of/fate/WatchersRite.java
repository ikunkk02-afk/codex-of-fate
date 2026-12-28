package shouyun.codex.of.fate;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.Structure;

/** A personal encounter. No real lightning, mobs or weather changes are needed. */
public final class WatchersRite {
	public static final ResourceKey<Structure> RUIN = ResourceKey.create(Registries.STRUCTURE,
			CodexOfFate.id("watchers_ruin"));
	public static final int ARRIVAL = RiteTimeline.DELIVERY;
	private record Rite(BlockPos altar, long start) {}
	private static final Map<UUID, Rite> active = new HashMap<>();

	static boolean active(ServerPlayer player) {
		return active.containsKey(player.getUUID());
	}

	public record Signal(BlockPos altar, boolean start) implements CustomPacketPayload {
		public static final Type<Signal> ID = new Type<>(CodexOfFate.id("watchers_rite"));
		static final StreamCodec<RegistryFriendlyByteBuf, Signal> CODEC = StreamCodec.of((b,s) -> {
			b.writeBlockPos(s.altar);
			b.writeBoolean(s.start);
		}, b -> new Signal(b.readBlockPos(), b.readBoolean()));
		@Override public Type<Signal> type() { return ID; }
	}

	private static boolean altar(ServerLevel world, BlockPos pos) {
		if (!world.getBlockState(pos).is(Blocks.LODESTONE)
				|| !world.getBlockState(pos.below()).is(Blocks.CRYING_OBSIDIAN)) return false;
		var ruin = world.registryAccess().registryOrThrow(Registries.STRUCTURE).getOptional(RUIN);
		return ruin.isPresent() && world.structureManager().getStructureAt(pos,ruin.get()).isValid();
	}

	private static void message(ServerPlayer p,String key) {
		p.displayClientMessage(Component.translatable("rite.codex-of-fate."+key),true);
	}

	private static boolean ready(Inventory inv) {
		return inv.countItem(Items.BOOK) >= 1 && inv.countItem(Items.ECHO_SHARD) >= 1
				&& inv.countItem(Items.REDSTONE) >= 4;
	}

	private static boolean roomForGift(ServerPlayer p) {
		Inventory inv = p.getInventory();
		if (inv.getFreeSlot() >= 0) return true;
		if (p.isCreative()) return false;
		// A payment may empty a normal inventory slot. Offhand space does not count.
		return freesSlot(inv, Items.ECHO_SHARD, 1) || freesSlot(inv, Items.BOOK, 1)
				|| freesSlot(inv, Items.REDSTONE, 4);
	}

	private static boolean freesSlot(Inventory inv, Item item, int count) {
		for (ItemStack stack : inv.items) {
			if (stack.is(item)) return stack.getCount() <= count;
		}
		return false;
	}

	private static void take(Inventory inv, Item item, int count) {
		for (int i=0; i<inv.getContainerSize() && count>0; i++) {
			if (inv.getItem(i).is(item)) count -= inv.removeItem(i,count).getCount();
		}
	}

	static void register() {
		PayloadTypeRegistry.playS2C().register(Signal.ID, Signal.CODEC);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> active.clear());
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || level.dimension() != Level.OVERWORLD)
				return InteractionResult.PASS;
			BlockPos pos = hit.getBlockPos();
			if (!level.getBlockState(pos).is(Blocks.LODESTONE)
					|| !level.getBlockState(pos.below()).is(Blocks.CRYING_OBSIDIAN)) return InteractionResult.PASS;
			if (!(level instanceof ServerLevel world) || !(player instanceof ServerPlayer p)) return InteractionResult.PASS;
			if (!altar(world,pos)) return InteractionResult.PASS;
			if (active(p) || TravelCast.busy(p)) return InteractionResult.CONSUME;
			if (!p.getMainHandItem().is(Items.ECHO_SHARD) || !ready(p.getInventory())) {
				message(p,"offer");
				return p.getMainHandItem().isEmpty() ? InteractionResult.CONSUME : InteractionResult.PASS;
			}
			if (!world.canSeeSky(pos.above()) || !world.mayInteract(p,pos) || !p.mayBuild()) {
				message(p,"blocked");
			} else if (!roomForGift(p)) {
				message(p,"full");
			} else if (active.values().stream().anyMatch(r -> r.altar.equals(pos))) {
				message(p,"busy");
			} else {
				active.put(p.getUUID(),new Rite(pos.immutable(),world.getGameTime()));
				ServerPlayNetworking.send(p,new Signal(pos,true));
				message(p,"begin");
			}
			return InteractionResult.CONSUME;
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			var world = server.overworld();
			for (var it=active.entrySet().iterator(); it.hasNext();) {
				var entry=it.next();
				var p=server.getPlayerList().getPlayer(entry.getKey());
				var rite=entry.getValue();
				if (p==null) { it.remove(); continue; }
				long age = world.getGameTime()-rite.start;
				boolean cancel = p.serverLevel()!=world || !p.isAlive() || !p.mayBuild() || p.isSpectator()
						|| p.position().distanceToSqr(rite.altar.getCenter())>144
						|| !world.getBlockState(rite.altar).is(Blocks.LODESTONE);
				if (!cancel && age < ARRIVAL) continue;
				it.remove();
				Inventory inv=p.getInventory();
				if (cancel || !ready(inv) || !roomForGift(p) || !altar(world,rite.altar) || !world.canSeeSky(rite.altar.above())
						|| !world.mayInteract(p,rite.altar)) {
					ServerPlayNetworking.send(p,new Signal(rite.altar,false));
					message(p,"cancel");
					continue;
				}
				// All checks and payment happen in one server tick. No escrow is lost on disconnect.
				if (!p.isCreative()) {
					take(inv,Items.ECHO_SHARD,1);
					take(inv,Items.BOOK,1);
					take(inv,Items.REDSTONE,4);
				}
				var gift=new ItemStack(CodexOfFate.GRIMOIRE);
				if (p.getMainHandItem().isEmpty()) p.setItemInHand(InteractionHand.MAIN_HAND,gift);
				else inv.placeItemBackInInventory(gift);
				message(p,"received");
			}
		});
	}
}

