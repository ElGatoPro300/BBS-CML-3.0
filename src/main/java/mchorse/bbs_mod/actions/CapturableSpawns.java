package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.entity.ActorEntity;

import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.OminousItemSpawner;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;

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
    public static boolean accepts(EntityType<?> type, Level world)
    {
        try
        {
            Entity entity = type.create(world, EntitySpawnReason.COMMAND);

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
        return entity instanceof Player || entity instanceof ActorEntity || entity instanceof ItemEntity
            || entity instanceof Projectile || entity instanceof ExperienceOrb || entity instanceof LeashFenceKnotEntity;
    }

    /** What the clips and blocks of the film play for real: as a replay it would be seen, but it would explode, land or burn nothing. */
    private static boolean changesWorld(Entity entity)
    {
        return entity instanceof PrimedTnt || entity instanceof FallingBlockEntity || entity instanceof LightningBolt;
    }

    private static boolean hasNoLook(Entity entity)
    {
        return entity instanceof AreaEffectCloud || entity instanceof Marker || entity instanceof Interaction
            || entity instanceof OminousItemSpawner;
    }
}
