package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screens.debug.GameModeSwitcherScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameModeSwitcherScreen.class)
public interface PovGameModeScreenAccessor
{
    @Accessor("currentlyHovered")
    GameModeSwitcherScreen.GameModeIcon bbs$getPovSelectedMode();

    @Accessor("currentlyHovered")
    void bbs$setPovSelectedMode(GameModeSwitcherScreen.GameModeIcon mode);

}
