package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.BakedModel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What one layer of an item is drawn with. */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface ItemLayerRenderStateAccessor
{
    @Accessor("model")
    BakedModel bbs$model();

    @Accessor("tintLayers")
    int[] bbs$tints();

    /** What the game draws in its own way (a chest, a shield), or {@code null} for an item that has the quads of its model. */
    @Accessor("specialRenderer")
    SpecialModelRenderer<Object> bbs$special();
}
