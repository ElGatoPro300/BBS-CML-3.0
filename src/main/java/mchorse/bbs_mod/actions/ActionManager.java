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

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class ActionManager
{
    private List<ActionPlayer> players = new ArrayList<>();
    private Map<ServerPlayer, ActionRecorder> recorders = new HashMap<>();
    private Map<ServerLevel, DamageControl> dc = new HashMap<>();
    /**
     * What the film editors keep track of while they are open, apart from the playbacks: the world they changed is brought back when the last one closes. It is a control of its own because a
     * playback, with its own, restores the world when it stops (the restart of the actions): sharing one made every stop of a playback a nested level that never restored anything until the
     * editor closed.
     */
    private final Map<ServerLevel, DamageControl> session = new HashMap<>();
    private final Deque<Execution> executions = new ArrayDeque<>();

    private record Execution(ServerLevel world, ActionClip clip, RecordedActionSession session)
    {}

    public void beginExecution(SuperFakePlayer player, ActionClip clip)
    {
        this.executions.push(new Execution(player.level(), clip, player.getRecordedSession()));
    }

    public void endExecution()
    {
        this.executions.pop();
    }

    public boolean suppressCapturedSpawn(Entity entity)
    {
        Execution current = this.executions.peek();
        if (current == null || entity.level() != current.world())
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
            || entity instanceof Projectile && current.clip() instanceof ItemActionClip item && item.capturedProjectiles.get();
    }

    public boolean suppressCapturedSound(ServerLevel world)
    {
        Execution current = this.executions.peek();
        return current != null && current.world() == world && current.clip().capturedSounds.get();
    }

    public void playedSound(ServerLevel world, double x, double y, double z, SoundEvent event, SoundSource category, float volume, float pitch, long seed)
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
                clip.sound.set(event.location().toString());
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

    public void droppedItem(ServerPlayer player, ItemEntity entity)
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
            clip.itemStack.set(entity.getItem().copy());
            recorder.add(clip);
        }
    }

    /**
     * Whether any player of the world is recording actions, so the damage and
     * conversion hooks can skip all their work on servers that are not recording.
     */
    public boolean hasActiveRecorders(ServerLevel world)
    {
        for (ServerPlayer player : this.recorders.keySet())
        {
            if (player != null && player.level() == world)
            {
                return true;
            }
        }

        return false;
    }

    /**
     * Notify recording clients so the mob capture can place combat clips on captured replays.
     */
    public void broadcastMobCombatHit(ServerLevel world, int victimEntityId, int sourceEntityId, int projectileEntityId, float amount, byte kind)
    {
        for (ServerPlayer player : this.recorders.keySet())
        {
            if (player != null && player.level() == world)
            {
                ServerNetwork.sendMobCombatAction(player, victimEntityId, sourceEntityId, projectileEntityId, amount, kind);
            }
        }
    }

    /**
     * Notify recording clients so the mob capture can follow vanilla mob conversions.
     */
    public void broadcastMobConversion(ServerLevel world, int oldEntityId, int newEntityId)
    {
        for (ServerPlayer player : this.recorders.keySet())
        {
            if (player != null && player.level() == world)
            {
                ServerNetwork.sendMobConversion(player, oldEntityId, newEntityId);
            }
        }
    }

    public boolean isTracking()
    {
        return (!this.dc.isEmpty() || !this.session.isEmpty()) && (BBSSettings.damageControl == null || BBSSettings.damageControl.get());
    }

    public boolean isTracking(ServerLevel world)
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

        for (Map.Entry<ServerPlayer, ActionRecorder> entry : this.recorders.entrySet())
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

    public ActionPlayer play(ServerPlayer serverPlayer, ServerLevel world, Film film, int tick)
    {
        return this.play(serverPlayer, world, film, tick, 0, -1, PlayerType.NORMAL);
    }

    public ActionPlayer play(ServerPlayer serverPlayer, ServerLevel world, Film film, int tick, PlayerType type)
    {
        return this.play(serverPlayer, world, film, tick, 0, -1, type);
    }

    public ActionPlayer play(ServerPlayer serverPlayer, ServerLevel world, Film film, int tick, int countdown, int exception, PlayerType type)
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

    public void startRecording(Film film, ServerPlayer entity, int tick, int countdown, int replayId)
    {
        if (!BbsOpManager.canEdit(entity, BbsOpDomain.RECORD))
        {
            return;
        }

        ActionPlayer play = this.play(entity, entity.level(), film, tick, countdown, replayId, PlayerType.RECORDING);

        play.stopDamage = false;

        this.recorders.put(entity, new ActionRecorder(film, entity, tick, countdown));
        this.changedEntity(entity);
    }

    public void addAction(ServerPlayer entity, Supplier<ActionClip> supplier)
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

    public boolean isRecording(ServerPlayer player)
    {
        return this.executions.isEmpty() && this.recorders.containsKey(player);
    }

    public <T> T capture(ServerPlayer player, ActionClip clip, Supplier<T> operation, Predicate<T> accepted)
    {
        ActionRecorder recorder = this.recorders.get(player);

        return recorder == null || !this.executions.isEmpty() ? operation.get() : recorder.capture(clip, operation, accepted);
    }

    public void launchedProjectile(Projectile entity)
    {
        if (!this.executions.isEmpty())
        {
            return;
        }

        if (entity.getOwner() instanceof ServerPlayer player)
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

    public ActionRecorder stopRecording(ServerPlayer entity)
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

    public ActionRecorder getRecorder(ServerPlayer entity)
    {
        return this.recorders.get(entity);
    }

    /* Damage control */

    public void trackDamage(ServerLevel world)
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

    public void stopDamage(ServerLevel world)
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
                damageControl.restore();
                this.dc.remove(world);
            }
        }
    }

    public void resetDamage(ServerLevel world)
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

            dc.restore();
            this.dc.remove(world);
        }
    }

    public void changedBlock(ServerLevel world, BlockPos pos, BlockState state, CompoundTag blockEntity)
    {
        this.controls(world, (control) -> control.addBlock(pos, state, blockEntity));
    }

    public void changedBlock(ServerLevel world, BlockPos pos, BlockState state, BlockEntity blockEntity)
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
    public void restoreDamage(ServerLevel world)
    {
        DamageControl playbacks = this.dc.get(world);

        if (playbacks != null)
        {
            playbacks.restore();
        }

        DamageControl editors = this.session.get(world);

        if (editors != null)
        {
            editors.restore();
        }
    }

    /** Starts following a world for the film editors that are open (see {@link #session}); it does nothing if it already does. */
    public void trackSession(ServerLevel world)
    {
        this.session.computeIfAbsent(world, DamageControl::new);
    }

    /** Brings a world back to what it was when {@link #trackSession} started following it, and stops. */
    public void resetSession(ServerLevel world)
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

            control.restore();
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
            return;
        }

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
        this.controls(item.level(), (control) -> control.pickedUpItem(item));
    }

    public void changedEntity(Entity entity)
    {
        if (entity instanceof ServerPlayer player && this.isFirstPersonReplayPlayer(player))
        {
            return;
        }

        this.controls(entity.level(), (control) -> control.changedEntity(entity));
    }

    public boolean isFirstPersonReplayPlayer(ServerPlayer entity)
    {
        return this.players.stream().anyMatch(player -> player.ownsInventory(entity));
    }
}
