package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screens.Screen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Screen.class)
public interface ScreenMouseAccessor
{
    @Accessor("mouseX")
    void bbs$setMouseX(double mouseX);

    @Accessor("mouseY")
    void bbs$setMouseY(double mouseY);
}
