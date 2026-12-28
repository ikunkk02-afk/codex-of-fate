package shouyun.codex.of.fate;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/** Only actual terrain changes enter history. Never resume an edit on login. */
final class CraterHistory extends SavedData {
	private static final Factory<CraterHistory> FACTORY = new Factory<>(CraterHistory::new,CraterHistory::load,null);
	private static final int LIMIT = 3;
	private final Map<UUID,ArrayDeque<CraterSnapshot>> history = new HashMap<>();
	private final ArrayDeque<CraterRepair> repairs = new ArrayDeque<>();

	static CraterHistory get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(FACTORY,"codex_of_fate_craters");
	}

	void record(UUID owner, CraterSnapshot snapshot) {
		var stack = history.computeIfAbsent(owner, key -> new ArrayDeque<>());
		if (stack.peekLast() != snapshot) stack.addLast(snapshot);
		if (stack.size() > LIMIT) stack.removeFirst();
		setDirty();
	}

	CraterSnapshot latest(UUID owner) {
		var stack = history.get(owner);
		return stack == null ? null : stack.peekLast();
	}

	boolean active(UUID owner) {
		for (var job : repairs) if (job.owner.equals(owner)) return true;
		return false;
	}

	void detach(ServerLevel level, UUID owner) {
		for (var job : repairs) if (job.owner.equals(owner)) job.detach(level);
	}

	boolean blocked(ServerLevel level, CraterSnapshot snapshot) {
		for (var stack : history.values()) {
			for (var impact : stack) {
				if (impact.time > snapshot.time && snapshot.overlaps(impact)) return true;
			}
		}
		for (var player : level.players()) {
			if (!player.isSpectator() && snapshot.contains(player.getBoundingBox())) return true;
		}
		return false;
	}

	boolean start(ServerPlayer player, CraterSnapshot snapshot) {
		var level = player.serverLevel();
		if (MeteorCrater.busy(level)) {
			player.displayClientMessage(Component.translatable("spell.codex-of-fate.restore.settling"), true);
			return false;
		}
		if (blocked(level,snapshot)) {
			player.displayClientMessage(Component.translatable("spell.codex-of-fate.restore.crater.blocked"),true);
			return false;
		}
		if (!Mana.spend(player, Spell.RESTORE)) return false;
		repairs.addLast(new CraterRepair(player, snapshot));
		level.playSound(null,player.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,1.2f,.9f);
		return true;
	}

	static void tick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD) return;
		var data = get(level);
		var job = data.repairs.pollFirst();
		if (job == null) return;
		var player = level.getServer().getPlayerList().getPlayer(job.owner);
		if (player != null && player.serverLevel() == level && player.mayBuild() && player.isAlive()
				&& !player.isSpectator() && data.latest(job.owner) == job.snapshot) {
			if (MeteorCrater.busy(level) || !data.blocked(level,job.snapshot) && job.advance(level,player,data)) {
				data.repairs.addLast(job);
				return;
			}
			job.report(player);
		}
		// A disconnect during the closing shot must not leave an empty undo entry.
		if (job.snapshot.isEmpty()) {
			var stack = data.history.get(job.owner);
			if (stack != null && stack.remove(job.snapshot)) {
				if (stack.isEmpty()) data.history.remove(job.owner);
				data.setDirty();
			}
		}
		job.release(level);
	}

	@Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		var entries = new ListTag();
		history.forEach((owner,stack) -> {
			for (var snapshot : stack) {
				var entry = snapshot.save();
				entry.putUUID("owner", owner);
				entries.add(entry);
			}
		});
		tag.put("impacts",entries);
		return tag;
	}

	static CraterHistory load(CompoundTag tag, HolderLookup.Provider registries) {
		var data = new CraterHistory();
		var entries = tag.getList("impacts",Tag.TAG_COMPOUND);
		for (int i=0; i<entries.size(); i++) {
			var entry = entries.getCompound(i);
			var snapshot = CraterSnapshot.load(entry);
			if (!snapshot.isEmpty()) data.record(entry.getUUID("owner"),snapshot);
		}
		data.setDirty(false);
		return data;
	}
}
