package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.level.GameType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MultiPlayerGameMode.class)
public interface PovInteractionModeAccessor
{
    @Accessor("localPlayerMode")
    GameType bbs$getPovGameMode();

    @Accessor("localPlayerMode")
    void bbs$setPovGameMode(GameType mode);
}
