package shouyun.codex.of.fate.client;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.Mana;
import shouyun.codex.of.fate.SelectSpell;
import shouyun.codex.of.fate.Spell;

final class ManaHud {
	private static final ResourceLocation EYE = CodexOfFate.id("textures/gui/judgment.png");
	private static final ResourceLocation RIFT = CodexOfFate.id("textures/gui/rift.png");
	private static final ResourceLocation TREE = CodexOfFate.id("textures/gui/restore.png");
	private static final ResourceLocation METEOR = CodexOfFate.id("textures/gui/meteor.png");
	private static final ResourceLocation SEVERANCE = CodexOfFate.id("textures/gui/severance.png");
	private static final ResourceLocation SHADOW = CodexOfFate.id("textures/gui/shadow.png");
	private static final ResourceLocation PASSAGE = CodexOfFate.id("textures/gui/passage.png");
	private static final ResourceLocation CRYSTAL = CodexOfFate.id("textures/gui/crystal.png");

	static void icon(GuiGraphics gui, Spell spell, int x, int y, int size) {
		var image = switch (spell) {
			case JUDGMENT -> EYE;
			case RIFT -> RIFT;
			case RESTORE -> TREE;
			case METEOR -> METEOR;
			case SEVERANCE -> SEVERANCE;
			case SHADOW -> SHADOW;
			case PASSAGE -> PASSAGE;
		};
		gui.blit(image, x - size/2, y - size/2, size, size, 0, 0, 16, 16, 16, 16);
	}

	static void register() {
		HudRenderCallback.EVENT.register((gui, timer) -> {
			var mc = Minecraft.getInstance();
			var player = mc.player;
			if (mc.options.hideGui || mc.screen != null || player == null || player.isSpectator()
					|| TravelView.cinematic(timer.getGameTimeDeltaPartialTick(false))
					|| !player.isAlive() || RiteScene.lowerHands()
					|| MeteorEffects.cinematic(timer.getGameTimeDeltaPartialTick(false))) return;
			int slot = SelectSpell.heldSlot(player);
			if (slot < 0) return;
			draw(gui, mc.font, Spell.current(player.getInventory().getItem(slot)), Mana.current(player));
		});
	}

	static Component cooldown(Spell spell) {
		int seconds = spell == Spell.METEOR ? MeteorEffects.cooldownSeconds() : 0;
		return seconds > 0 ? Component.translatable("spell.codex-of-fate.meteor.timer", seconds) : null;
	}

	static void draw(GuiGraphics gui, Font font, Spell spell, int mana) {
		var name = Component.translatable(spell.key + ".name");
		Component cooldown = cooldown(spell);
		if (cooldown != null) name.append("  ").append(cooldown);
		String value = mana + " / " + Mana.MAX;
		int left = 36, width = Math.max(100, font.width(name) + font.width("100 / 100") + 17);
		boolean compact = Minecraft.getInstance().screen instanceof SpellWheel && left + width > gui.guiWidth()/2 - 48;
		if (compact) width = 72;
		int right = left + width;
		boolean low = mana < spell.cost;
		// Straight edges and two stepped corners keep the small plate on the GUI grid.
		gui.fill(11, 8, right+4, 33, 0xd3061221);
		gui.fill(8, 11, 11, 30, 0xd3061221);
		gui.fill(right+4, 11, right+7, 30, 0xd3061221);
		gui.fill(11, 8, 30, 9, 0xfff6ce80);
		gui.fill(10, 9, 11, 10, 0xffe6b965);
		gui.fill(9, 10, 10, 11, 0xffd0a458);
		gui.fill(8, 11, 9, 30, 0xffae8248);
		gui.fill(30, 12, 31, 29, 0x786e91ac);
		gui.fill(left-1, 23, right+1, 30, 0xff08101d);
		gui.fill(left, 24, right, 29, 0xff253850);
		int end = left + width * mana / Mana.MAX;
		if (end > left) {
			gui.fill(left, 24, end, 25, 0xffa2f5ff);
			gui.fill(left, 25, end, 28, 0xff249fff);
			gui.fill(left, 28, end, 29, 0xff225fde);
		}
		for (int i = 1; i < 10; i++) {
			int x = left + width*i/10;
			gui.fill(x, 25, x+1, 29, 0x90051629);
		}
		// The small notch is the minimum mana needed by the equipped spell.
		int mark = left + Math.min(width - 1, width * spell.cost / Mana.MAX);
		int notch = low ? 0xffff736c : 0xffffdb86;
		gui.fill(mark-1, 29, mark+2, 30, notch);
		gui.fill(mark, 28, mark+1, 31, notch);
		icon(gui, spell, 19, 20, 16);
		if (!compact) gui.drawString(font, name, left, 12, 0xffffe2aa);
		int numberX = right - font.width(value);
		gui.blit(CRYSTAL, numberX-12, 11, 0, 0, 9, 10, 9, 10);
		gui.drawString(font, value, numberX, 12, low ? 0xffff968a : 0xffc3f6ff);
	}
}
