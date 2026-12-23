package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.entity.ActorEntity;

import net.minecraft.entity.AreaEffectCloudEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.MarkerEntity;
import net.minecraft.entity.OminousItemSpawnerEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.decoration.InteractionEntity;
import net.minecraft.entity.decoration.LeashKnotEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.world.World;

/** Which entities that appear during a take can become replays: the server announces only those, and the author picks among their types. */
public final class CapturableSpawns
{
    private CapturableSpawns()
    {}

    static boolean accepts(Entity entity)
    {
        return !hasOwnCapture(entity) && !changesWorld(entity) && !hasNoLook(entity);
    }

    /** Whether the entities of a type can: it goes by one made for it, which is never in the world. A type that cannot be made cannot be told, so it can. */
    public static boolean accepts(EntityType<?> type, World world)
    {
        try
        {
            Entity entity = type.create(world, SpawnReason.COMMAND);

            return entity != null && accepts(entity);
        }
        catch (RuntimeException exception)
        {
            return true;
        }
    }

    /** What the film gets in another way: as items, projectiles, orbs, ropes, players or actors. */
    private static boolean hasOwnCapture(Entity entity)
    {
        return entity instanceof PlayerEntity || entity instanceof ActorEntity || entity instanceof ItemEntity
            || entity instanceof ProjectileEntity || entity instanceof ExperienceOrbEntity || entity instanceof LeashKnotEntity;
    }

    /** What the clips and blocks of the film play for real: as a replay it would be seen, but it would explode, land or burn nothing. */
    private static boolean changesWorld(Entity entity)
    {
        return entity instanceof TntEntity || entity instanceof FallingBlockEntity || entity instanceof LightningEntity;
    }

    private static boolean hasNoLook(Entity entity)
    {
        return entity instanceof AreaEffectCloudEntity || entity instanceof MarkerEntity || entity instanceof InteractionEntity
            || entity instanceof OminousItemSpawnerEntity;
    }
}
