package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.GameModeSelectionScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameModeSelectionScreen.class)
public interface PovGameModeScreenAccessor
{
    @Accessor("gameMode")
    GameModeSelectionScreen.GameModeSelection bbs$getPovSelectedMode();

    @Accessor("gameMode")
    void bbs$setPovSelectedMode(GameModeSelectionScreen.GameModeSelection mode);

}
