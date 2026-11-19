package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * Client-side pick-block guard for locked model blocks.
 */
public final class ModelBlockPickGuard
{
    public static boolean isDenied(BlockView world, BlockPos pos)
    {
        if (!(world instanceof World actualWorld) || !actualWorld.isClient)
        {
            return false;
        }

        return actualWorld.getBlockEntity(pos) instanceof ModelBlockEntity
            && !AssetLockClient.canEdit(AssetLockType.MODEL_BLOCK, AssetLockManager.modelBlockId(actualWorld, pos));
    }

    private ModelBlockPickGuard()
    {}
}
