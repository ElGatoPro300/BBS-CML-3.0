package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface PovEffectCaptureAccessor
{
    @Accessor("floatingItem")
    ItemStack bbs$getPovFloatingItem();

    @Accessor("floatingItemTimeLeft")
    int bbs$getPovFloatingTime();

    @Accessor("floatingItemWidth")
    float bbs$getPovFloatingX();

    @Accessor("floatingItemHeight")
    float bbs$getPovFloatingY();

    @Accessor("ticks")
    int bbs$getPovRendererTicks();
}
