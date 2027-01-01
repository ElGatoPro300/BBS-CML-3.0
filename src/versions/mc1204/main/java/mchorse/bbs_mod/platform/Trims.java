package mchorse.bbs_mod.platform;

import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.armortrim.ArmorTrim;

/** The trim of a piece of armor. */
public final class Trims
{
    private Trims()
    {}

    /** @return {@code null} when it has none */
    public static ArmorTrim of(ItemStack stack, RegistryAccess registries)
    {
        return ArmorTrim.getTrim(registries, stack, true).orElse(null);
    }

    public static void set(ItemStack stack, ArmorTrim trim, RegistryAccess registries)
    {
        ArmorTrim.setTrim(registries, stack, trim);
    }

    public static void remove(ItemStack stack)
    {
        stack.removeTagKey(ArmorTrim.TAG_TRIM_ID);
    }

    /** Whether it is drawn in the same place as the armor, and not over it. */
    public static boolean isDecal(ArmorTrim trim)
    {
        return trim.pattern().value().decal();
    }
}
