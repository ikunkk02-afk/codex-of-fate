package shouyun.codex.of.fate.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.Mana;
import shouyun.codex.of.fate.Spell;

/** First-person grip shared by all spells, including the return to idle. */
public final class CastingHands {
	static final int FIRST_TURN = 20;
	static final int TURN_INTERVAL = 36;
	private static InteractionHand hand;
	private static ItemStack book = ItemStack.EMPTY;
	private static Spell spell;
	private static int charge, fade;
	private static final int CLOSE = 8, RECOVER = 18;

	private static void reset() {
		book = ItemStack.EMPTY;
		hand = null;
		spell = null;
		charge = fade = 0;
	}

	static void register() {
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, world) -> reset());
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			var player = mc.player;
			if (player != null && player.isUsingItem() && castingHand() != null) {
				hand = player.getUsedItemHand();
				book = player.getUseItem();
				spell = Spell.current(book);
				charge = player.getTicksUsingItem();
				fade = 0;
				if (spell != Spell.JUDGMENT && (charge == 5 || charge == 9)) {
					float pitch = (charge == 5 ? .98f : 1.24f) + (spell == Spell.RESTORE ? .2f : 0);
					player.playSound(SoundEvents.BOOK_PAGE_TURN, .46f, pitch);
				} else if (((spell == Spell.RIFT || spell == Spell.SEVERANCE) && (charge-FIRST_TURN)%TURN_INTERVAL == 3)
						|| (spell == Spell.METEOR && charge >= FIRST_TURN && (charge-FIRST_TURN)%15 == 2)) {
					player.playSound(SoundEvents.BOOK_PAGE_TURN, .4f, 1.08f);
				}
				if (spell == Spell.SEVERANCE && (charge == 4 || charge == 15 || charge == 25)) {
					player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, .6f, .63f + charge * .03f);
				}
			} else if (hand != null) {
				// Prevent held Use from repeatedly spending the first five regenerated points.
				if (fade == 0 && spell == Spell.SEVERANCE && castingHand() != null && Mana.current(player) < spell.cost)
					mc.options.keyUse.setDown(false);
				if (castingHand() == null || ++fade > (struck() ? RECOVER : CLOSE)) reset();
			}
		});
	}

	public static InteractionHand castingHand() {
		var mc = Minecraft.getInstance();
		var player = mc.player;
		if (player == null || mc.screen != null || !player.isAlive()) return null;
		if (player.isUsingItem())
			return player.getUseItem().is(CodexOfFate.GRIMOIRE) ? player.getUsedItemHand() : null;
		// A server stop may arrive between the client tick and rendering its frame.
		return hand != null && player.getItemInHand(hand) == book && spell.selected(book) ? hand : null;
	}

	static boolean restoring() {
		var hand = castingHand();
		return hand != null && Spell.RESTORE.selected(Minecraft.getInstance().player.getItemInHand(hand));
	}

	public static float ticks(float partial) {
		var player = Minecraft.getInstance().player;
		return player.isUsingItem() ? player.getTicksUsingItem()+partial : charge+1;
	}

	static float age(float partial) {
		return fade == 0 || Minecraft.getInstance().player.isUsingItem() ? 0 : (fade-1+partial)/CLOSE;
	}

	private static boolean struck() {
		return spell == Spell.JUDGMENT && Minecraft.getInstance().player.getCooldowns().isOnCooldown(CodexOfFate.GRIMOIRE);
	}

	private static float ease(float value) {
		float x = Math.clamp(value, 0, 1);
		return x*x*(3-2*x);
	}

	public static float lift(ItemStack stack, float partial) {
		float duration = Spell.JUDGMENT.selected(stack) ? 10 : 6;
		return ease(ticks(partial)/duration)*(1-ease(age(partial)));
	}

	public static float command(ItemStack stack, float partial) {
		if (!Spell.METEOR.selected(stack)) return 0;
		float t = ticks(partial);
		return ease((t-97)/13)*(1-ease((t-110)/8))*(1-ease(age(partial)));
	}

	// Lower the book as the sky opens. Keep it below the impact until the cover has folded.
	public static float lower(ItemStack stack, float partial) {
		if (Spell.METEOR.selected(stack)) {
			float t = ticks(partial);
			return (.92f*ease((t-36)/36) + .64f*ease((t-114)/6))*(1-ease(age(partial)));
		}
		if (!Spell.JUDGMENT.selected(stack)) return 0;
		float since = age(partial)*CLOSE;
		if (since > 0 && struck()) {
			return (1+1.3f*ease(since/4))*(1-ease((since-9)/(RECOVER-9)));
		}
		return ease((ticks(partial)-32)/41)*(1-ease((age(partial)-.46f)/.54f));
	}
}
