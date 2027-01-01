package mchorse.bbs_mod.platform;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.item.DyeColor;

import java.util.Optional;

/** The color of the shulkers. */
public final class ShulkerColors
{
    private ShulkerColors()
    {}

    public static void set(Shulker shulker, Optional<DyeColor> color)
    {
        shulker.setComponent(DataComponents.SHULKER_COLOR, color.orElse(null));
    }
}
