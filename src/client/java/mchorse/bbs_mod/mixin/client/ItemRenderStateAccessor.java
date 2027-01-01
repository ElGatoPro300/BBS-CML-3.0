package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The layers an item is drawn in, which are measured without drawing them. Only the first {@link #bbs$layerCount} are of the item. */
@Mixin(ItemStackRenderState.class)
public interface ItemRenderStateAccessor
{
    @Accessor("displayContext")
    ItemDisplayContext bbs$mode();

    @Accessor("isLeftHand")
    boolean bbs$leftHand();

    @Accessor("activeLayerCount")
    int bbs$layerCount();

    @Accessor("layers")
    ItemStackRenderState.LayerRenderState[] bbs$layers();
}
