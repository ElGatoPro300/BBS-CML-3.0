package mchorse.bbs_mod.forms.renderers.item;

import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

/** The model the game draws an item with, which is only one in this version, for what only measures it. Render thread only. */
public final class ItemLayers
{
    /** @param special whether the game draws it in its own way, and not with the quads of the model */
    public record Layer(BakedModel model, boolean special, ItemStack stack)
    {
        /** @return the color of the quads with an index, packed RGB */
        public int tint(int index)
        {
            ItemColor provider = ColorProviderRegistry.ITEM.get(this.stack.getItem());

            return provider == null ? 0xFFFFFF : provider.getColor(this.stack, index) & 0xFFFFFF;
        }
    }

    private ItemLayers()
    {}

    public static List<Layer> of(ItemStack item, Level world, LivingEntity holder, ItemDisplayContext mode, boolean left)
    {
        if (item.isEmpty())
        {
            return List.of();
        }

        BakedModel model = modelOf(item, world, holder);

        return List.of(new Layer(model, model.isCustomRenderer(), item));
    }

    /** @return whether the game draws the item in its own way (a shield, a trident, a banner, a chest, a head) */
    public static boolean isSpecial(ItemStack item, Level world)
    {
        return modelOf(item, world, null).isCustomRenderer();
    }

    /** @return what two items that look the same share: their overrides pick another model (a bow at each pull) */
    public static Object key(ItemStack item, Level world)
    {
        return modelOf(item, world, null);
    }

    private static BakedModel modelOf(ItemStack item, Level world, LivingEntity holder)
    {
        return Minecraft.getInstance().getItemRenderer().getModel(item, world, holder, 0);
    }
}
