package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.entity.EntitySpawnRequests;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;

import java.util.Optional;

/** Entities made from their type or from their data. */
public final class Spawning
{
    private Spawning()
    {}

    /** @return {@code null} when the type cannot be made */
    public static <T extends Entity> T create(EntityType<T> type, Level world)
    {
        return type.create(world, EntitySpawnRequests.LOAD);
    }

    /** One that stands for something, as if it was asked for with a command. */
    public static <T extends Entity> T summon(EntityType<T> type, Level world)
    {
        return type.create(world, new EntitySpawnRequest(EntitySpawnReason.COMMAND, true));
    }

    /** @return the entity of the data, without the ones that ride it */
    public static Optional<Entity> create(CompoundTag data, Level world)
    {
        return EntityType.create(TagValueInput.create(ProblemReporter.DISCARDING, world.registryAccess(), data), world, EntitySpawnRequests.LOAD);
    }

    /** @return the entity of the data and the ones that ride it, or {@code null} */
    public static Entity load(CompoundTag data, Level world)
    {
        return EntityType.loadEntityRecursive(data, world, EntitySpawnRequests.LOAD, (entity) -> entity);
    }
}
