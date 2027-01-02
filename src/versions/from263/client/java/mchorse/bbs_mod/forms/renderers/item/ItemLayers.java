package mchorse.bbs_mod.forms.renderers.item;

import mchorse.bbs_mod.mixin.client.ItemLayerRenderStateAccessor;
import mchorse.bbs_mod.mixin.client.ItemRenderStateAccessor;
import mchorse.bbs_mod.mixin.client.LayerRenderStateAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import org.joml.Matrix4f;

import it.unimi.dsi.fastutil.ints.IntList;

import java.util.ArrayList;
import java.util.List;

/** The models the game draws an item with, one for each of its layers, for what only measures them. Render thread only. */
public final class ItemLayers
{
    /**
     * @param quads    the faces of the model
     * @param place    how the model asks to be placed where it is drawn
     * @param local    how the item asks to place the model, after that
     * @param particle the picture of its particles, or {@code null}
     * @param special whether the game draws the layer in its own way, and not with the quads of the model
     * @param tints   the colors of the layer by the index of its quads, -1 for none
     */
    public record Layer(List<BakedQuad> quads, ItemTransform place, Matrix4f local, TextureAtlasSprite particle, boolean special, int[] tints)
    {
        /** @return the color of the quads with an index, packed RGB */
        public int tint(int index)
        {
            return index >= 0 && index < this.tints.length ? this.tints[index] & 0xFFFFFF : 0xFFFFFF;
        }
    }

    /** The game has no list until the item has a color. */
    private static int[] tintsOf(ItemLayerRenderStateAccessor layer)
    {
        IntList tints = layer.bbs$tints();

        return tints == null ? new int[0] : tints.toIntArray();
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
                Material.Baked particle = layer.bbs$particle();

                out.add(new Layer(List.copyOf(layer.bbs$quads().all()), ((LayerRenderStateAccessor) (Object) layer).bbs$getTransform(), new Matrix4f(layer.bbs$local()), particle == null ? null : particle.sprite(), layer.bbs$special() != null, tintsOf(layer)));
            }
        }

        return out;
    }
}
