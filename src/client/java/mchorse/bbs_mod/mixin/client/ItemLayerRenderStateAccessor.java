package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.item.model.special.SpecialModelRenderer;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.texture.Sprite;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** What one layer of an item is drawn with. */
@Mixin(ItemRenderState.LayerRenderState.class)
public interface ItemLayerRenderStateAccessor
{
    @Accessor("quads")
    List<BakedQuad> bbs$quads();

    /** The one of its particles. */
    @Accessor("particle")
    Sprite bbs$particle();

    @Accessor("tints")
    int[] bbs$tints();

    /** What the game draws in its own way (a chest, a shield), or {@code null} for an item that has the quads of its model. */
    @Accessor("specialModelType")
    SpecialModelRenderer<Object> bbs$special();
}
