package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.world.GameMode;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPlayerInteractionManager.class)
public interface PovInteractionModeAccessor
{
    @Accessor("gameMode")
    GameMode bbs$getPovGameMode();

    @Accessor("gameMode")
    void bbs$setPovGameMode(GameMode mode);
}
