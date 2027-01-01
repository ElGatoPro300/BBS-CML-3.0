package mchorse.bbs_mod.platform;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.stats.RecipeBookSettings;

/** Which recipes the book of the player shows. */
public final class RecipeBooks
{
    private RecipeBooks()
    {}

    public static CompoundTag write(RecipeBookSettings settings)
    {
        CompoundTag data = new CompoundTag();

        settings.write(data);

        return data;
    }

    public static RecipeBookSettings read(CompoundTag data)
    {
        return RecipeBookSettings.read(data);
    }
}
