package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.render.item.ItemRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The layers of an item as the game filled them, which the model of a resource pack decides. */
@Mixin(ItemRenderState.class)
public interface ItemRenderStateAccessor
{
    @Accessor("layers")
    ItemRenderState.LayerRenderState[] bbs$getLayers();

    @Accessor("layerCount")
    int bbs$getLayerCount();
}
