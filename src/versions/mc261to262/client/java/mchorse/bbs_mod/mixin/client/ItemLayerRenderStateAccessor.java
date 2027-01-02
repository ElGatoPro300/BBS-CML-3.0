package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import org.joml.Matrix4f;

import it.unimi.dsi.fastutil.ints.IntList;

import java.util.List;

/** What one layer of an item is drawn with. */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface ItemLayerRenderStateAccessor
{
    @Accessor("quads")
    List<BakedQuad> bbs$quads();

    /** The one of its particles. */
    @Accessor("particleMaterial")
    Material.Baked bbs$particle();

    @Accessor("localTransform")
    Matrix4f bbs$local();

    @Accessor("tintLayers")
    IntList bbs$tints();

    /** What the game draws in its own way (a chest, a shield), or {@code null} for an item that has the quads of its model. */
    @Accessor("specialRenderer")
    SpecialModelRenderer<Object> bbs$special();
}
