package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.GameModeSwitcherScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameModeSwitcherScreen.class)
public interface PovGameModeScreenAccessor
{
    @Accessor("gameMode")
    GameModeSwitcherScreen.GameModeSelection bbs$getPovSelectedMode();

    @Accessor("gameMode")
    void bbs$setPovSelectedMode(GameModeSwitcherScreen.GameModeSelection mode);

}
