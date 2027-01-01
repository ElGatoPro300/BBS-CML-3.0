package mchorse.bbs_mod.platform;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.DyeableArmorItem;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** The materials of the armor. */
public final class Armors
{
    private Armors()
    {}

    /** The name the textures of a piece of armor begin with. */
    public static String materialName(ArmorItem item)
    {
        return item.getMaterial().getName();
    }

    /** @return the color it is dyed with, or {@code null} */
    public static Integer color(ArmorItem item, ItemStack stack)
    {
        return item instanceof DyeableArmorItem dyeable ? dyeable.getColor(stack) : null;
    }

    /** The pictures a piece is painted with, one over another. */
    public static List<WornArmor.Layer> layers(WornArmor armor, ArmorItem item, ItemStack stack, boolean leggings)
    {
        ResourceLocation base = armor.texture(leggings, null);

        return item instanceof DyeableArmorItem dyeable
            ? List.of(new WornArmor.Layer(base, dyeable.getColor(stack)), new WornArmor.Layer(armor.texture(leggings, "overlay"), -1))
            : List.of(new WornArmor.Layer(base, -1));
    }
}
