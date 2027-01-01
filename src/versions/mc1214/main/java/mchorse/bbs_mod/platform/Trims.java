package mchorse.bbs_mod.platform;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.trim.ArmorTrim;

/** The trim of a piece of armor. */
public final class Trims
{
    private Trims()
    {}

    /** @return {@code null} when it has none */
    public static ArmorTrim of(ItemStack stack, RegistryAccess registries)
    {
        return stack.get(DataComponents.TRIM);
    }

    public static void set(ItemStack stack, ArmorTrim trim, RegistryAccess registries)
    {
        stack.set(DataComponents.TRIM, trim);
    }

    public static void remove(ItemStack stack)
    {
        stack.remove(DataComponents.TRIM);
    }

    /** Whether it is drawn in the same place as the armor, and not over it. */
    public static boolean isDecal(ArmorTrim trim)
    {
        return trim.pattern().value().decal();
    }
}
