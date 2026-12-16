package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiGraphicsExtractor.class)
public interface ScreenMouseAccessor
{
    @Mutable
    @Accessor("mouseX")
    void bbs$setMouseX(int mouseX);

    @Mutable
    @Accessor("mouseY")
    void bbs$setMouseY(int mouseY);
}
