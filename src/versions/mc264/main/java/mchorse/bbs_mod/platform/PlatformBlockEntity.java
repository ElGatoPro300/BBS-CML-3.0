package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A block entity that is told when to write and read its data, with the registries of its world. */
public abstract class PlatformBlockEntity extends BlockEntity
{
    public PlatformBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state)
    {
        super(type, pos, state);
    }

    protected abstract void writeData(CompoundTag nbt, HolderLookup.Provider registries);

    protected abstract void readData(CompoundTag nbt, HolderLookup.Provider registries);

    /** What the game gives to read with is only sure to find the values by their name since 26.4. */
    private HolderLookup.Provider registriesOf(HolderGetter.Provider given)
    {
        if (given instanceof HolderLookup.Provider registries)
        {
            return registries;
        }

        return this.level != null ? this.level.registryAccess() : BBSMod.getRegistryManager();
    }

    /** All of it goes to the clients. */
    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries)
    {
        return BlockEntities.save(this, this.registriesOf(registries));
    }

    @Override
    protected void saveAdditional(ValueOutput output)
    {
        super.saveAdditional(output);
        CompoundTag nbt = new CompoundTag();

        this.writeData(nbt, this.registriesOf(null));
        SavedViews.write(output, nbt);
    }

    @Override
    public void loadAdditional(ValueInput input)
    {
        super.loadAdditional(input);
        this.readData(SavedViews.read(input), this.registriesOf(input.lookup()));
    }
}
