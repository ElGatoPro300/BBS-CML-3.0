package mchorse.bbs_mod.selectors;

import mchorse.bbs_mod.platform.EntityData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

/** The data of an entity that the selectors compare. */
public final class EntitySelectorNbt
{
    private EntitySelectorNbt()
    {}

    /** @param includeType whether the entity is saved with its type, which here is never looked at */
    public static CompoundTag capture(Entity entity, boolean includeType)
    {
        return EntityData.own(entity);
    }
}
