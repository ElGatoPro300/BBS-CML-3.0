package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.SavedBlockStates;
import mchorse.bbs_mod.utils.interps.IInterp;

import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public class BlockStateKeyframeFactory implements IKeyframeFactory<BlockState>
{
    @Override
    public BlockState fromData(BaseType data)
    {
        Tag nbt = data == null ? null : DataStorageUtils.toNbt(data);

        if (nbt == null)
        {
            return this.createEmpty();
        }

        return SavedBlockStates.read(nbt).orElseGet(this::createEmpty);
    }

    @Override
    public BaseType toData(BlockState value)
    {
        return SavedBlockStates.write(this.copy(value)).map(DataStorageUtils::fromNbt).orElseGet(MapType::new);
    }

    @Override
    public BlockState createEmpty()
    {
        return Blocks.AIR.defaultBlockState();
    }

    @Override
    public BlockState copy(BlockState value)
    {
        return value == null ? this.createEmpty() : value;
    }

    @Override
    public BlockState interpolate(BlockState preA, BlockState a, BlockState b, BlockState postB, IInterp interpolation, float x)
    {
        return this.copy(a);
    }
}
