package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.actions.types.SoundActionClip;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.mob.MobSizes;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Records the experience orbs that appear during a take, each one as a replay of its own that
 * follows where it goes. On playback nobody attracts an orb, so one that is only spawned again
 * stays where it was born. A collected one flies into who took it and is heard, as in the game.
 */
final class OrbCapture
{
    private static final String PICKUP_SOUND = "minecraft:entity.experience_orb.pickup";
    private static final double SCAN_RADIUS = 32D;
    /** Older ones were there before the take. */
    private static final int MAX_AGE = 20;
    /** How near a player an orb is gone has been taken by them. */
    private static final double TAKEN_REACH = 3D;
    /** The ticks the game takes to fly a collected orb into who took it. */
    private static final int TAKEN_TICKS = 3;
    private static final float TAKEN_HEIGHT = 0.5F;
    private static final float PICKUP_VOLUME = 0.1F;
    private static final float PICKUP_PITCH = 0.9F;
    private static final float PICKUP_PITCH_SPREAD = 0.35F;

    /** An orb that is being followed, and where it was seen the last. */
    private static final class Flight
    {
        private final Replay replay;
        private Vec3d place;

        private Flight(Replay replay)
        {
            this.replay = replay;
        }
    }

    /** By entity id. */
    private final Map<Integer, Flight> flights = new HashMap<>();
    private final Set<Integer> seen = new HashSet<>();

    void clear()
    {
        this.flights.clear();
        this.seen.clear();
    }

    /** @return whether the sound is one the replays of the orbs play */
    boolean playsSound(String id)
    {
        return id.equals(PICKUP_SOUND);
    }

    void record(MobCaptureRecorder recorder, Film film, int tick)
    {
        ClientWorld world = MinecraftClient.getInstance().world;
        ClientPlayerEntity self = MinecraftClient.getInstance().player;

        if (film == null || world == null || self == null || tick < 0)
        {
            return;
        }

        boolean changed = false;

        for (ExperienceOrbEntity orb : world.getEntitiesByClass(ExperienceOrbEntity.class, self.getBoundingBox().expand(SCAN_RADIUS),
            (found) -> found.isAlive() && found.age <= MAX_AGE && !this.seen.contains(found.getId())))
        {
            this.seen.add(orb.getId());

            /* One that the take captured as a mob has its replay already */
            if (recorder.replayIndexFor(orb.getId()) < 0)
            {
                Replay replay = this.add(film, orb, tick);

                if (replay != null)
                {
                    this.flights.put(orb.getId(), new Flight(replay));
                    changed = true;
                }
            }
        }

        Iterator<Map.Entry<Integer, Flight>> iterator = this.flights.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<Integer, Flight> entry = iterator.next();
            Flight flight = entry.getValue();
            Entity orb = world.getEntityById(entry.getKey());

            if (orb != null && !orb.isRemoved())
            {
                flight.place = orb.getEntityPos();
                this.key(flight.replay, tick, flight.place);
            }
            else
            {
                this.end(recorder, world, flight, tick);
                iterator.remove();
                changed = true;
            }
        }

        if (changed)
        {
            MobCaptureRecorder.refreshFilmUi(film);
        }
    }

    /** A replay for the orb, there from the tick on; {@code null} when it has no form. */
    private Replay add(Film film, ExperienceOrbEntity orb, int tick)
    {
        Form form = EntityFormCapture.capture(orb);

        if (!(form instanceof MobForm mobForm))
        {
            return null;
        }

        Replay[] added = new Replay[1];

        BaseValue.edit(film.replays, (replays) ->
        {
            Replay replay = replays.addReplay();

            MobSizes.fitHitbox(mobForm, orb);
            mobForm.hitbox.set(true);
            replay.form.set(mobForm);
            replay.label.set(orb.getName().getString());
            replay.category.set(EntityType.getId(orb.getType()).toString());
            replay.shadowSize.set(MobSizes.shadowRadius(orb));
            replay.shadowSizeZ.set(MobSizes.shadowRadius(orb));
            MobDeathCapture.appear(replay, tick);
            added[0] = replay;
        });

        return added[0];
    }

    /* Only the place: the picture of an orb faces the camera, which a turn of the replay would undo */
    private void key(Replay replay, int tick, Vec3d place)
    {
        BaseValue.edit(replay.keyframes, (keyframes) ->
        {
            keyframes.x.insert(tick, place.x);
            keyframes.y.insert(tick, place.y);
            keyframes.z.insert(tick, place.z);
        });
    }

    /** The orb is gone: into the player that is by it, or just away. */
    private void end(MobCaptureRecorder recorder, ClientWorld world, Flight flight, int tick)
    {
        PlayerEntity taker = flight.place == null ? null
            : world.getClosestPlayer(flight.place.x, flight.place.y, flight.place.z, TAKEN_REACH, false);

        if (taker == null)
        {
            MobDeathCapture.disappear(flight.replay, tick, false);

            return;
        }

        Vec3d into = taker.getEntityPos().add(0D, taker.getHeight() * TAKEN_HEIGHT, 0D);

        this.key(flight.replay, tick + TAKEN_TICKS - 1, into);
        MobDeathCapture.disappear(flight.replay, tick + TAKEN_TICKS, false);

        if (recorder.recordsSounds())
        {
            this.pickupSound(flight.replay, tick, into, world);
        }
    }

    private void pickupSound(Replay replay, int tick, Vec3d place, ClientWorld world)
    {
        BaseValue.edit(replay.actions, (actions) ->
        {
            SoundActionClip clip = new SoundActionClip();

            clip.tick.set(tick);
            clip.duration.set(1);
            clip.sound.set(PICKUP_SOUND);
            clip.category.set("PLAYERS");
            clip.position.set(new Point(place.x, place.y, place.z));
            clip.volume.set(PICKUP_VOLUME);
            clip.pitch.set(PICKUP_PITCH + (world.random.nextFloat() - world.random.nextFloat()) * PICKUP_PITCH_SPREAD);
            actions.addClip(clip);
        });
    }
}
