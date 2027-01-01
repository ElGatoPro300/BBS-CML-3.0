package mchorse.bbs_mod.platform;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.armortrim.ArmorTrim;

import java.util.List;

/** A piece of armor as it is worn: its pictures, its color and its trim. */
public final class WornArmor
{
    private final ItemStack stack;
    private final ArmorItem item;

    private WornArmor(ItemStack stack, ArmorItem item)
    {
        this.stack = stack;
        this.item = item;
    }

    /** @return {@code null} when the stack is not armor of that slot */
    public static WornArmor in(ItemStack stack, EquipmentSlot slot)
    {
        return stack != null && stack.getItem() instanceof ArmorItem item && item.getEquipmentSlot() == slot ? new WornArmor(stack, item) : null;
    }

    public ResourceLocation texture(boolean leggings, String overlay)
    {
        return Ids.of("minecraft", "textures/models/armor/" + Armors.materialName(this.item) + "_layer_" + (leggings ? 2 : 1) + (overlay == null ? "" : "_" + overlay) + ".png");
    }

    /** @return the color it is dyed with, or {@code null} */
    public Integer color()
    {
        return Armors.color(this.item, this.stack);
    }

    /** The pictures it is painted with, one over another. */
    public List<Layer> layers(boolean leggings)
    {
        return Armors.layers(this, this.item, this.stack, leggings);
    }

    /** @return {@code null} when it has none */
    public WornTrim trim(RegistryAccess registries)
    {
        ArmorTrim trim = Trims.of(this.stack, registries);

        return trim == null ? null : new WornTrim(trim, this.item);
    }

    /** @param tint the color the picture is multiplied by */
    public record Layer(ResourceLocation texture, int tint)
    {}
}
