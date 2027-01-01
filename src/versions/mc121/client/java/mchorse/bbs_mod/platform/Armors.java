package mchorse.bbs_mod.platform;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

import java.util.ArrayList;
import java.util.List;

/** The materials of the armor. */
public final class Armors
{
    private Armors()
    {}

    /** The name the textures of a piece of armor begin with. */
    public static String materialName(ArmorItem item)
    {
        return item.getMaterial().unwrapKey().map((key) -> key.location().getPath()).orElse("unknown");
    }

    /** The pictures a piece is painted with, one over another. */
    public static List<Layer> layers(ArmorItem item, ItemStack stack, boolean leggings)
    {
        List<Layer> layers = new ArrayList<>();

        for (ArmorMaterial.Layer layer : item.getMaterial().value().layers())
        {
            layers.add(new Layer(layer.texture(leggings), layer.dyeable() ? DyedItemColor.getOrDefault(stack, -6265536) : -1));
        }

        return layers;
    }

    /** @param tint the color the picture is multiplied by */
    public record Layer(ResourceLocation texture, int tint)
    {}
}
