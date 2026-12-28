package shouyun.codex.of.fate;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

public final class WatchingGrimoireItem extends Item implements GeoItem {
	private static final RawAnimation WATCH = RawAnimation.begin().thenLoop("animation.grimoire.watch");
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	// GeckoLib's Object return type keeps client-only renderer classes off the common classpath.
	private Object provider;

	public WatchingGrimoireItem() {
		super(new Properties().stacksTo(1).rarity(Rarity.EPIC));
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		lines.add(Component.translatable("spell.codex-of-fate.switch", Component.keybind("key.codex-of-fate.wheel"))
				.withStyle(ChatFormatting.YELLOW));
		Spell spell = Spell.current(stack);
		lines.add(Component.translatable(spell.key).withStyle(ChatFormatting.GOLD));
		lines.add(spell.costText().withStyle(ChatFormatting.AQUA));
		if (spell.movement()) {
			lines.add(Component.translatable(spell.key + ".use", Component.keybind("key.codex-of-fate.travel"))
					.withStyle(ChatFormatting.AQUA));
			return;
		}
		if (spell == Spell.SEVERANCE) {
			lines.add(Component.translatable(spell.key + ".use", Severance.RADIUS).withStyle(ChatFormatting.GRAY));
			lines.add(Component.translatable(spell.key + ".execute").withStyle(ChatFormatting.RED));
			return;
		}
		if (spell != Spell.JUDGMENT) {
			lines.add(Component.translatable(spell.key + ".use").withStyle(
					spell == Spell.RESTORE ? ChatFormatting.AQUA : ChatFormatting.RED));
			return;
		}
		lines.add(Component.translatable("spell.codex-of-fate.judgment.use", Judgment.CHARGE / 20, (int) Judgment.RADIUS)
				.withStyle(ChatFormatting.GRAY));
		lines.add(Component.translatable("spell.codex-of-fate.judgment.spares").withStyle(ChatFormatting.DARK_GRAY));
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		Spell spell = Spell.current(stack);
		if (TravelCast.busy(player)) return InteractionResultHolder.fail(stack);
		if (spell.movement()) {
			if (level.isClientSide) player.displayClientMessage(Component.translatable(spell.key + ".use",
					Component.keybind("key.codex-of-fate.travel")), true);
			return InteractionResultHolder.pass(stack);
		}
		if (spell == Spell.METEOR ? !Meteor.begin(player) : !Mana.available(player, spell))
			return InteractionResultHolder.fail(stack);
		player.startUsingItem(hand);
		level.playSound(player, player, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, .75f);
		return InteractionResultHolder.consume(player.getItemInHand(hand));
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity entity) {
		return switch (Spell.current(stack)) {
			case SHADOW, PASSAGE -> 0;
			case RIFT, SEVERANCE -> 72000;
			case RESTORE -> Spell.RESTORE_TICKS;
			case METEOR -> Meteor.CAST;
			case JUDGMENT -> Judgment.CHARGE;
		};
	}

	@Override
	public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
		if (entity instanceof ServerPlayer player && Spell.METEOR.selected(stack)) Meteor.cancel(player);
	}

	@Override
	public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
		if (!(level instanceof ServerLevel server) || !(entity instanceof ServerPlayer player)) return;
		if (Spell.SEVERANCE.selected(stack)) {
			Severance.channel(server, player, player.getTicksUsingItem());
			return;
		}
		if (!Spell.JUDGMENT.selected(stack)) return;
		if (remaining % 5 == 0) Judgment.mark(server, player);
		if (remaining == 66) {
			server.playSound(null, entity, SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1, .65f);
		}
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
		if (level instanceof ServerLevel server && entity instanceof ServerPlayer player) {
			switch (Spell.current(stack)) {
				case JUDGMENT -> {
					if (Mana.spend(player, Spell.JUDGMENT)) Judgment.strike(server, player);
				}
				case RESTORE -> EarthRift.restore(player);
				case METEOR -> Meteor.commit(player);
				case RIFT -> { } // Mouse release sends the stroke separately.
				case SEVERANCE -> { } // Paid and resolved during use.
			}
		}
		return stack;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "gaze", 0, state -> state.setAndContinue(WATCH)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}

	public void setRenderProvider(Object provider) {
		this.provider = provider;
	}

	@Override
	public Object getRenderProvider() {
		return provider;
	}
}
