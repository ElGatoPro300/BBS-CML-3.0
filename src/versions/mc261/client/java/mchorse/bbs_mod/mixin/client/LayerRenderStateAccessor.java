package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.cuboid.ItemTransform;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How the model of an item asks to be placed in the hand (the display transformation of its json). */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface LayerRenderStateAccessor
{
    @Accessor("itemTransform")
    ItemTransform bbs$getTransform();
}
