package mchorse.bbs_mod.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** Saves and loads block entities. Only the versions since 1.20.5 use the registries. */
public final class BlockEntities
{
    private BlockEntities()
    {}

    public static CompoundTag save(BlockEntity entity, HolderLookup.Provider registries)
    {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);

        entity.saveWithId(output);

        return output.buildResult();
    }

    /** What the clients are sent of it. */
    public static CompoundTag update(BlockEntity entity, HolderLookup.Provider registries)
    {
        return entity.getUpdateTag(registries);
    }

    /** @return {@code null} when the data is not of a block entity */
    public static BlockEntity load(BlockPos pos, BlockState state, CompoundTag data, HolderLookup.Provider registries)
    {
        return BlockEntity.loadStatic(pos, state, data, registries);
    }

    /** Gives the data to an entity that exists. */
    public static void read(BlockEntity entity, CompoundTag data, HolderLookup.Provider registries)
    {
        entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, data));
    }
}
