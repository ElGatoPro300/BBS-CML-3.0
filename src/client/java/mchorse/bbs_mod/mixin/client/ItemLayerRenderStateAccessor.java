package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.item.model.special.SpecialModelRenderer;
import net.minecraft.client.render.model.BakedModel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What one layer of an item is drawn with. */
@Mixin(ItemRenderState.LayerRenderState.class)
public interface ItemLayerRenderStateAccessor
{
    @Accessor("model")
    BakedModel bbs$model();

    @Accessor("tints")
    int[] bbs$tints();

    /** What the game draws in its own way (a chest, a shield), or {@code null} for an item that has the quads of its model. */
    @Accessor("specialModelType")
    SpecialModelRenderer<Object> bbs$special();
}
