package shouyun.codex.of.fate.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import shouyun.codex.of.fate.Mana;
import shouyun.codex.of.fate.SelectSpell;
import shouyun.codex.of.fate.Spell;
import shouyun.codex.of.fate.TravelCast;

/** A non-pausing screen keeps mouse movements and clicks out of the spell and camera handlers. */
public final class SpellWheel extends Screen {
	private static final KeyMapping OPEN = new KeyMapping("key.codex-of-fate.wheel", GLFW.GLFW_KEY_R,
			"key.categories.codex-of-fate");
	private static final int HOLD_TICKS = 4;
	private static int heldTicks;
	private static KeyMapping irisReload;
	private final int slot;
	private final ItemStack book;
	private final Spell equipped;
	private final WheelView view = new WheelView();
	private WheelTime time;
	private final long opened = Util.getMillis();
	private long changed;
	private Spell hovered;

	private SpellWheel(int slot, ItemStack book) {
		super(Component.translatable("wheel.codex-of-fate.title"));
		this.slot = slot;
		this.book = book;
		equipped = Spell.current(book);
	}

	static void register() {
		KeyBindingHelper.registerKeyBinding(OPEN);
		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
			for (var binding : mc.options.keyMappings) {
				if ("iris.keybind.reload".equals(binding.getName())) irisReload = binding;
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.screen instanceof SpellWheel) return;
			if (!OPEN.isDown()) {
				heldTicks = 0;
				return;
			}
			if (heldTicks == HOLD_TICKS) return;
			heldTicks++;
			if (heldTicks < HOLD_TICKS || mc.screen != null || !mc.mouseHandler.isMouseGrabbed() || !ready(mc)) return;
			int slot = SelectSpell.heldSlot(mc.player);
			if (slot < 0 || !ClientPlayNetworking.canSend(SelectSpell.TYPE)) return;
			mc.setScreen(new SpellWheel(slot, mc.player.getInventory().getItem(slot)));
			mc.player.playSound(SoundEvents.BOOK_PAGE_TURN, .45f, 1.15f);
		});
	}

	// Vanilla dispatches a shared key to only one mapping. Route it to the wheel while holding a book,
	// without rewriting either binding. Let the normal screen release handler confirm the selection.
	public static boolean routeSharedKey(int key, int scan, int action) {
		if (irisReload == null || !OPEN.matches(key, scan) || !OPEN.same(irisReload)) return false;
		if (action == GLFW.GLFW_RELEASE) {
			OPEN.setDown(false);
			return false;
		}
		var mc = Minecraft.getInstance();
		if (mc.screen != null || !ready(mc) || SelectSpell.heldSlot(mc.player) < 0) return false;
		OPEN.setDown(true);
		return true;
	}

	private static boolean ready(Minecraft mc) {
		return mc.player != null && mc.player.isAlive() && !mc.player.isSpectator() && !mc.player.isUsingItem()
				&& mc.isWindowActive() && mc.getOverlay() == null && !RiteScene.inputLocked() && !TravelCast.busy(mc.player);
	}

	private boolean valid() {
		return ready(minecraft) && slot == SelectSpell.heldSlot(minecraft.player)
				&& minecraft.player.getInventory().getItem(slot) == book && Spell.current(book) == equipped;
	}

	@Override public boolean isPauseScreen() { return false; }

	@Override public void added() {
		// Screen.added runs before init assigns the minecraft field.
		time = new WheelTime(Minecraft.getInstance());
	}

	@Override public void removed() {
		// Includes replacement by another screen, death and disconnect.
		time.close();
	}

	@Override public void tick() {
		if (!minecraft.isSingleplayer()) time.close();
		if (!valid()) onClose();
	}

	// Opening a screen releases all KeyMappings. Match the actual release event, including mouse rebinds.
	@Override public boolean keyReleased(int key, int scan, int modifiers) {
		if (!OPEN.matches(key, scan)) return super.keyReleased(key, scan, modifiers);
		confirm();
		return true;
	}

	@Override public boolean mouseReleased(double x, double y, int button) {
		if (!OPEN.matchesMouse(button)) return super.mouseReleased(x, y, button);
		confirm();
		return true;
	}

	private void confirm() {
		heldTicks = 0;
		if (valid()) {
			Spell choice = WheelDial.at(view.direction(pointerX(), pointerY()));
			if (choice != null && choice != equipped) {
				ClientPlayNetworking.send(new SelectSpell(slot, equipped, choice));
				minecraft.player.playSound(SoundEvents.BOOK_PAGE_TURN, .45f, .88f);
			}
		}
		onClose();
	}

	@Override public void onClose() {
		// Drain the last flick before vanilla recaptures the pointer and turns the camera.
		minecraft.mouseHandler.handleAccumulatedMovement();
		super.onClose();
	}

	private float scale() {
		return Math.min(1.5f, Math.min(width / 282f, height / 312f));
	}

	// Sample the same unrounded coordinates on draw and on release, even for a one-frame flick.
	private float pointerX() {
		var window = minecraft.getWindow();
		return (float)((minecraft.mouseHandler.xpos() / window.getScreenWidth() - .5) * width / scale());
	}

	private float pointerY() {
		var window = minecraft.getWindow();
		return (float)((minecraft.mouseHandler.ypos() / window.getScreenHeight() - .5) * height / scale());
	}

	@Override public void render(GuiGraphics gui, int x, int y, float partial) {
		if (minecraft.player == null) return;
		long now = Util.getMillis();
		float effects = minecraft.options.screenEffectScale().get().floatValue();
		float intro = 1 - Math.clamp((now - opened) / 220f, 0f, 1f);
		float dx = pointerX(), dy = pointerY();
		view.update(now, dx, dy, intro * intro, effects);
		double pointer = view.direction(dx, dy);
		Spell choice = WheelDial.at(pointer);
		view.focus(choice);
		if (choice != hovered) {
			hovered = choice;
			changed = now;
			if (choice != null) minecraft.player.playSound(SoundEvents.AMETHYST_BLOCK_HIT, .18f, 1.6f);
		}
		float hover = 1 - effects * (1 - Math.clamp((now - changed) / 140f, 0f, 1f));
		float size = scale() * (1 - effects * .12f * intro * intro);
		int mana = Mana.current(minecraft.player);
		gui.fill(0, 0, width, height, 0x68041323);
		ManaHud.draw(gui, font, equipped, mana);
		gui.pose().pushPose();
		gui.pose().translate(width * .5f, height * .5f, 0);
		gui.pose().scale(size, size, 1);
		String hint = hovered == null ? "wheel.codex-of-fate.aim" : "wheel.codex-of-fate.hint";
		WheelDial.draw(gui, font, view, equipped, hovered, mana, pointer, hover,
				hovered != null && hovered.movement()
						? Component.translatable(hovered.key + ".hint", OPEN.getTranslatedKeyMessage(), TravelView.key())
						: Component.translatable(hint, OPEN.getTranslatedKeyMessage()));
		gui.pose().popPose();
	}
}
