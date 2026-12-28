package shouyun.codex.of.fate;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public enum Spell {
	JUDGMENT("judgment", 60), RIFT("rift", 30), RESTORE("restore", 15), METEOR("meteor", 100),
	SEVERANCE("severance", 5), SHADOW("shadow", 40), PASSAGE("passage", 50);

	// Clockwise from twelve o'clock. Keep network ordinals independent of placement.
	public static final List<Spell> WHEEL = List.of(JUDGMENT, SEVERANCE, RIFT, PASSAGE, METEOR, RESTORE, SHADOW);
	public static final int RESTORE_TICKS = 16;
	public final String key;
	public final int cost;
	private final String tagName;

	Spell(String id, int cost) {
		key = "spell.codex-of-fate." + id;
		tagName = "codex-of-fate:" + id;
		this.cost = cost;
	}

	public static Spell current(ItemStack stack) {
		var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
		for (int i = WHEEL.size() - 1; i > 0; i--) {
			Spell spell = WHEEL.get(i);
			if (tag.contains(spell.tagName)) return spell;
		}
		return JUDGMENT;
	}

	public boolean selected(ItemStack stack) {
		return stack.is(CodexOfFate.GRIMOIRE) && current(stack) == this;
	}

	public boolean movement() {
		return this == SHADOW || this == PASSAGE;
	}

	public MutableComponent costText() {
		return this == SEVERANCE
				? Component.translatable("mana.codex-of-fate.channel", cost * 20 / Severance.INTERVAL)
				: Component.translatable("mana.codex-of-fate.cost", cost);
	}

	void select(ItemStack stack) {
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
			for (Spell spell : WHEEL) {
				if (spell != JUDGMENT) tag.remove(spell.tagName);
			}
			if (this != JUDGMENT) tag.putBoolean(tagName, true);
		});
	}
}
