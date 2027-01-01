package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A block entity that is told when to write and read its data, with the registries of its world. */
public abstract class PlatformBlockEntity extends BlockEntity
{
    public PlatformBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state)
    {
        super(type, pos, state);
    }

    protected abstract void writeData(CompoundTag nbt, HolderLookup.Provider registries);

    protected abstract void readData(CompoundTag nbt, HolderLookup.Provider registries);

    /** All of it goes to the clients. */
    @Override
    public CompoundTag getUpdateTag()
    {
        return this.saveWithoutMetadata();
    }

    @Override
    protected void saveAdditional(CompoundTag nbt)
    {
        super.saveAdditional(nbt);
        this.writeData(nbt, this.registries());
    }

    @Override
    public void load(CompoundTag nbt)
    {
        super.load(nbt);
        this.readData(nbt, this.registries());
    }

    private HolderLookup.Provider registries()
    {
        return this.level != null ? this.level.registryAccess() : BBSMod.getRegistryManager();
    }
}
