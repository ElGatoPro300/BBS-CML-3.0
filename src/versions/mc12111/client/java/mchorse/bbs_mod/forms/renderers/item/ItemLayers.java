package mchorse.bbs_mod.forms.renderers.item;

import mchorse.bbs_mod.mixin.client.ItemLayerRenderStateAccessor;
import mchorse.bbs_mod.mixin.client.ItemRenderStateAccessor;
import mchorse.bbs_mod.mixin.client.LayerRenderStateAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** The models the game draws an item with, one for each of its layers, for what only measures them. Render thread only. */
public final class ItemLayers
{
    /**
     * @param quads    the faces of the model
     * @param place    how the model asks to be placed where it is drawn
     * @param particle the picture of its particles, or {@code null}
     * @param special whether the game draws the layer in its own way, and not with the quads of the model
     * @param tints   the colors of the layer by the index of its quads, -1 for none
     */
    public record Layer(List<BakedQuad> quads, ItemTransform place, TextureAtlasSprite particle, boolean special, int[] tints)
    {
        /** @return the color of the quads with an index, packed RGB */
        public int tint(int index)
        {
            return index >= 0 && index < this.tints.length ? this.tints[index] & 0xFFFFFF : 0xFFFFFF;
        }
    }

    private ItemLayers()
    {}

    public static List<Layer> of(ItemStack item, Level world, LivingEntity holder, ItemDisplayContext mode)
    {
        ItemStackRenderState state = new ItemStackRenderState();

        Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, item, mode, world, holder, 0);

        return of(state);
    }

    /** The layers as they are now: the game uses the same state again for other items. */
    public static List<Layer> of(ItemStackRenderState state)
    {
        ItemRenderStateAccessor layers = (ItemRenderStateAccessor) (Object) state;
        List<Layer> out = new ArrayList<>(layers.bbs$layerCount());

        for (int i = 0; i < layers.bbs$layerCount(); i++)
        {
            ItemLayerRenderStateAccessor layer = (ItemLayerRenderStateAccessor) (Object) layers.bbs$layers()[i];

            if (layer.bbs$special() != null || !layer.bbs$quads().isEmpty())
            {
                out.add(new Layer(List.copyOf(layer.bbs$quads()), ((LayerRenderStateAccessor) (Object) layer).bbs$getTransform(), layer.bbs$particle(), layer.bbs$special() != null, layer.bbs$tints().clone()));
            }
        }

        return out;
    }
}
