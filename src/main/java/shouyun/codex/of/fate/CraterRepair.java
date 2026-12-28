package shouyun.codex.of.fate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** An inward wave, with temporary tickets for the chunks outside the caster's view.
 * Keep the undo data until each landing, including during a save or disconnect. */
final class CraterRepair {
	private static final TicketType<Integer> TICKET = TicketType.create("codex_mend",Integer::compare);
	private record Arrival(ChunkPos pos, int due) {}
	final CraterSnapshot snapshot;
	final UUID owner;
	private final int ticket;
	private final ArrayList<ChunkPos> chunks;
	private final ArrayDeque<Arrival> pending = new ArrayDeque<>();
	private int age, launched, finished, restored, kept;
	private final Vec3 focus;
	private final long cast;
	private StarfallChunks view;
	private int reveal = -1;

	CraterRepair(ServerPlayer player, CraterSnapshot snapshot) {
		this.snapshot = snapshot;
		owner = player.getUUID();
		ticket = player.getId();
		focus = Vec3.atBottomCenterOf(snapshot.center);
		cast = player.level().getGameTime();
		chunks = new ArrayList<>(snapshot.positions());
		chunks.sort(Comparator.comparingDouble((ChunkPos p) -> {
			double x = p.getMiddleBlockX()-focus.x, z = p.getMiddleBlockZ()-focus.z;
			return x*x+z*z;
		}).reversed());
	}

	boolean advance(ServerLevel level, ServerPlayer player, CraterHistory history) {
		if (player.getId()!=ticket) return false;
		var source = level.getChunkSource();
		if (age == 0 && chunks.size() >= 40 && focus.subtract(player.position()).horizontalDistance() <= 240
				&& ServerPlayNetworking.canSend(player,Rewind.TYPE)) {
			// The two distant views must never release the same tickets or client cache.
			if (Meteor.following(level,owner)) return true;
			view = new StarfallChunks(ticket,focus);
			new Rewind(cast,Rewind.CRATER,0,focus,List.of()).send(player);
		}
		if (view != null) {
			view.prepare(level,player);
			if (reveal >= 0) return ++reveal < Rewind.REVEAL;
		}
		if (age%20 == 0) player.displayClientMessage(Component.translatable("spell.codex-of-fate.restore.crater.progress",
				snapshot.center.getX(),snapshot.center.getZ(),100*finished/chunks.size()),true);
		if (++age > 600) return false;
		int delay = view == null ? ReturningBlocks.FLIGHT_TICKS : Rewind.FLIGHT;
		boolean signalled = false;
		for (int n=0; n<3 && launched<chunks.size() && pending.size()<3*(delay+4); n++) {
			if (view != null && age < Rewind.launch(launched,chunks.size())) break;
			var pos = chunks.get(launched++);
			source.addRegionTicket(TICKET,pos,0,ticket);
			pending.addLast(new Arrival(pos,age+delay));
			if (view != null) {
				new Rewind(cast,Rewind.STEP,age,focus,snapshot.surface(pos,0x11)).send(player);
				signalled = true;
			} else EarthRift.showReturn(level,player.getEyePosition(),snapshot.surface(pos));
		}
		if (view != null && !signalled && age%4 == 0)
			new Rewind(cast,Rewind.STEP,age,focus,List.of()).send(player);
		long deadline = System.nanoTime()+7_000_000L;
		int budget = 3;
		for (int n=pending.size(); n>0 && budget>0; n--) {
			var next = pending.removeFirst();
			var pos = next.pos;
			// Bystanders see the ordinary local block animation and keep their own view.
			if (view != null && level.players().size()>1 && next.due-age==ReturningBlocks.FLIGHT_TICKS)
				EarthRift.showReturn(level,player.getEyePosition(),snapshot.surface(pos),player);
			var chunk = source.getChunkNow(pos.x,pos.z);
			if (age < next.due || chunk == null || !chunk.isLightCorrect()) {
				pending.addLast(next);
				continue;
			}
			land(level,player,chunk);
			history.setDirty();
			finished++;
			budget--;
			if (System.nanoTime() >= deadline) break;
		}
		if (finished < chunks.size()) return true;
		if (view == null) return false;
		// Every landing has run. Blocked cells belong to a later cast, but
		// this cast still needs its closing shot before releasing the view.
		reveal = 0;
		new Rewind(cast,Rewind.SEALED,age,focus,List.of()).send(player);
		return true;
	}

