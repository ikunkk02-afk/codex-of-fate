package shouyun.codex.of.fate.client;

import com.mojang.logging.LogUtils;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import shouyun.codex.of.fate.CodexOfFate;

final class ModMenuIcon {
	// Mod Menu 11 shares this texture between the list entry and the details pane.
	private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath("modmenu", CodexOfFate.MOD_ID + "_icon");
	private static final int SIZE = 256;
	private CompletableFuture<BufferedImage[]> frames;
	private final int[] pixels = new int[SIZE * SIZE];
	private int nextFrame;

	static void register() {
		if (!FabricLoader.getInstance().isModLoaded("modmenu")) return;
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!screen.getClass().getName().equals("com.terraformersmc.modmenu.gui.ModsScreen")
					|| client.options.screenEffectScale().get() == 0) return;
			var icon = new ModMenuIcon();
			ScreenEvents.beforeTick(screen).register(s -> icon.tick(client));
		});
	}

	private void tick(Minecraft client) {
		if (!(client.getTextureManager().getTexture(ICON, null) instanceof DynamicTexture texture)) return;
		var image = texture.getPixels();
		if (image == null || image.getWidth() != SIZE || image.getHeight() != SIZE) return;
		if (frames == null) {
			frames = CompletableFuture.supplyAsync(ModMenuIcon::readFrames, Util.backgroundExecutor());
		}
		var animation = frames.getNow(null);
		if (animation == null) return;

		// The bundled GIF has opaque, full-size frames at 50 ms each, one per client tick.
		animation[nextFrame].getRGB(0, 0, SIZE, SIZE, pixels, 0, SIZE);
		nextFrame = (nextFrame + 1) % animation.length;
		for (int y = 0, i = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				image.setPixelRGBA(x, y, FastColor.ABGR32.fromArgb32(pixels[i++]));
			}
		}
		texture.upload();
	}

	private static BufferedImage[] readFrames() {
		try (var input = ModMenuIcon.class.getResourceAsStream("/assets/codex-of-fate/icon.gif");
				var stream = new MemoryCacheImageInputStream(input)) {
			var reader = ImageIO.getImageReadersByFormatName("gif").next();
			try {
				reader.setInput(stream);
				var result = new BufferedImage[reader.getNumImages(true)];
				if (result.length == 0) throw new IOException("Empty cover animation");
				for (int i = 0; i < result.length; i++) {
					if (reader.getWidth(i) != SIZE || reader.getHeight(i) != SIZE) {
						throw new IOException("Unexpected cover frame size at " + i);
					}
					result[i] = reader.read(i);
				}
				return result;
			} finally {
				reader.dispose();
			}
		} catch (IOException | RuntimeException ex) {
			LogUtils.getLogger().warn("Cannot load animated cover, keeping the static mod icon", ex);
			return null;
		}
	}
}
