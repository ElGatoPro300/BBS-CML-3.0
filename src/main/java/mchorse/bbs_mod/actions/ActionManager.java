package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.types.SoundActionClip;
import mchorse.bbs_mod.actions.types.item.ItemActionClip;
import mchorse.bbs_mod.actions.types.item.ItemDropActionClip;
import mchorse.bbs_mod.actions.types.item.ProjectileActionClip;
import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.utils.DataPath;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class ActionManager
{
    private List<ActionPlayer> players = new ArrayList<>();
    private Map<ServerPlayerEntity, ActionRecorder> recorders = new HashMap<>();
    private Map<ServerWorld, DamageControl> dc = new HashMap<>();
    /**
     * What the film editors keep track of while they are open, apart from the playbacks: the world they changed is brought back when the last one closes. It is a control of its own because a
     * playback, with its own, restores the world when it stops (the restart of the actions): sharing one made every stop of a playback a nested level that never restored anything until the
     * editor closed.
     */
    private final Map<ServerWorld, DamageControl> session = new HashMap<>();
    private final Deque<Execution> executions = new ArrayDeque<>();
    private final CaptureListeners captures = new CaptureListeners();

    private record Execution(ServerWorld world, ActionClip clip, RecordedActionSession session)
    {}

    public void beginExecution(SuperFakePlayer player, ActionClip clip)
    {
        this.executions.push(new Execution(player.getEntityWorld(), clip, player.getRecordedSession()));
    }

    public void endExecution()
    {
        this.executions.pop();
    }

    public boolean suppressCapturedSpawn(Entity entity)
    {
        Execution current = this.executions.peek();
        if (current == null || entity.getEntityWorld() != current.world())
        {
            return false;
        }

        if (entity instanceof ItemEntity && current.session().isFaithfulItems())
        {
            return true;
        }
        if (current.clip().capturedSpawns.get())
        {
            return true;
        }

        return entity instanceof ItemEntity && current.clip() instanceof UseItemActionClip use && use.capturedDrops.get()
            || entity instanceof ProjectileEntity && current.clip() instanceof ItemActionClip item && item.capturedProjectiles.get();
    }

    public boolean suppressCapturedSound(ServerWorld world)
    {
        Execution current = this.executions.peek();
        return current != null && current.world() == world && current.clip().capturedSounds.get();
    }

    public void playedSound(ServerWorld world, double x, double y, double z, SoundEvent event, SoundCategory category, float volume, float pitch, long seed)
    {
        if (!this.executions.isEmpty())
        {
            return;
        }

        for (ActionRecorder recorder : this.recorders.values())
        {
            if (recorder.isCapturing(world))
            {
                SoundActionClip clip = new SoundActionClip();
                clip.sound.set(event.id().toString());
                clip.category.set(category.name());
                clip.position.set(new Point(x, y, z));
                clip.volume.set(volume);
                clip.pitch.set(pitch);
                clip.seed.set(seed);
                recorder.sound(clip);
                return;
            }
        }
    }

    public void droppedItem(ServerPlayerEntity player, ItemEntity entity)
    {
        if (!this.executions.isEmpty())
        {
            return;
        }

        ActionRecorder recorder = this.recorders.get(player);

        if (recorder != null && !recorder.containsSpawn(entity))
        {
            ItemDropActionClip clip = new ItemDropActionClip();
            clip.capture(entity);
            clip.itemStack.set(entity.getStack().copy());
            recorder.add(clip);
        }
    }

    /** The client of the player started a capture, in the world or from the film editor. */
    public void startCapture(ServerPlayerEntity player, boolean births)
    {
        /* The take of another player is running: its start is the one that counts */
        if (this.captures.isEmpty())
        {
            this.controls(player.getEntityWorld(), DamageControl::rememberPlaces);
        }

        this.captures.start(player, births);
    }

    public void stopCapture(UUID player)
    {
        this.captures.stop(player);
    }

    /**
     * Whether any player of the world is recording or capturing, so the damage hook can skip
     * all its work on servers where nobody is.
     */
    public boolean isCapturing(ServerWorld world)
    {
        return (!this.recorders.isEmpty() || !this.captures.isEmpty()) && world.getPlayers().stream().anyMatch(this::isCapturing);
    }

    private boolean isCapturing(ServerPlayerEntity player)
    {
        return this.recorders.containsKey(player) || this.captures.contains(player);
    }

    /**
     * Notify recording clients so the mob capture can place combat clips on captured replays.
     */
    public void broadcastMobCombatHit(ServerWorld world, int victimEntityId, int sourceEntityId, int projectileEntityId, float amount, byte kind)
    {
        for (ServerPlayerEntity player : world.getPlayers())
        {
            if (this.isCapturing(player))
            {
                ServerNetwork.sendMobCombatAction(player, victimEntityId, sourceEntityId, projectileEntityId, amount, kind);
            }
        }
    }

    /**
     * Converts a mob and notifies the clients that capture, so the mob capture can follow it. The mob it
     * turns into is not a birth.
     */
    public <T extends Entity> T convertMob(ServerWorld world, Entity mob, Supplier<T> operation)
    {
        /* It is gone without being damaged, so it is saved here to come back with the world */
        this.changedEntity(mob);

        T converted = this.captures.withoutBirths(operation);

        if (converted != null && this.isCapturing(world))
        {
            for (ServerPlayerEntity player : world.getPlayers())
            {
                if (this.isCapturing(player))
                {
                    ServerNetwork.sendMobConversion(player, mob.getId(), converted.getId());
                }
            }
        }

        return converted;
    }

    public boolean isTracking()
    {
        return (!this.dc.isEmpty() || !this.session.isEmpty()) && (BBSSettings.damageControl == null || BBSSettings.damageControl.get());
    }

    public boolean isTracking(ServerWorld world)
    {
        return (this.dc.containsKey(world) || this.session.containsKey(world)) && (BBSSettings.damageControl == null || BBSSettings.damageControl.get());
    }

    public void reset()
    {
        this.players.clear();
        this.recorders.clear();
        this.dc.clear();
        this.session.clear();
        this.executions.clear();
        this.captures.clear();
    }

    public void tick()
    {
        this.players.removeIf((player) ->
        {
            boolean tick = player.tick();

            if (tick)
            {
                player.stop();

                if (player.stopDamage)
                {
                    this.stopDamage(player.getWorld());
                }
            }

            return tick;
        });

        for (Map.Entry<ServerPlayerEntity, ActionRecorder> entry : this.recorders.entrySet())
        {
            entry.getValue().tick(entry.getKey());
        }
    }

    /* Actions playback */

    public void syncData(String filmId, DataPath key, BaseType data)
    {
        for (ActionPlayer player : this.players)
        {
            if (player.film.getId().equals(filmId))
            {
                player.syncData(key, data);
            }
        }
    }

    public ActionPlayer getPlayer(String filmId)
    {
        for (ActionPlayer player : this.players)
        {
            if (player.film.getId().equals(filmId))
            {
                return player;
            }
        }

        return null;
    }

    public ActionPlayer play(ServerPlayerEntity serverPlayer, ServerWorld world, Film film, int tick)
    {
        return this.play(serverPlayer, world, film, tick, 0, -1, PlayerType.NORMAL);
    }

    public ActionPlayer play(ServerPlayerEntity serverPlayer, ServerWorld world, Film film, int tick, PlayerType type)
    {
        return this.play(serverPlayer, world, film, tick, 0, -1, type);
    }

    public ActionPlayer play(ServerPlayerEntity serverPlayer, ServerWorld world, Film film, int tick, int countdown, int exception, PlayerType type)
    {
        if (film != null)
        {
            ActionPlayer player = new ActionPlayer(serverPlayer, world, film, tick, countdown, exception, type);

            this.players.add(player);
            this.trackDamage(world);

            return player;
        }

        return null;
    }

    public void stop(String filmId)
    {
        Iterator<ActionPlayer> it = this.players.iterator();

        while (it.hasNext())
        {
            ActionPlayer next = it.next();

            if (next.film.getId().equals(filmId))
            {
                next.stop();
                if (next.stopDamage)
                {
                    this.stopDamage(next.getWorld());
                }
                it.remove();
            }
        }
    }

    /* Actions recording */

    public void startRecording(Film film, ServerPlayerEntity entity, int tick, int countdown, int replayId)
    {
        if (!BbsOpManager.canEdit(entity, BbsOpDomain.RECORD))
        {
            return;
        }

        ActionPlayer play = this.play(entity, entity.getEntityWorld(), film, tick, countdown, replayId, PlayerType.RECORDING);

        play.stopDamage = false;

        this.recorders.put(entity, new ActionRecorder(film, entity, tick, countdown));
        this.changedEntity(entity);
    }

    public void addAction(ServerPlayerEntity entity, Supplier<ActionClip> supplier)
    {
        ActionRecorder recorder = this.recorders.get(entity);

        if (this.executions.isEmpty() && recorder != null && supplier != null)
        {
            ActionClip actionClip = supplier.get();

            if (actionClip != null)
            {
                recorder.add(actionClip);
            }
        }
    }

    public boolean isRecording(ServerPlayerEntity player)
    {
        return this.executions.isEmpty() && this.recorders.containsKey(player);
    }

    public <T> T capture(ServerPlayerEntity player, ActionClip clip, Supplier<T> operation, Predicate<T> accepted)
    {
        ActionRecorder recorder = this.recorders.get(player);

        return recorder == null || !this.executions.isEmpty() ? operation.get() : recorder.capture(clip, operation, accepted);
    }

    public void launchedProjectile(ProjectileEntity entity)
    {
        if (!this.executions.isEmpty())
        {
            return;
        }

        if (entity.getOwner() instanceof ServerPlayerEntity player)
        {
            ActionRecorder recorder = this.recorders.get(player);

            if (recorder != null && !recorder.containsSpawn(entity))
            {
                ProjectileActionClip clip = new ProjectileActionClip();
                clip.captureRelative(entity, player);
                recorder.projectile(clip);
            }
        }
    }

    public ActionRecorder stopRecording(ServerPlayerEntity entity)
    {
        ActionRecorder remove = this.recorders.remove(entity);

        if (remove != null)
        {
            this.stop(remove.getFilm().getId());
            /* The recording owns this capture even after its playback reaches the film end. */
            this.stopDamage(remove.getWorld());
        }

        return remove;
    }

    public ActionRecorder getRecorder(ServerPlayerEntity entity)
    {
        return this.recorders.get(entity);
    }

    /* Damage control */

    public void trackDamage(ServerWorld world)
    {
        DamageControl damageControl = this.dc.get(world);

        if (damageControl == null)
        {
            this.dc.put(world, new DamageControl(world));
        }
        else
        {
            damageControl.nested += 1;
        }
    }

    public void stopDamage(ServerWorld world)
    {
        DamageControl damageControl = this.dc.get(world);

        if (damageControl != null)
        {
            if (damageControl.nested > 0)
            {
                damageControl.nested -= 1;
            }
            else
            {
                this.restore(damageControl);
                this.dc.remove(world);
            }
        }
    }

    /** The entities that come back with the world are not births. */
    private void restore(DamageControl control)
    {
        this.withoutBirths(control::restore);
    }

    /** Turns a mob into another one, for the ones that vanilla does not convert: the new one is not a birth, and the old one is saved to come back with the world. */
    public void transformMob(Entity mob, Runnable operation)
    {
        this.changedEntity(mob);
        this.withoutBirths(operation);
    }

    private void withoutBirths(Runnable operation)
    {
        this.captures.withoutBirths(() ->
        {
            operation.run();

            return null;
        });
    }

    public void resetDamage(ServerWorld world)
    {
        DamageControl dc = this.dc.get(world);

        if (dc != null)
        {
            for (ActionPlayer player : this.players)
            {
                if (player.getWorld() == world)
                {
                    player.returnCollectedItems();
                }
            }

            this.restore(dc);
            this.dc.remove(world);
        }
    }

    public void changedBlock(ServerWorld world, BlockPos pos, BlockState state, NbtCompound blockEntity)
    {
        this.controls(world, (control) -> control.addBlock(pos, state, blockEntity));
    }

    public void changedBlock(ServerWorld world, BlockPos pos, BlockState state, BlockEntity blockEntity)
    {
        this.controls(world, (control) -> control.addBlock(pos, state, blockEntity));
    }

    /** Runs something on the damage controls that follow a world: the one of the playbacks and the one of the editors. */
    private void controls(Object world, Consumer<DamageControl> action)
    {
        DamageControl playbacks = this.dc.get(world);
        DamageControl editors = this.session.get(world);

        if (playbacks != null)
        {
            action.accept(playbacks);
        }

        if (editors != null)
        {
            action.accept(editors);
        }
    }

    /**
     * Puts back what was changed in a world, by the playbacks and while no film was playing, without ending what follows
     * it: later changes are still undone when it ends.
     */
    public void restoreDamage(ServerWorld world)
    {
        DamageControl playbacks = this.dc.get(world);

        if (playbacks != null)
        {
            this.restore(playbacks);
        }

        DamageControl editors = this.session.get(world);

        if (editors != null)
        {
            this.restore(editors);
        }
    }

    /** Starts following a world for the film editors that are open (see {@link #session}); it does nothing if it already does. */
    public void trackSession(ServerWorld world)
    {
        this.session.computeIfAbsent(world, DamageControl::new);
    }

    /** Brings a world back to what it was when {@link #trackSession} started following it, and stops. */
    public void resetSession(ServerWorld world)
    {
        DamageControl control = this.session.remove(world);

        if (control != null)
        {
            for (ActionPlayer player : this.players)
            {
                if (player.getWorld() == world)
                {
                    player.returnCollectedItems();
                }
            }

            this.restore(control);
        }
    }

    public void spawnedEntity(Entity entity)
    {
        for (DamageControl control : this.dc.values())
        {
            control.addEntity(entity);
        }

        for (DamageControl control : this.session.values())
        {
            control.addEntity(entity);
        }

        if (!this.executions.isEmpty())
        {
            ServerNetwork.sendFilmEntity(this.executions.peek().world(), entity.getId());

            return;
        }

        this.captures.born(entity, (player) -> ServerNetwork.sendEntitySpawned(player, entity.getId()));

        for (ActionRecorder recorder : this.recorders.values())
        {
            if (recorder.isCapturing(entity))
            {
                recorder.spawned(entity);
                return;
            }
        }
    }

    public void pickedUpItem(ItemEntity item)
    {
        this.controls(item.getEntityWorld(), (control) -> control.pickedUpItem(item));
    }

    public void changedEntity(Entity entity)
    {
        if (entity instanceof ServerPlayerEntity player && this.isFirstPersonReplayPlayer(player))
        {
            return;
        }

        if (entity instanceof PlayerEntity)
        {
            this.controls(entity.getEntityWorld(), (control) -> control.changedEntity(entity));

            return;
        }

        /* The ones that ride together go back together; a player that is with them stays where it is */
        entity.getRootVehicle().streamSelfAndPassengers().filter((part) -> !(part instanceof PlayerEntity)).forEach((part) ->
            this.controls(part.getEntityWorld(), (control) -> control.changedEntity(part)));
    }

    /** An entity hurt another one: it is saved as well, or it would stay next to its victim when the world comes back. A player stays where it is. */
    public void attackedWith(Entity attacker)
    {
        if (attacker != null && !(attacker instanceof PlayerEntity))
        {
            this.changedEntity(attacker);
        }
    }

    public boolean isFirstPersonReplayPlayer(ServerPlayerEntity entity)
    {
        return this.players.stream().anyMatch(player -> player.ownsInventory(entity));
    }
}
