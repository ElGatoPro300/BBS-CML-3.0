package mchorse.bbs_mod.actions;

import net.minecraft.nbt.CompoundTag;

/** ItemEntity adapter contract for frozen recorded presentation. */
public interface RecordedWorldItem
{
    boolean bbs$isRecorded();
    void bbs$setRecorded(boolean value);
    void bbs$setRestoreData(CompoundTag data);
    void bbs$setRecordedAge(int age);
}
