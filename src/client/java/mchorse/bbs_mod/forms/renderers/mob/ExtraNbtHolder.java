package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.nbt.NbtCompound;

/**
 * An entity that writes, in its NBT, keys that are not its own: the ones of a mob form that the entity of the form does not
 * keep (custom keys of a texture pack). Every entity is one through a mixin; only the entity of a mob form is given any.
 */
public interface ExtraNbtHolder
{
    void bbs$setExtraNbt(NbtCompound extra);

    NbtCompound bbs$getExtraNbt();
}
