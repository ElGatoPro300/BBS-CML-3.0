package mchorse.bbs_mod.actions.values;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.Comparator;
import java.util.UUID;
import java.util.function.Predicate;

/** Recorded identity with a bounded position/type fallback for copied scenes. */
public final class EntityActionTarget extends ValueGroup
{
    public final ValueString uuid = new ValueString("uuid", "");
    public final ValueString type = new ValueString("type", "");
    public final ValueDouble x = new ValueDouble("x", 0D);
    public final ValueDouble y = new ValueDouble("y", 0D);
    public final ValueDouble z = new ValueDouble("z", 0D);
    public final ValueDouble radius = new ValueDouble("radius", 2D, 0D, 64D);
    /** The id of a replay of the film: the target is the entity that plays that replay, never an entity of the world. */
    public final ValueString replay = new ValueString("replay", "");

    public EntityActionTarget(String id)
    {
        super(id);
        this.add(this.uuid);
        this.add(this.type);
        this.add(this.x);
        this.add(this.y);
        this.add(this.z);
        this.add(this.radius);
        this.add(this.replay);
    }

    public void capture(Entity entity)
    {
        this.uuid.set(entity.getStringUUID());
        this.type.set(EntityType.getKey(entity.getType()).toString());
        this.x.set(entity.getX());
        this.y.set(entity.getY());
        this.z.set(entity.getZ());
    }

    public boolean matches(Entity entity)
    {
        return !entity.isRemoved() && EntityType.getKey(entity.getType()).toString().equals(this.type.get());
    }

    /** Whether the target says anything: an entity of the world by what it was, or a replay of the film. */
    public boolean isSet()
    {
        return !this.type.get().isEmpty() || !this.replay.get().isEmpty();
    }

    public Entity find(SuperFakePlayer player, Film film, Predicate<Entity> filter)
    {
        /* A replay is found among the entities that the film plays and nowhere else: what a mob did to another mob of the film cannot reach the real ones */
        if (!this.replay.get().isEmpty())
        {
            Entity actor = player.getFilmActors().get(this.replay.get());

            return actor != null && !actor.isRemoved() && filter.test(actor) ? actor : null;
        }

        Entity mapped = player.getRecordedSession().find(this.uuid.get());
        if (mapped != null)
        {
            return this.matches(mapped) && filter.test(mapped) ? mapped : null;
        }
        /* A mob that a replay of the film was captured from is played by the film: what was done to it cannot reach the real one */
        if (this.isCaptured(film))
        {
            return null;
        }
        return this.find(player.level(), filter);
    }

    private boolean isCaptured(Film film)
    {
        UUID id;

        try
        {
            id = UUID.fromString(this.uuid.get());
        }
        catch (IllegalArgumentException exception)
        {
            return false;
        }

        for (Replay replay : film.replays.getList())
        {
            if (replay.form.get() instanceof MobForm mob && id.equals(uuidOf(mob.mobNBT.get())))
            {
                return true;
            }
        }

        return false;
    }

    /** The UUID that the NBT of a mob form keeps from the mob it was captured from, or {@code null}. */
    private static UUID uuidOf(String nbt)
    {
        if (!nbt.contains("UUID"))
        {
            return null;
        }

        try
        {
            CompoundTag compound = TagParser.parseCompoundFully(nbt);

            return compound.get("UUID") instanceof IntArrayTag array && array.getAsIntArray().length == 4
                ? UUIDUtil.uuidFromIntArray(array.getAsIntArray())
                : null;
        }
        catch (CommandSyntaxException exception)
        {
            return null;
        }
    }

    public Entity find(ServerLevel world)
    {
        return this.find(world, entity -> true);
    }

    public Entity find(ServerLevel world, Predicate<Entity> filter)
    {
        try
        {
            Entity entity = world.getEntity(UUID.fromString(this.uuid.get()));

            if (entity != null && this.matches(entity) && filter.test(entity))
            {
                return entity;
            }
        }
        catch (IllegalArgumentException exception)
        {}

        if (this.type.get().isEmpty())
        {
            return null;
        }

        Vec3 position = new Vec3(this.x.get(), this.y.get(), this.z.get());
        double radius = this.radius.get();
        return world.getEntities((Entity) null, new AABB(position, position).inflate(radius), entity -> this.matches(entity) && filter.test(entity)
            && entity.distanceToSqr(position) <= radius * radius).stream()
            .min(Comparator.comparingDouble(entity -> entity.distanceToSqr(position))).orElse(null);
    }

    public void shift(double dx, double dy, double dz)
    {
        this.x.set(this.x.get() + dx);
        this.y.set(this.y.get() + dy);
        this.z.set(this.z.get() + dz);
    }
}
