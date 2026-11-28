package mchorse.bbs_mod.actions;

import net.minecraft.nbt.CompoundTag;

/** ItemEntity adapter contract for frozen recorded presentation. */
public interface RecordedWorldItem
{
    boolean bbs$isRecorded();
    void bbs$setRecorded(boolean value);
    void bbs$setRestoreData(CompoundTag data);
    void bbs$setRecordedAge(int age);

    /** Between two recorded clips the item may move by the physics of the game; on the tick of a clip it stays where the clip put it. */
    void bbs$setSimulating(boolean value);
}
