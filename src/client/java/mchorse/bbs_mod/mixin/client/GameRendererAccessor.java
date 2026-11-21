package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface GameRendererAccessor
{
    @Accessor("fogRenderer")
    FogRenderer bbs$getFogRenderer();

    @Accessor("guiRenderer")
    GuiRenderer bbs$getGuiRenderer();
    @Accessor("screenEffectRenderer")
    ScreenEffectRenderer bbs$getPovScreenEffects();
}
