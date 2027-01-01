package mchorse.bbs_mod.mixin.client;

import net.minecraft.network.syncher.SynchedEntityData;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Gives the capture the entries of the data tracker of an entity, with the ones that are at their default. */
@Mixin(SynchedEntityData.class)
public interface DataTrackerEntriesAccessor
{
    @Accessor("itemsById")
    SynchedEntityData.DataItem<?>[] bbs$getEntries();
}
