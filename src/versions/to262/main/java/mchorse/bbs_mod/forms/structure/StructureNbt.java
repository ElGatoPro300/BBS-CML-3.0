package mchorse.bbs_mod.forms.structure;

import net.minecraft.nbt.CompoundTag;

/** Brings the structures that older versions saved to the format of this one. Before 26.3 they are all read as they are. */
public final class StructureNbt
{
    private StructureNbt()
    {}

    public static CompoundTag upgrade(CompoundTag root)
    {
        return root;
    }
}
