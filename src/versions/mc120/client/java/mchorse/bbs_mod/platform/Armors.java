package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;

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

    /** The pictures a piece is painted with, one over another. */
    public static List<Layer> layers(ArmorItem item, ItemStack stack, boolean leggings)
    {
        ResourceLocation base = ActorEntityRenderer.armorRenderer.getArmorTexture(item, leggings, null);

        return item instanceof DyeableArmorItem dyeable
            ? List.of(new Layer(base, dyeable.getColor(stack)), new Layer(ActorEntityRenderer.armorRenderer.getArmorTexture(item, leggings, "overlay"), -1))
            : List.of(new Layer(base, -1));
    }

    /** @param tint the color the picture is multiplied by */
    public record Layer(ResourceLocation texture, int tint)
    {}
}
