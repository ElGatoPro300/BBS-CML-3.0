package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;

import java.util.Map;
import java.util.WeakHashMap;

public class SwipeActionClip extends ActionClip
{
    /**
     * When {@link BBSSettings#replayActorPausedSwipeLoop} is off, records the film tick
     * on which a client entity already started a swipe, so a parked playhead does not
     * repeat the swing forever.
     */
    private static final Map<IEntity, Integer> CLIENT_ONE_SHOT_AT_TICK = new WeakHashMap<>();

    @Override
    public boolean isClient()
    {
        return true;
    }

    /**
     * Drop the one-shot lock when the film cursor leaves the swipe tick, so scrubbing
     * back can play the swing again.
     */
    public static void noteClientFilmTick(IEntity entity, int tick)
    {
        if (entity == null || BBSSettings.replayActorPausedSwipeLoop == null || BBSSettings.replayActorPausedSwipeLoop.get())
        {
            return;
        }

        Integer at = CLIENT_ONE_SHOT_AT_TICK.get(entity);

        if (at != null && at != tick)
        {
            CLIENT_ONE_SHOT_AT_TICK.remove(entity);
        }
    }

    @Override
    protected void applyClientAction(IEntity entity, Film film, Replay replay, int tick)
    {
        boolean loopWhileParked = BBSSettings.replayActorPausedSwipeLoop != null && BBSSettings.replayActorPausedSwipeLoop.get();

        if (!loopWhileParked)
        {
            Integer at = CLIENT_ONE_SHOT_AT_TICK.get(entity);

            if (at != null && at == tick)
            {
                return;
            }

            /* Claim the tick even if a swing is already in progress, so it does not
             * fire again after it ends while the cursor stays parked here */
            CLIENT_ONE_SHOT_AT_TICK.put(entity, tick);
        }

        entity.swingArm();
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        super.applyAction(actor, player, film, replay, tick);

        if (actor != null)
        {
            actor.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
        }
    }

    @Override
    protected Clip create()
    {
        return new SwipeActionClip();
    }
}
