package mchorse.bbs_mod.actions.values;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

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

    public EntityActionTarget(String id)
    {
        super(id);
        this.add(this.uuid);
        this.add(this.type);
        this.add(this.x);
        this.add(this.y);
        this.add(this.z);
        this.add(this.radius);
    }

    public void capture(Entity entity)
    {
        this.uuid.set(entity.getUuidAsString());
        this.type.set(EntityType.getId(entity.getType()).toString());
        this.x.set(entity.getX());
        this.y.set(entity.getY());
        this.z.set(entity.getZ());
    }

    public boolean matches(Entity entity)
    {
        return !entity.isRemoved() && EntityType.getId(entity.getType()).toString().equals(this.type.get());
    }

    public Entity find(SuperFakePlayer player, Predicate<Entity> filter)
    {
        Entity mapped = player.getRecordedSession().find(this.uuid.get());
        if (mapped != null)
        {
            return this.matches(mapped) && filter.test(mapped) ? mapped : null;
        }
        return this.find(player.getServerWorld(), filter);
    }

    public Entity find(ServerWorld world)
    {
        return this.find(world, entity -> true);
    }

    public Entity find(ServerWorld world, Predicate<Entity> filter)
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

        Vec3d position = new Vec3d(this.x.get(), this.y.get(), this.z.get());
        double radius = this.radius.get();
        return world.getOtherEntities(null, new Box(position, position).expand(radius), entity -> this.matches(entity) && filter.test(entity)
            && entity.squaredDistanceTo(position) <= radius * radius).stream()
            .min(Comparator.comparingDouble(entity -> entity.squaredDistanceTo(position))).orElse(null);
    }

    public void shift(double dx, double dy, double dz)
    {
        this.x.set(this.x.get() + dx);
        this.y.set(this.y.get() + dy);
        this.z.set(this.z.get() + dz);
    }
}
