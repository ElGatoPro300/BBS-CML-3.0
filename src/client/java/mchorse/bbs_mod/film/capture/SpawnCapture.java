package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.UIKeys;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;

/** Captures the entities that are born during a take, which the server announces, once they are inside its area. */
final class SpawnCapture
{
    private final SpawnCandidates candidates = new SpawnCandidates();
    private EntityTypeFilter types = EntityTypeFilter.EVERYTHING;

    /** The choices for this take. */
    void begin(EntityTypeFilter types, int limit)
    {
        this.types = types;
        this.candidates.begin(limit);
    }

    void announce(int entityId)
    {
        this.candidates.announce(entityId);
    }

    boolean isEmpty()
    {
        return this.candidates.isEmpty();
    }

    void clear()
    {
        this.candidates.clear();
    }

    /**
     * Captures the ones that are inside the area at the tick, each in the group of its type and hidden until then.
     *
     * @return whether a replay was made
     */
    boolean record(MobCaptureRecorder recorder, Film film, int tick, ClientLevel world, CaptureConditions area)
    {
        boolean[] captured = {false};

        this.candidates.tick((entityId) -> this.find(recorder, world.getEntity(entityId), area), (entityId) ->
        {
            Entity entity = world.getEntity(entityId);

            recorder.openTypeGroup(film, typeOf(entity), entity.getType().getDescription().getString());

            if (!recorder.capture(film, tick, entity, false, null, BBSSettings.recordingVanillaMobPlaybackDefault.get()))
            {
                return false;
            }

            MobDeathCapture.appear(film.replays.getList().get(recorder.replayIndexFor(entityId)), tick);
            captured[0] = true;

            return true;
        });

        if (this.candidates.takeWarning())
        {
            TakeNotices.duringTake(UIKeys.FILM_MOB_CAPTURE_NEW_LIMIT_REACHED.format(this.candidates.getLimit()));
        }

        return captured[0];
    }

    /** The take is over: tells how many the limit left out. */
    void finish()
    {
        if (this.candidates.getLeftOut() > 0)
        {
            TakeNotices.afterTake(UIKeys.FILM_MOB_CAPTURE_NEW_LIMIT_LEFT_OUT.format(this.candidates.getLimit(), this.candidates.getLeftOut()));
        }
    }

    private SpawnCandidates.Place find(MobCaptureRecorder recorder, Entity entity, CaptureConditions area)
    {
        if (entity == null)
        {
            return SpawnCandidates.Place.AWAY;
        }

        if (!entity.isAlive() || !this.types.accepts(typeOf(entity)) || !recorder.canCapture(entity))
        {
            return SpawnCandidates.Place.REFUSED;
        }

        return area.contains(entity.getX(), entity.getY(), entity.getZ()) ? SpawnCandidates.Place.INSIDE : SpawnCandidates.Place.AWAY;
    }

    private static String typeOf(Entity entity)
    {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }
}
