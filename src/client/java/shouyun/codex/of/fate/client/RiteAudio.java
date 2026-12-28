package shouyun.codex.of.fate.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.RiteTimeline;

/** A stereo perspective for the listener plus positional sounds belonging to this altar only. */
final class RiteAudio {
	private final List<SoundInstance> voices = new ArrayList<>();
	private final Vec3 altar;

	RiteAudio(Vec3 altar) { this.altar = altar; }

	private void start(SoundInstance voice) {
		voices.add(voice);
		Minecraft.getInstance().getSoundManager().play(voice);
	}

	void stop() {
		var manager = Minecraft.getInstance().getSoundManager();
		voices.forEach(manager::stop);
		voices.clear();
	}

	private void layer(String name) {
		start(new SimpleSoundInstance(CodexOfFate.id("rite." + name), SoundSource.BLOCKS,
				.86f, 1, SoundInstance.createUnseededRandom(), false, 0,
				SoundInstance.Attenuation.NONE, 0, 0, 0, true));
	}

	private void at(Vec3 offset, SoundEvent sound, float volume, float pitch) {
		Vec3 p = altar.add(offset);
		start(new SimpleSoundInstance(sound, SoundSource.BLOCKS, volume, pitch,
				SoundInstance.createUnseededRandom(), p.x, p.y, p.z));
	}

	void tick(int tick, float previous, float frame) {
		// Re-anchor at quiet transitions so long network or rendering stalls
		// cannot offset every subsequent movement. Boundaries are in ticks.
		switch (tick) {
			case 1 -> layer("storm");
			case 153 -> layer("procession");
			case 426 -> layer("gaze");
			case 649 -> layer("binding");
		}
		if (tick % 40 == 0) {
			var manager = Minecraft.getInstance().getSoundManager();
			voices.removeIf(sound -> !manager.isActive(sound));
		}
		if (frame >= 78 && previous < 151) {
			for (int i = 0; i < RiteWeather.PILLARS.length; i++) {
				var socket = RiteWeather.PILLARS[i];
				int rise = 79 + i * 4, ignite = RiteWeather.ignition(i);
				if (previous < rise && frame >= rise)
					at(new Vec3(socket[0], 1, socket[1]), SoundEvents.SOUL_ESCAPE.value(), .36f, .66f + .045f * i);
				if (previous < ignite && frame >= ignite)
					at(new Vec3(socket[0], 5, socket[1]), SoundEvents.FIRECHARGE_USE, .38f, .7f + .052f * i);
			}
		}
		for (int k = (int)previous + 1; k <= (int)frame; k++) {
			var stone = new Vec3(0, 1, 0);
			var book = new Vec3(0, 2.7, 0);
			switch (k) {
				case 3 -> at(stone, SoundEvents.RESPAWN_ANCHOR_CHARGE, .18f, .71f);
				case 12, 22, 32, 42 -> at(stone, SoundEvents.LIGHTNING_BOLT_IMPACT, .19f, 1.4f - k*.016f);
				case 154, 179 -> at(new Vec3(k == 154 ? -3 : 3, 0, 1), SoundEvents.WARDEN_EMERGE, .36f, k == 154 ? .84f : 1.12f);
				case 169 -> at(new Vec3(4, 1, -2), SoundEvents.SKELETON_AMBIENT, .37f, .79f);
				case 198 -> at(new Vec3(-4, 1, 1), SoundEvents.ZOMBIE_AMBIENT, .37f, .66f);
				case 220 -> at(book, SoundEvents.SOUL_ESCAPE.value(), .39f, .62f);
				case RiteTimeline.EYE_OPEN -> at(new Vec3(0, 6, 0), SoundEvents.WARDEN_SONIC_BOOM, .23f, .58f);
				case 337 -> at(book, SoundEvents.WARDEN_SONIC_CHARGE, .23f, .72f);
				case 418, 425, 432 -> at(book, SoundEvents.BOOK_PAGE_TURN, .24f, .82f+.044f*(k-418));
				case 441, 504, 538 -> at(book, SoundEvents.AMETHYST_BLOCK_CHIME, .36f, k==504 ? 1.45f : .82f);
				case 463, 476, 495 -> at(book, SoundEvents.BOOK_PAGE_TURN, .52f, k==495 ? .73f : 1.07f);
			}
		}
	}
}
