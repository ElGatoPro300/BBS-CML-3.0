package mchorse.bbs_mod.platform;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.equipment.trim.ArmorTrim;

import java.util.List;

/** A piece of armor as it is worn: its pictures, its color and its trim. */
public final class WornArmor
{
    private final ItemStack stack;
    private final ResourceKey<EquipmentAsset> asset;

    private WornArmor(ItemStack stack, ResourceKey<EquipmentAsset> asset)
    {
        this.stack = stack;
        this.asset = asset;
    }

    /** @return {@code null} when the stack is not armor of that slot */
    public static WornArmor in(ItemStack stack, EquipmentSlot slot)
    {
        /* The wings are worn in the slot of the chest too */
        Equippable equippable = stack == null || stack.is(Items.ELYTRA) ? null : stack.get(DataComponents.EQUIPPABLE);

        return equippable != null && equippable.slot() == slot && equippable.assetId().isPresent() ? new WornArmor(stack, equippable.assetId().get()) : null;
    }

    public ResourceLocation texture(boolean leggings, String overlay)
    {
        return Ids.of("minecraft", "textures/entity/equipment/" + (leggings ? "humanoid_leggings" : "humanoid") + "/" + this.asset.location().getPath() + (overlay == null ? "" : "_" + overlay) + ".png");
    }

    /** @return the color it is dyed with, or {@code null} */
    public Integer color()
    {
        DyedItemColor dyed = this.stack.get(DataComponents.DYED_COLOR);

        return dyed == null ? null : dyed.rgb();
    }

    /** The pictures it is painted with, one over another. */
    public List<Layer> layers(boolean leggings)
    {
        Layer base = new Layer(this.texture(leggings, null), this.stack.is(ItemTags.DYEABLE) ? DyedItemColor.getOrDefault(this.stack, DyedItemColor.LEATHER_COLOR) : -1);

        /* Only what can be dyed has a picture over it that keeps its own color */
        return this.stack.is(ItemTags.DYEABLE) ? List.of(base, new Layer(this.texture(leggings, "overlay"), -1)) : List.of(base);
    }

    /** @return {@code null} when it has none */
    public WornTrim trim(RegistryAccess registries)
    {
        ArmorTrim trim = Trims.of(this.stack, registries);

        return trim == null ? null : new WornTrim(trim, this.asset);
    }

    /** @param tint the color the picture is multiplied by */
    public record Layer(ResourceLocation texture, int tint)
    {}
}
