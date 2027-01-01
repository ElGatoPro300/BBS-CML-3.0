package mchorse.bbs_mod.platform;

import net.minecraft.core.component.DataComponents;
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

    /** @return the color it is dyed with, or {@code null} */
    public static Integer color(ArmorItem item, ItemStack stack)
    {
        DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);

        return dyed == null ? null : dyed.rgb();
    }

    /** The pictures a piece is painted with, one over another. */
    public static List<WornArmor.Layer> layers(WornArmor armor, ArmorItem item, ItemStack stack, boolean leggings)
    {
        List<WornArmor.Layer> layers = new ArrayList<>();

        for (ArmorMaterial.Layer layer : item.getMaterial().value().layers())
        {
            layers.add(new WornArmor.Layer(layer.texture(leggings), layer.dyeable() ? DyedItemColor.getOrDefault(stack, -6265536) : -1));
        }

        return layers;
    }
}
