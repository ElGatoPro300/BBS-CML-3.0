package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.Film;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.registry.Registries;

/** Captures the entities that are born during a take, which the server announces, once they are inside its area. */
final class SpawnCapture
{
    private final SpawnCandidates candidates = new SpawnCandidates();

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
    boolean record(MobCaptureRecorder recorder, Film film, int tick, ClientWorld world, CaptureConditions area, EntityTypeFilter types)
    {
        boolean[] captured = {false};

        this.candidates.tick((entityId) -> find(recorder, world.getEntityById(entityId), area, types), (entityId) ->
        {
            Entity entity = world.getEntityById(entityId);

            recorder.openTypeGroup(film, typeOf(entity), entity.getType().getName().getString());

            if (recorder.capture(film, tick, entity, false, null, BBSSettings.recordingVanillaMobPlaybackDefault.get()))
            {
                MobDeathCapture.appear(film.replays.getList().get(recorder.replayIndexFor(entityId)), tick);
                captured[0] = true;
            }
        });

        return captured[0];
    }

    private static SpawnCandidates.Place find(MobCaptureRecorder recorder, Entity entity, CaptureConditions area, EntityTypeFilter types)
    {
        if (entity == null)
        {
            return SpawnCandidates.Place.AWAY;
        }

        if (!entity.isAlive() || !types.accepts(typeOf(entity)) || !recorder.canCapture(entity))
        {
            return SpawnCandidates.Place.REFUSED;
        }

        return area.contains(entity.getX(), entity.getY(), entity.getZ()) ? SpawnCandidates.Place.INSIDE : SpawnCandidates.Place.AWAY;
    }

    private static String typeOf(Entity entity)
    {
        return Registries.ENTITY_TYPE.getId(entity.getType()).toString();
    }
}
