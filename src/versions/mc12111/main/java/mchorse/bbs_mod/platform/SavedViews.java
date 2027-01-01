package mchorse.bbs_mod.platform;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import com.mojang.serialization.MapCodec;

/** Passes compounds to what the game saves its data with since 1.21.6, and back. */
public final class SavedViews
{
    private static final MapCodec<CompoundTag> ALL = MapCodec.assumeMapUnsafe(CompoundTag.CODEC);

    private SavedViews()
    {}

    /** Adds what the compound has to what is being saved. */
    public static void write(ValueOutput output, CompoundTag data)
    {
        output.store(ALL, data);
    }

    /** @return all that was saved, also what others wrote */
    public static CompoundTag read(ValueInput input)
    {
        return input.read(ALL).orElseGet(CompoundTag::new);
    }
}
