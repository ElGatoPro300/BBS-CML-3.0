package mchorse.bbs_mod.actions;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** Bridges action snapshots to the version-specific entity storage contract. */
public final class ActionEntityData
{
    private ActionEntityData()
    {}

    public static CompoundTag capture(Entity entity)
    {
        TagValueOutput view = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.level().registryAccess());
        entity.saveWithoutId(view);
        return view.buildResult();
    }

    public static void restore(Entity entity, CompoundTag data)
    {
        entity.load(TagValueInput.create(ProblemReporter.DISCARDING, entity.level().registryAccess(), data));
    }
}
