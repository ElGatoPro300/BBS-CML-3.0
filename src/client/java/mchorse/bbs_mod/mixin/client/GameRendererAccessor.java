package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.fog.FogRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface GameRendererAccessor
{
    @Accessor("fogRenderer")
    FogRenderer bbs$getFogRenderer();

    @Accessor("guiRenderer")
    GuiRenderer bbs$getGuiRenderer();
    @Accessor("overlayRenderer")
    InGameOverlayRenderer bbs$getPovScreenEffects();
}
