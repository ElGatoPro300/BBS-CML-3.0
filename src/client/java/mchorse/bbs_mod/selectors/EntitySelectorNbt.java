package mchorse.bbs_mod.selectors;

import net.minecraft.entity.Entity;
import net.minecraft.entity.Leashable;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.util.ErrorReporter;

import java.util.IdentityHashMap;
import java.util.Map;

/** Client-side snapshots omit network-only leash references until their holders resolve. */
public final class EntitySelectorNbt
{
    public static NbtCompound capture(Entity entity, boolean includeType)
    {
        Map<Leashable, Leashable.LeashData> pending = new IdentityHashMap<>();

        try
        {
            /* Saving an entity also saves its passengers. Preserve their pending leashes too. */
            entity.streamSelfAndPassengers().forEach(passenger ->
            {
                if (passenger instanceof Leashable leashable)
                {
                    Leashable.LeashData data = leashable.getLeashData();

                    if (data != null && data.leashHolder == null && data.unresolvedLeashData == null)
                    {
                        pending.put(leashable, data);
                        leashable.setLeashData(null);
                    }
                }
            });

            NbtWriteView view = NbtWriteView.create(ErrorReporter.EMPTY, entity.getRegistryManager());

            if (includeType)
            {
                entity.saveSelfData(view);
            }
            else
            {
                entity.writeData(view);
            }

            return view.getNbt();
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
