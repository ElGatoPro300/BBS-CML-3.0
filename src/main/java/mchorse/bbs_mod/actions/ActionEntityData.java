package mchorse.bbs_mod.actions;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.storage.NbtReadView;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.util.ErrorReporter;

/** Bridges action snapshots to the version-specific entity storage contract. */
public final class ActionEntityData
{
    private ActionEntityData()
    {}

    public static NbtCompound capture(Entity entity)
    {
        NbtWriteView view = NbtWriteView.create(ErrorReporter.EMPTY, entity.getEntityWorld().getRegistryManager());
        entity.writeData(view);
        return view.getNbt();
    }

    public static void restore(Entity entity, NbtCompound data)
    {
        entity.readData(NbtReadView.create(ErrorReporter.EMPTY, entity.getEntityWorld().getRegistryManager(), data));
    }
}
