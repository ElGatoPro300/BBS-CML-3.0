package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.data.NbtPathOverlay;
import mchorse.bbs_mod.platform.EntityData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

/**
 * Gives the entity of a mob form the keys of the form's NBT that it does not write itself, so what reads an entity's NBT
 * through {@code writeNbt} (the NBT rules of texture and model mods such as Entity Texture Features) sees them too.
 */
public final class MobExtraNbt
{
    private MobExtraNbt()
    {}

    /** Takes the extra keys off the entity, so what it writes is only its own. */
    public static void hide(Entity entity)
    {
        if (entity instanceof ExtraNbtHolder holder)
        {
            holder.bbs$setExtraNbt(null);
        }
    }

    /**
     * Works out which keys of {@code effective} the entity does not write and gives it those. Call it after the entity read
     * {@code effective}. An entity that cannot write its NBT gets nothing.
     */
    public static void expose(Entity entity, CompoundTag effective)
    {
        if (!(entity instanceof ExtraNbtHolder holder))
        {
            return;
        }

        holder.bbs$setExtraNbt(null);

        try
        {
            CompoundTag extra = NbtPathOverlay.missing(effective, EntityData.own(entity));

            /* The id is put there to read the NBT; it is not a key of the mob */
            extra.remove("id");
            holder.bbs$setExtraNbt(extra.isEmpty() ? null : extra);
        }
        catch (RuntimeException exception)
        {}
    }
}
