package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.json.Transformation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How the model of an item asks to be placed in the hand (the display transformation of its json). */
@Mixin(ItemRenderState.LayerRenderState.class)
public interface LayerRenderStateAccessor
{
    @Accessor("transform")
    Transformation bbs$getTransform();
}
