package mchorse.bbs_mod.selectors;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.level.storage.TagValueOutput;

import java.util.IdentityHashMap;
import java.util.Map;

/** Client-side snapshots omit network-only leash references until their holders resolve. */
public final class EntitySelectorNbt
{
    public static CompoundTag capture(Entity entity, boolean includeType)
    {
        Map<Leashable, Leashable.LeashData> pending = new IdentityHashMap<>();

        try
        {
            /* Saving an entity also saves its passengers. Preserve their pending leashes too. */
            entity.getSelfAndPassengers().forEach(passenger ->
            {
                if (passenger instanceof Leashable leashable)
                {
                    Leashable.LeashData data = leashable.getLeashData();

                    if (data != null && data.leashHolder == null && data.delayedLeashInfo == null)
                    {
                        pending.put(leashable, data);
                        leashable.setLeashData(null);
                    }
                }
            });

            TagValueOutput view = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());

            if (includeType)
            {
                entity.saveAsPassenger(view);
            }
            else
            {
                entity.saveWithoutId(view);
            }

            return view.buildResult();
        }
        finally
        {
            for (Map.Entry<Leashable, Leashable.LeashData> entry : pending.entrySet())
            {
                entry.getKey().setLeashData(entry.getValue());
            }
        }
    }
}
