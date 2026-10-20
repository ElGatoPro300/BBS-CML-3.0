package mchorse.bbs_mod.forms.structure;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;

/**
 * StructureNbt
 *
 * Upgrades structure template NBT saved by older versions to the current format, the way
 * vanilla's template manager does; 26.3 renamed the block state keys (Name to id), so
 * reading an older palette directly turns every block into air.
 */
public final class StructureNbt
{
    /* Data version vanilla assumes for templates saved before versions were stored */
    private static final int LEGACY_DATA_VERSION = 500;

    private StructureNbt()
    {}

    public static CompoundTag upgrade(CompoundTag root)
    {
        int version = NbtUtils.getDataVersion(root, LEGACY_DATA_VERSION);

        return DataFixTypes.STRUCTURE.updateToCurrentVersion(DataFixers.getDataFixer(), root, version);
    }
}
