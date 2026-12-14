package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.item.ItemStackRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The layers of an item as the game filled them, which the model of a resource pack decides. */
@Mixin(ItemStackRenderState.class)
public interface ItemRenderStateAccessor
{
    @Accessor("layers")
    ItemStackRenderState.LayerRenderState[] bbs$getLayers();

    @Accessor("activeLayerCount")
    int bbs$getLayerCount();
}
