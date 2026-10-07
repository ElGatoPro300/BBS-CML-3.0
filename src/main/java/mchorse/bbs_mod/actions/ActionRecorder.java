package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.actions.types.SoundActionClip;
import mchorse.bbs_mod.actions.types.SwipeActionClip;
import mchorse.bbs_mod.actions.types.blocks.PlaceBlockActionClip;
import mchorse.bbs_mod.actions.types.item.ItemDropActionClip;
import mchorse.bbs_mod.actions.types.item.ProjectileActionClip;
import mchorse.bbs_mod.actions.types.item.SpawnActionClip;
import mchorse.bbs_mod.actions.types.item.SpawnEntityActionClip;
import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class ActionRecorder
{
    private Film film;
    private ServerPlayerEntity entity;
    private Clips clips = new Clips("...", BBSMod.getFactoryActionClips());
    private int tick;
    private int countdown;
    private int initialTick;
    private ActionCapture capture;
    private int lastAttackTick = -1;

    public ActionRecorder(Film film, ServerPlayerEntity entity, int tick, int countdown)
    {
        this.film = film;
        this.entity = entity;
        this.tick = tick;
        this.countdown = countdown;
        this.initialTick = tick;
    }

    public Film getFilm()
    {
        return this.film;
    }

    public Clips getClips()
    {
        return this.clips;
    }

    public int getInitialTick()
    {
        return this.initialTick;
    }

    public Clips composeClips()
    {
        Clips clips = this.clips;

        clips.sortLayers();

        return clips;
    }

    public void add(ActionClip clip)
    {
        if (this.capture != null)
        {
            this.capture.outcomes.add(clip);
            this.capture.nestedAction |= clip instanceof PlaceBlockActionClip;

            if (clip instanceof ItemDropActionClip && this.capture.action instanceof UseItemActionClip use)
            {
                use.capturedDrops.set(true);
            }
            return;
        }

        this.append(clip);
    }

    private void append(ActionClip clip)
    {
        if (this.countdown > 0)
        {
            return;
        }

        clip.tick.set(this.tick);
        clip.duration.set(1);

        this.clips.addClip(clip);

        if (clip instanceof AttackActionClip attack && !attack.target.uuid.get().isEmpty())
        {
            this.lastAttackTick = this.tick;
        }
    }

    public <T> T capture(ActionClip action, Supplier<T> operation, Predicate<T> accepted)
    {
        ActionCapture previous = this.capture;
        ActionCapture current = new ActionCapture(action);
        this.capture = current;
        List<ItemStack> before = ActionInventoryCapture.snapshot(this.entity);

        try
        {
            T result = operation.get();

            for (ActionClip outcome : current.outcomes)
            {
                if (outcome instanceof PlaceBlockActionClip placement)
                {
                    placement.captureBlockEntity(this.entity.getEntityWorld());
                }
            }
            List<ItemStack> consumed = ActionInventoryCapture.consumed(before, this.entity);
            action.consumedItems.setStacks(consumed);

            ActionClip primary = current.primary();

            if (current.nestedAction && primary != null && primary.consumedItems.getStacks().isEmpty())
            {
                primary.consumedItems.setStacks(consumed);
            }

            if (current.nestedAction && primary != null)
            {
                primary.capturedSpawns.set(primary.capturedSpawns.get() || action.capturedSpawns.get());
                primary.capturedSounds.set(primary.capturedSounds.get() || action.capturedSounds.get());
            }

            if (accepted.test(result) && !current.nestedAction)
            {
                current.outcomes.addFirst(action);
            }

            if (previous == null)
            {
                current.outcomes.forEach(this::append);
            }
            else
            {
                previous.nestedAction |= accepted.test(result);
                previous.outcomes.addAll(current.outcomes);
                previous.spawns.addAll(current.spawns);
            }

            return result;
        }
        finally
        {
            this.capture = previous;
        }
    }

    public void projectile(ActionClip action)
    {
        if (this.capture == null)
        {
            this.add(action);
        }
        else
        {
            this.capture.projectile(action);
        }
    }

    public boolean isCapturing(Entity entity)
    {
        return this.capture != null && entity.getEntityWorld() == this.entity.getEntityWorld();
    }

    public boolean containsSpawn(Entity entity)
    {
        return this.capture != null && this.capture.spawns.contains(entity.getUuid());
    }

    public void spawned(Entity entity)
    {
        if (entity.hasVehicle() && this.capture != null && this.capture.spawns.contains(entity.getVehicle().getUuid()))
        {
            return;
        }

        if (this.capture == null || !this.capture.spawns.add(entity.getUuid()))
        {
            return;
        }

        SpawnActionClip clip = entity instanceof ProjectileEntity ? new ProjectileActionClip()
            : entity instanceof ItemEntity ? new ItemDropActionClip() : new SpawnEntityActionClip();
        clip.capture(entity);

        if (entity instanceof ItemEntity item)
        {
            clip.itemStack.set(item.getStack().copy());
            ((ItemDropActionClip) clip).consumeOwnership.set(false);

            if (this.capture.action instanceof UseItemActionClip use)
            {
                use.capturedDrops.set(true);
            }
        }

        this.capture.action.capturedSpawns.set(true);

        if (entity instanceof ProjectileEntity)
        {
            this.capture.projectile(clip);
        }
        else
        {
            this.capture.outcomes.add(clip);
        }
    }

    public void sound(SoundActionClip clip)
    {
        if (this.capture != null)
        {
            this.capture.action.capturedSounds.set(true);
            this.capture.outcomes.add(clip);
        }
    }

    public boolean isCapturing(ServerWorld world)
    {
        return this.capture != null && this.entity.getEntityWorld() == world;
    }

    public void tick(ServerPlayerEntity player)
    {
        if (this.countdown > 0)
        {
            this.countdown -= 1;

            return;
        }

        if (player.handSwingTicks == -1)
        {
            this.add(new SwipeActionClip());

            if (BBSSettings.recordingSwipeDamage.get() && this.lastAttackTick != this.tick)
            {
                AttackActionClip clip = new AttackActionClip();

                clip.damage.set(2F);
                this.add(clip);
            }
        }

        this.tick += 1;
    }
}
