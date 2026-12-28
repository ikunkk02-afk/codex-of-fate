package shouyun.codex.of.fate.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;

/** One screen's temporary change to an unshared world's clock. Vanilla syncs the client timer. */
final class WheelTime {
	private final IntegratedServer server;
	private volatile boolean closed;
	// Only accessed on the integrated server thread.
	private float original, slowed;

	WheelTime(Minecraft mc) {
		server = mc.isSingleplayer() ? mc.getSingleplayerServer() : null;
		if (server != null) server.execute(this::slowDown);
	}

	private void slowDown() {
		var clock = server.tickRateManager();
		if (closed || server.isPublished() || server.getPlayerCount() != 1
				|| clock.isFrozen() || clock.isSprinting()) return;
		original = clock.tickrate();
		slowed = Math.max(1f, original * .25f);
		if (slowed < original) clock.setTickRate(slowed);
	}

	void close() {
		if (closed || server == null) return;
		closed = true;
		server.execute(() -> {
			var clock = server.tickRateManager();
			// Leave a newer change by a command or another mod alone.
			if (slowed < original && clock.tickrate() == slowed) clock.setTickRate(original);
		});
	}
}
