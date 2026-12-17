package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.data.NbtPathOverlay;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.util.ErrorReporter;

/**
 * Gives the entity of a mob form the keys of the form's NBT that it does not write itself, so what reads an entity's NBT
 * through {@code writeData} (the NBT rules of texture and model mods such as Entity Texture Features) sees them too.
 */
public final class MobExtraNbt
{
    private MobExtraNbt()
    {}

    /** Writes the entity's current data into a fresh {@link NbtCompound}. */
    public static NbtCompound writeNbt(Entity entity)
    {
        NbtWriteView view = NbtWriteView.create(ErrorReporter.EMPTY, entity.getRegistryManager());

        entity.writeData(view);

        return view.getNbt();
    }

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
    public static void expose(Entity entity, NbtCompound effective)
    {
        if (!(entity instanceof ExtraNbtHolder holder))
        {
            return;
        }

        holder.bbs$setExtraNbt(null);

        try
        {
            NbtCompound extra = NbtPathOverlay.missing(effective, writeNbt(entity));

            /* The id is put there to read the NBT; it is not a key of the mob */
            extra.remove("id");
            holder.bbs$setExtraNbt(extra.isEmpty() ? null : extra);
        }
        catch (RuntimeException exception)
        {}
    }
}
