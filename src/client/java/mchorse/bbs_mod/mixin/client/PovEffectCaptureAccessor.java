package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(InGameOverlayRenderer.class)
public interface PovEffectCaptureAccessor
{
    @Accessor("floatingItem")
    ItemStack bbs$getPovFloatingItem();

    @Accessor("floatingItemTimer")
    int bbs$getPovFloatingTime();

    @Accessor("floatingItemOffsetX")
    float bbs$getPovFloatingX();

    @Accessor("floatingItemOffsetY")
    float bbs$getPovFloatingY();
}
