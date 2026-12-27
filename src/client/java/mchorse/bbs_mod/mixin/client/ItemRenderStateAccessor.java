package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.item.ModelTransformationMode;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The layers an item is drawn in, which are measured without drawing them. Only the first {@link #bbs$layerCount} are of the item. */
@Mixin(ItemRenderState.class)
public interface ItemRenderStateAccessor
{
    @Accessor("modelTransformationMode")
    ModelTransformationMode bbs$mode();

    @Accessor("leftHand")
    boolean bbs$leftHand();

    @Accessor("layerCount")
    int bbs$layerCount();

    @Accessor("layers")
    ItemRenderState.LayerRenderState[] bbs$layers();
}
