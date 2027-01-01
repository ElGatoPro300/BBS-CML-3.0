package mchorse.bbs_mod.forms.renderers.item;

import mchorse.bbs_mod.mixin.client.ItemLayerRenderStateAccessor;
import mchorse.bbs_mod.mixin.client.ItemRenderStateAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.BakedModel;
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
     * @param special whether the game draws the layer in its own way, and not with the quads of the model
     * @param tints   the colors of the layer by the index of its quads, -1 for none
     */
    public record Layer(BakedModel model, boolean special, int[] tints)
    {
        /** @return the color of the quads with an index, packed RGB */
        public int tint(int index)
        {
            return index >= 0 && index < this.tints.length ? this.tints[index] & 0xFFFFFF : 0xFFFFFF;
        }
    }

    private ItemLayers()
    {}

    public static List<Layer> of(ItemStack item, Level world, LivingEntity holder, ItemDisplayContext mode, boolean left)
    {
        ItemStackRenderState state = new ItemStackRenderState();

        Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, item, mode, left, world, holder, 0);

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

            if (layer.bbs$model() != null)
            {
                out.add(new Layer(layer.bbs$model(), layer.bbs$special() != null, layer.bbs$tints().clone()));
            }
        }

        return out;
    }
}
