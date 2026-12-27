package mchorse.bbs_mod.film;

import mchorse.bbs_mod.camera.clips.ActorHistory;
import mchorse.bbs_mod.camera.clips.ActorPose;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.utils.CollectionUtils;

/**
 * Reads where the actors of a film were from the keyframes of their replays, the same way the film moves them.
 */
public final class FilmActorHistory implements ActorHistory
{
    private final BaseFilmController controller;
    private StubEntity placed;

    public FilmActorHistory(BaseFilmController controller)
    {
        this.controller = controller;
    }

    @Override
    public ActorPose sample(int index, double lag, float transition)
    {
        IEntity live = this.controller.getEntities().get(index);
        Replay replay = CollectionUtils.getSafe(this.controller.film.replays.getList(), index);

        /* A rider is placed by its mount, and a controlled actor by the player: their keyframes don't tell */
        if (live == null || replay == null || live.getMountTarget() != null || !this.controller.hasActorHistory(live))
        {
            return null;
        }

        if (this.placed == null || this.placed.getWorld() != live.getWorld())
        {
            this.placed = new StubEntity(live.getWorld());
        }

        double time = this.controller.getEntityTime(transition) - lag;
        int tick = (int) Math.floor(time);
        int localTick = replay.getTick(tick + 1);

        /* An entity goes from the tick before to the one it was applied at */
        replay.keyframes.applyMovement(localTick, this.placed, FilmModifierPlayback.movementTime(replay, live.getForm()));
        FilmModifierPlayback.applyEntityChannels(this.placed, replay, localTick);

        return new ActorPose(this.placed, (float) (time - tick), live, transition);
    }
}
