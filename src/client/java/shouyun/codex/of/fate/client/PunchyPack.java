package shouyun.codex.of.fate.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import shouyun.codex.of.fate.CodexOfFate;

public final class PunchyPack {
	private static final Logger LOGGER = LoggerFactory.getLogger(PunchyPack.class);
	private static final String NAME = "Codex-of-Fate-Punchy-1.21.1.zip";
	private static final String ID = "file/" + NAME;

	private PunchyPack() {}

	// Register once, before the pack scan. No hard dependency or reflection per frame.
	private static boolean registerHooks() {
		try {
			var api = Class.forName("punchy.api.PunchyApi");
			api.getMethod("leaveBothHandsToMinecraft", String.class, Predicate.class)
					.invoke(null, CodexOfFate.MOD_ID, (Predicate<Object>) stack ->
							stack instanceof ItemStack item && item.is(CodexOfFate.GRIMOIRE));
			api.getMethod("hideHands", String.class, BooleanSupplier.class)
					.invoke(null, CodexOfFate.MOD_ID, (BooleanSupplier) RiteScene::lowerHands);
			api.getMethod("cameraStrength", String.class, DoubleSupplier.class)
					.invoke(null, CodexOfFate.MOD_ID, (DoubleSupplier) () ->
							RiteScene.lowerHands() || CastingHands.castingHand() != null
									|| TravelView.gliding() || TravelView.steady() ? 0 : 1);
			LOGGER.info("Registered Punchy hand and camera callbacks for the grimoire");
			return true;
		} catch (ReflectiveOperationException | LinkageError | SecurityException e) {
			LOGGER.warn("Punchy callbacks unavailable, falling back to the bundled pack", e);
			return false;
		}
	}

	public static List<String> install(Path directory, List<String> selected) {
		if (!FabricLoader.getInstance().isModLoaded("punchy") || registerHooks()) return selected;
		Path target = directory.resolve(NAME);
		try (var in = PunchyPack.class.getResourceAsStream("/codex-of-fate/" + NAME)) {
			if (in == null) throw new IOException("Missing bundled pack: " + NAME);
			byte[] pack = in.readAllBytes();
			Files.createDirectories(directory);
			if (Files.notExists(target, LinkOption.NOFOLLOW_LINKS)) {
				// Never expose a partial ZIP to the pack scanner or replace a player's file.
				Path staging = Files.createTempFile(directory, "codex-of-fate-", ".tmp");
				try {
					Files.write(staging, pack);
					Files.move(staging, target);
				} finally {
					Files.deleteIfExists(staging);
				}
			} else if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)
					|| Files.size(target) != pack.length || !Arrays.equals(pack, Files.readAllBytes(target))) {
				LOGGER.warn("Skipping Punchy compatibility pack: another file exists at {}", target);
				return selected;
			}
		} catch (IOException | SecurityException e) {
			LOGGER.warn("Could not install Punchy compatibility pack at {}", target, e);
			return selected;
		}

		if (selected.contains(ID) || selected.contains(NAME)) return selected;
		var enabled = new ArrayList<>(selected);
		enabled.add(ID);
		return enabled;
	}
}
