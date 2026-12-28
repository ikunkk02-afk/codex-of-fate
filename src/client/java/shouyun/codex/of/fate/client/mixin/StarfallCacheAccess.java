package shouyun.codex.of.fate.client.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPacketListener.class)
public interface StarfallCacheAccess {
	@Accessor("serverChunkRadius")
	int codexOfFate$serverRadius();
}
