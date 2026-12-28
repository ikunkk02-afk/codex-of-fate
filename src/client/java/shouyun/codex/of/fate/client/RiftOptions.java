package shouyun.codex.of.fate.client;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import shouyun.codex.of.fate.RiftRange;

final class RiftOptions extends Screen {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("codex-of-fate.properties");
	private static final String KEY = "options.codex-of-fate.";
	private static RiftRange range = RiftRange.DEFAULT;
	private final Screen parent;

	private RiftOptions(Screen parent) {
		super(Component.translatable(KEY + "title"));
		this.parent = parent;
	}

	static RiftRange range() { return range; }

	static void register() {
		if (Files.isRegularFile(FILE)) {
			try (var in = Files.newBufferedReader(FILE)) {
				var properties = new Properties();
				properties.load(in);
				range = new RiftRange(Integer.parseInt(properties.getProperty("distance")),
						Integer.parseInt(properties.getProperty("width")) / 2);
			} catch (IOException | IllegalArgumentException ex) {
				LogUtils.getLogger().warn("Cannot read Earthrend settings; using defaults", ex);
			}
		}
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof OptionsScreen)) return;
			Screens.getButtons(screen).add(Button.builder(Component.translatable(KEY + "button"),
					b -> client.setScreen(new RiftOptions(screen))).bounds(6, 4, 96, 20).build());
		});
	}

	@Override protected void init() {
		int y = height / 2 - 42;
		int w = Math.min(264, width - 24);
		int x = (width - w) / 2;
		addRenderableWidget(new Slider(x, y, w, true));
		addRenderableWidget(new Slider(x, y + 26, w, false));
		addRenderableWidget(Button.builder(Component.translatable(KEY + "reset"), b -> {
			range = RiftRange.DEFAULT;
			rebuildWidgets();
		}).bounds(x, y + 72, w / 2 - 3, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(width / 2 + 3, y + 72, w / 2 - 3, 20).build());
	}

	@Override public void render(GuiGraphics gui, int mouseX, int mouseY, float partial) {
		super.render(gui, mouseX, mouseY, partial);
		gui.drawCenteredString(font, title, width / 2, height / 2 - 66, 0xffffff);
		gui.drawCenteredString(font, Component.translatable(KEY + "hint"), width / 2, height / 2 + 12, 0xc0c0c0);
	}

	@Override public void onClose() {
		var properties = new Properties();
		properties.setProperty("distance", Integer.toString(range.distance()));
		properties.setProperty("width", Integer.toString(range.width()));
		try (var out = Files.newBufferedWriter(FILE)) {
			properties.store(out, "Earthrend");
		} catch (IOException ex) {
			LogUtils.getLogger().warn("Cannot save Earthrend settings", ex);
		}
		minecraft.setScreen(parent);
	}

	private static final class Slider extends AbstractSliderButton {
		private final boolean distance;

		Slider(int x, int y, int width, boolean distance) {
			super(x, y, width, 20, Component.empty(), distance
					? (range.distance() - 1.0) / (RiftRange.MAX_DISTANCE - 1)
					: (double) range.halfWidth() / RiftRange.MAX_HALF_WIDTH);
			this.distance = distance;
			updateMessage();
		}

		@Override protected void updateMessage() {
			setMessage(distance ? Component.translatable(KEY + "distance", range.distance())
					: Component.translatable(KEY + "width", range.width()));
		}

		@Override protected void applyValue() {
			range = distance ? new RiftRange(1 + (int)Math.round(value * (RiftRange.MAX_DISTANCE - 1)), range.halfWidth())
					: new RiftRange(range.distance(), (int)Math.round(value * RiftRange.MAX_HALF_WIDTH));
		}
	}
}
