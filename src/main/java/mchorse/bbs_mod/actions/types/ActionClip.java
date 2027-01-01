package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.actions.ActionExecution;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Inventory;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public abstract class ActionClip extends Clip
{
    public final ValueInt frequency = new ValueInt("frequency", 0, 0, 1000);
    public final Inventory consumedItems = new Inventory("consumed_items");
    public final ValueBoolean capturedSpawns = new ValueBoolean("captured_spawns", false);
    public final ValueBoolean capturedSounds = new ValueBoolean("captured_sounds", false);

    public ActionClip()
    {
        this.add(this.frequency);
        this.add(this.consumedItems);
        this.add(this.capturedSpawns);
        this.add(this.capturedSounds);
    }

    public boolean isClient()
    {
        return false;
    }

    public boolean canApplyOnSeek()
    {
        return true;
    }

    /** Whether the client action goes on for all the ticks of the clip ({@link #applyClientSpan}), and not only at its start. */
    public boolean spansClip()
    {
        return false;
    }

    public final void applyClient(IEntity entity, Film film, Replay replay, int tick, boolean playing)
    {
        if (!this.enabled.get())
        {
            return;
        }

        int relaive = tick - this.tick.get();
        int frequency = this.frequency.get();

        if (this.spansClip() && relaive >= 0 && relaive < this.duration.get())
        {
            this.applyClientSpan(entity, film, replay, tick, playing);
        }

        if (frequency == 0)
        {
            if (relaive == 0)
            {
                this.applyClientAction(entity, film, replay, tick);
            }
        }
        else if (relaive % frequency == 0)
        {
            this.applyClientAction(entity, film, replay, tick);
        }
    }

    protected void applyClientAction(IEntity entity, Film film, Replay replay, int tick)
    {}

    /** Called on every tick of the clip when {@link #spansClip()}, with whether the film is playing (and not parked, paused or dragged). */
    protected void applyClientSpan(IEntity entity, Film film, Replay replay, int tick, boolean playing)
    {}

    public final void apply(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        if (!this.enabled.get())
        {
            return;
        }

        int relaive = tick - this.tick.get();
        int frequency = this.frequency.get();

        if (frequency == 0)
        {
            if (relaive == 0)
            {
                ActionExecution.run(player, actor, this, () -> this.applyAction(actor, player, film, replay, tick));
            }
        }
        else if (relaive % frequency == 0)
        {
            ActionExecution.run(player, actor, this, () -> this.applyAction(actor, player, film, replay, tick));
        }
    }

    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {}

    protected void applyPositionRotation(SuperFakePlayer player, Replay replay, int tick)
    {
        ReplayKeyframes keyframes = replay.keyframes;

        player.setPos(keyframes.x.interpolate(tick), keyframes.y.interpolate(tick), keyframes.z.interpolate(tick));
        player.setYRot(keyframes.yaw.interpolate(tick).floatValue());
        player.setYHeadRot(keyframes.headYaw.interpolate(tick).floatValue());
        player.setYBodyRot(keyframes.bodyYaw.interpolate(tick).floatValue());
        player.setXRot(keyframes.pitch.interpolate(tick).floatValue());
        player.setItemInHand(InteractionHand.MAIN_HAND, keyframes.mainHand.interpolate(tick, ItemStack.EMPTY).copy());
        player.setItemInHand(InteractionHand.OFF_HAND, keyframes.offHand.interpolate(tick, ItemStack.EMPTY).copy());
    }
}
