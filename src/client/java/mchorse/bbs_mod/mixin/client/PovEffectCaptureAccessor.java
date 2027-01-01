package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface PovEffectCaptureAccessor
{
    @Accessor("itemActivationItem")
    ItemStack bbs$getPovFloatingItem();

    @Accessor("itemActivationTicks")
    int bbs$getPovFloatingTime();

    @Accessor("itemActivationOffX")
    float bbs$getPovFloatingX();

    @Accessor("itemActivationOffY")
    float bbs$getPovFloatingY();

    @Accessor("confusionAnimationTick")
    int bbs$getPovRendererTicks();
}
