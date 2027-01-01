package mchorse.bbs_mod.platform;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.stats.RecipeBookSettings;

/** Which recipes the book of the player shows. */
public final class RecipeBooks
{
    private RecipeBooks()
    {}

    public static CompoundTag write(RecipeBookSettings settings)
    {
        return RecipeBookSettings.MAP_CODEC.codec().encodeStart(NbtOps.INSTANCE, settings)
            .result().filter(CompoundTag.class::isInstance).map(CompoundTag.class::cast).orElseGet(CompoundTag::new);
    }

    public static RecipeBookSettings read(CompoundTag data)
    {
        return RecipeBookSettings.MAP_CODEC.codec().parse(NbtOps.INSTANCE, data).result().orElseGet(RecipeBookSettings::new);
    }
}
