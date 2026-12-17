package mchorse.bbs_mod.mixin.client;

import net.minecraft.entity.data.DataTracker;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Gives the capture the entries of the data tracker of an entity, with the ones that are at their default. */
@Mixin(DataTracker.class)
public interface DataTrackerEntriesAccessor
{
    @Accessor("entries")
    DataTracker.Entry<?>[] bbs$getEntries();
}
