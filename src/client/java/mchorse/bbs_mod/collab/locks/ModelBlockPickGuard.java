package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;

/**
 * Client-side pick-block guard for locked model blocks.
 */
public final class ModelBlockPickGuard
{
    public static boolean isDenied(LevelReader world, BlockPos pos)
    {
        if (!(world instanceof Level actualWorld) || !actualWorld.isClientSide())
        {
            return false;
        }

        return actualWorld.getBlockEntity(pos) instanceof ModelBlockEntity
            && !AssetLockClient.canEdit(AssetLockType.MODEL_BLOCK, AssetLockManager.modelBlockId(actualWorld, pos));
    }

    private ModelBlockPickGuard()
    {}
}