	private void land(ServerLevel level, ServerPlayer player, LevelChunk chunk) {
		var pos = chunk.getPos();
		var edit = new CraterEdit(level,chunk);
		var area = new AABB(pos.getMinBlockX(),level.getMinBuildHeight(),pos.getMinBlockZ(),
				pos.getMaxBlockX()+1,level.getMaxBuildHeight(),pos.getMaxBlockZ()+1);
		// Check entities once per chunk instead of millions of collision queries.
		var bodies = new ArrayList<AABB>();
		for (var entity : level.getEntitiesOfClass(LivingEntity.class,area,e -> e.isAlive() && !e.isSpectator())) {
			if (entity instanceof Mob mob) lift(level,player,chunk,mob);
			bodies.add(entity.getBoundingBox());
		}
		snapshot.restore(pos,(cell,original,impact) -> {
			if (level.isOutsideBuildHeight(cell) || !level.getWorldBorder().isWithinBounds(cell)
					|| !level.mayInteract(player,cell)) return false;
			var current = chunk.getBlockState(cell);
			if (current == original) return true;
			if (original.hasBlockEntity() || current.is(Blocks.BEDROCK) || !CraterSnapshot.replaceable(current,impact)) {
				kept++;
				return true;
			}
			for (var box : bodies) {
				if (box.intersects(cell.getX(),cell.getY(),cell.getZ(),
						cell.getX()+1,cell.getY()+1,cell.getZ()+1) && CraterSnapshot.requiresClearance(original)) return false;
			}
			edit.write(cell,current,original);
			return true;
		});
		if (!edit.finish()) return;
		restored += edit.changed;
		var source = level.getChunkSource();
		source.getLightEngine().waitForPendingTasks(pos.x,pos.z).whenCompleteAsync((ignored,error) -> {
			if (source.getChunkNow(pos.x,pos.z) == chunk)
				MeteorCrater.sync(level,chunk,view != null ? player : null);
		}, level.getServer());
	}

	// Let free roaming mobs rise with ordinary ground. Never relocate players,
	// mounts, tethered animals, or mobs without a clear landing directly above.
	private void lift(ServerLevel level, ServerPlayer player, LevelChunk chunk, Mob mob) {
		if (mob.isPassenger() || mob.isVehicle() || mob.isLeashed() || mob.isNoAi()) return;
		var body = mob.getBoundingBox();
		var top = snapshot.footing(chunk.getPos(),body);
		if (top == null) return;
		var state = top.original();
		boolean ground = state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD)
				|| state.is(Blocks.DIRT_PATH) || state.is(Blocks.GRAVEL) || state.is(BlockTags.SAND);
		boolean pavement = state.is(BlockTags.STAIRS) || state.is(BlockTags.SLABS)
				|| state.is(BlockTags.PLANKS) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE);
		if (!(ground || pavement) || !state.getFluidState().isEmpty()) return;
		var floor = top.pos();
		if (level.isOutsideBuildHeight(floor) || !level.getWorldBorder().isWithinBounds(floor)
				|| !level.mayInteract(player,floor) || chunk.getBlockState(floor) != top.impact()) return;
		double y = floor.getY()+1;
		var target = body.move(0,y-body.minY,0);
		if (target.maxY > level.getMaxBuildHeight() || snapshot.contains(target)
				|| !level.noCollision(mob,target) || level.containsAnyLiquid(target)) return;
		mob.getNavigation().stop();
		mob.teleportTo(mob.getX(),y,mob.getZ());
		mob.fallDistance = 0;
	}

	void detach(ServerLevel level) {
		if (view != null) {
			var player = level.getServer().getPlayerList().getPlayer(owner);
			if (player != null && player.getId() == ticket && player.serverLevel() == level)
				new Rewind(cast,Rewind.END,age,focus,List.of()).send(player);
			view.release(level,player);
			view = null;
		}
	}

	void release(ServerLevel level) {
		detach(level);
		for (int i=0; i<launched; i++) level.getChunkSource().removeRegionTicket(TICKET,chunks.get(i),0,ticket);
	}

	void report(ServerPlayer player) {
		String key = snapshot.isEmpty() ? "done" : "partial";
		player.displayClientMessage(Component.translatable("spell.codex-of-fate.restore.crater."+key,restored,kept),true);
		if (restored > 0) player.serverLevel().playSound(null,player.blockPosition(),
				SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.9f,1.45f);
	}
}
