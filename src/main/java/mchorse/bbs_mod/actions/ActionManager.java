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
import mchorse.bbs_mod.utils.DataPath;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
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
import java.util.function.Predicate;
import java.util.function.Supplier;

public class ActionManager
{
    private List<ActionPlayer> players = new ArrayList<>();
    private Map<ServerPlayerEntity, ActionRecorder> recorders = new HashMap<>();
    private Map<ServerWorld, DamageControl> dc = new HashMap<>();
    private final Deque<Execution> executions = new ArrayDeque<>();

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

    public boolean isTracking()
    {
        return !this.dc.isEmpty() && (BBSSettings.damageControl == null || BBSSettings.damageControl.get());
    }

    public boolean isTracking(ServerWorld world)
    {
        return this.dc.containsKey(world) && (BBSSettings.damageControl == null || BBSSettings.damageControl.get());
    }

    public void reset()
    {
        this.players.clear();
        this.recorders.clear();
        this.dc.clear();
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
                damageControl.restore();
                this.dc.remove(world);
            }
        }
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

            dc.restore();
            this.dc.remove(world);
        }
    }

    public void changedBlock(ServerWorld world, BlockPos pos, BlockState state, NbtCompound blockEntity)
    {
        DamageControl control = this.dc.get(world);

        if (control != null)
        {
            control.addBlock(pos, state, blockEntity);
        }
    }

    public void changedBlock(ServerWorld world, BlockPos pos, BlockState state, BlockEntity blockEntity)
    {
        DamageControl control = this.dc.get(world);

        if (control != null)
        {
            control.addBlock(pos, state, blockEntity);
        }
    }

    public void spawnedEntity(Entity entity)
    {
        for (DamageControl control : this.dc.values())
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
        DamageControl control = this.dc.get(item.getEntityWorld());

        if (control != null)
        {
            control.pickedUpItem(item);
        }
    }

    public void changedEntity(Entity entity)
    {
        if (entity instanceof ServerPlayerEntity player && this.isFirstPersonReplayPlayer(player))
        {
            return;
        }

        DamageControl control = this.dc.get(entity.getEntityWorld());

        if (control != null)
        {
            control.changedEntity(entity);
        }
    }

    public boolean isFirstPersonReplayPlayer(ServerPlayerEntity entity)
    {
        return this.players.stream().anyMatch(player -> player.ownsInventory(entity));
    }
}
