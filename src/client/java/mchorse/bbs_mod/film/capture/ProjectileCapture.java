package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.mixin.client.FireworkRocketEntityAccessor;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Puts the projectiles shot during a take in the film: each one becomes a {@code summon} command
 * on the replay of whoever shot it, at the tick it appeared, and the fire it leaves where it lands
 * becomes {@code setblock} commands. The projectiles of the player who records are not taken:
 * the actions of the take already hold them. The shooter of a firework rocket is read from the
 * field the game keeps it in.
 */
public final class ProjectileCapture
{
    private static final double SCAN_RADIUS = 64D;
    private static final int MAX_AGE = 5;
    private static final int IMPACT_SCAN_TICKS = 2;
    private static final int IMPACT_RADIUS = 3;

    /** A projectile that is being followed until it lands. */
    private static final class Flight
    {
        final int entityId;
        final int ownerReplay;
        int impactTicks;
        boolean landed;
        double x;
        double y;
        double z;
        final Set<Long> placed = new HashSet<>();

        Flight(int entityId, int ownerReplay)
        {
            this.entityId = entityId;
            this.ownerReplay = ownerReplay;
        }
    }

    private final List<Flight> flights = new ArrayList<>();
    private final Set<Integer> captured = new HashSet<>();

    /** Whether the projectile is part of the film: it plays by itself and hits by itself. */
    public boolean isCaptured(int entityId)
    {
        return this.captured.contains(entityId);
    }

    public void clear()
    {
        this.flights.clear();
        this.captured.clear();
    }

    /**
     * Looks for new projectiles around the player and follows the ones in the air.
     *
     * @param mobs the mobs of the take, to find the replay of a mob that shot
     * @param actors the entity ids of the film actors by replay id, or null
     */
    public void recordTick(Film film, int tick, MobCaptureRecorder mobs, Map<String, Integer> actors)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        ClientPlayerEntity player = client.player;

        if (film == null || tick < 0 || world == null || player == null || !BBSSettings.recordingAutoCaptureProjectiles.get())
        {
            return;
        }

        boolean changed = false;

        for (Entity projectile : world.getOtherEntities(player, player.getBoundingBox().expand(SCAN_RADIUS), this::isFresh))
        {
            /* A bobber of a take with ropes is its fishing line, not a summon */
            if (projectile instanceof FishingBobberEntity && mobs != null && mobs.recordsRopes())
            {
                continue;
            }

            int owner = this.ownerReplay(film, projectile, player, mobs, actors);

            if (owner >= 0)
            {
                Replay replay = film.replays.getList().get(owner);
                Flight flight = new Flight(projectile.getId(), owner);

                WorldEffectCommands.addSummon(replay, tick, projectile);
                flight.x = projectile.getX();
                flight.y = projectile.getY();
                flight.z = projectile.getZ();
                this.flights.add(flight);
                this.captured.add(projectile.getId());

                changed = true;
            }
        }

        this.follow(film, tick, world);

        if (changed)
        {
            MobCaptureRecorder.refreshFilmUi(film);
        }
    }

    private boolean isFresh(Entity entity)
    {
        return entity != null && entity.isAlive() && entity.age <= MAX_AGE
            && !this.captured.contains(entity.getId()) && !(entity instanceof LivingEntity)
            && entity instanceof ProjectileEntity;
    }

    /** The replay of whoever shot it, or -1 when it was the player of the take or nobody known. */
    private int ownerReplay(Film film, Entity projectile, ClientPlayerEntity player, MobCaptureRecorder mobs, Map<String, Integer> actors)
    {
        Entity owner = projectile instanceof ProjectileEntity shot ? shot.getOwner() : null;

        /* A firework keeps who shot it in a field of its own */
        if (owner == null && projectile instanceof FireworkRocketEntity firework)
        {
            owner = ((FireworkRocketEntityAccessor) firework).bbs$getShooter();
        }

        if (owner == null || owner == player)
        {
            return -1;
        }

        int mob = mobs == null ? -1 : mobs.replayIndexFor(owner.getId());

        if (mob >= 0)
        {
            return mob;
        }

        List<Replay> replays = film.replays.getList();

        if (actors != null)
        {
            for (int i = 0; i < replays.size(); i++)
            {
                Integer id = actors.get(replays.get(i).getId());

                if (id != null && id == owner.getId())
                {
                    return i;
                }
            }
        }

        return -1;
    }

    private void follow(Film film, int tick, ClientWorld world)
    {
        Iterator<Flight> iterator = this.flights.iterator();

        while (iterator.hasNext())
        {
            Flight flight = iterator.next();

            if (flight.ownerReplay >= film.replays.getList().size())
            {
                iterator.remove();

                continue;
            }

            Entity entity = world.getEntityById(flight.entityId);

            if (entity != null && entity.isAlive())
            {
                flight.x = entity.getX();
                flight.y = entity.getY();
                flight.z = entity.getZ();

                continue;
            }

            /* It landed: the fire it left shows up in the next ticks */
            flight.landed = true;
            this.leaveFire(film.replays.getList().get(flight.ownerReplay), flight, tick, world);

            if (flight.impactTicks++ >= IMPACT_SCAN_TICKS)
            {
                iterator.remove();
            }
        }
    }

    private void leaveFire(Replay replay, Flight flight, int tick, ClientWorld world)
    {
        BlockPos center = BlockPos.ofFloored(flight.x, flight.y, flight.z);

        for (int dx = -IMPACT_RADIUS; dx <= IMPACT_RADIUS; dx++)
        {
            for (int dy = -IMPACT_RADIUS; dy <= IMPACT_RADIUS; dy++)
            {
                for (int dz = -IMPACT_RADIUS; dz <= IMPACT_RADIUS; dz++)
                {
                    BlockPos pos = center.add(dx, dy, dz);
                    BlockState state = world.getBlockState(pos);

                    if (isFire(state) && flight.placed.add(pos.asLong()))
                    {
                        WorldEffectCommands.addSetblock(replay, tick, pos, state);
                    }
                }
            }
        }
    }

    private static boolean isFire(BlockState state)
    {
        Block block = state.getBlock();

        return block == Blocks.FIRE || block == Blocks.SOUL_FIRE || block == Blocks.CAMPFIRE || block == Blocks.SOUL_CAMPFIRE;
    }
}
