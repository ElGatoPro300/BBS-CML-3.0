package mchorse.bbs_mod.api.events;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;

/**
 * Callback queried by {@link mchorse.bbs_mod.blocks.ModelBlock} before copying block entity NBT
 * via pick-block.
 */
public interface ModelBlockPickCallback
{
    public static final Event<ModelBlockPickCallback> EVENT = EventFactory.createArrayBacked(ModelBlockPickCallback.class, (listeners) ->
    {
        return (world, pos) ->
        {
            for (ModelBlockPickCallback listener : listeners)
            {
                if (!listener.allowPick(world, pos))
                {
                    return false;
                }
            }

            return true;
        };
    });

    public boolean allowPick(LevelReader world, BlockPos pos);
}
