package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.particles.BubbleParticle;
import mchorse.bbs_mod.forms.particles.IsolatedParticleHost;
import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleFactory;
import mchorse.bbs_mod.forms.particles.VanillaParticleScope;
import mchorse.bbs_mod.forms.renderers.rope.RopeRenderer;
import mchorse.bbs_mod.modifiers.rope.FishingParticles;
import mchorse.bbs_mod.modifiers.rope.RopeDestination;
import mchorse.bbs_mod.modifiers.rope.RopeSettings;
import mchorse.bbs_mod.modifiers.rope.RopeTable;
import mchorse.bbs_mod.particles.emission.ParticleSeeds;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.random.Random;

import org.joml.Vector3d;

import io.netty.util.collection.IntObjectMap;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The particles of the fishing lines of a film. They are not the ones of the world: they are made,
 * moved and drawn here, each tick from a seed, so the same tick of a film shows the same particles
 * whenever it is reached. A playhead that stays shows them frozen, and one that jumps gets them made
 * again from the ticks before.
 */
final class FishingParticlePlayback
{
    /** The ticks made again behind a playhead that jumps: longer than the particles of a line live. */
    private static final int HISTORY = 100;
    private static final int MAX_PARTICLES = 2048;
    private static final long MIX = 0x9E3779B97F4A7C15L;

    /** The particles of one line, and the tick they are at. */
    private static final class Line
    {
        private final List<Particle> particles = new ArrayList<>();
        private final Map<Particle, Long> seeds = new IdentityHashMap<>();
        /** The ones that only live where the line lets its bubbles. */
        private final Set<Particle> bubbles = Collections.newSetFromMap(new IdentityHashMap<>());
        private int tick = Integer.MIN_VALUE;
        /** Where the bobber was in the last tick made, {@code null} when the line was not there. */
        private Vector3d bobber;

        private void clear()
        {
            this.particles.forEach(Particle::markDead);
            this.particles.clear();
            this.seeds.clear();
            this.bubbles.clear();
            this.tick = Integer.MIN_VALUE;
            this.bobber = null;
        }
    }

    private final Map<String, Line> lines = new HashMap<>();
    /** The replays whose changes make the lines again: what they gave off before may not be so any more. */
    private final Map<Replay, IValueListener> watched = new IdentityHashMap<>();
    private boolean changed;

    void clear()
    {
        this.lines.values().forEach(Line::clear);
        this.lines.clear();
        this.watched.forEach((replay, listener) -> replay.removePostCallback(listener));
        this.watched.clear();
        this.changed = false;
    }

    void render(BaseFilmController controller, LightmapTextureManager lightmap, Camera camera, float delta)
    {
        ClientWorld world = MinecraftClient.getInstance().world;

        if (controller.film == null || world == null)
        {
            this.clear();

            return;
        }

        if (this.changed)
        {
            this.lines.values().forEach(Line::clear);
            this.changed = false;
        }

        List<Replay> replays = controller.film.replays.getList();
        IntObjectMap<IEntity> entities = controller.getEntities();
        FilmReplayPlaces places = new FilmReplayPlaces(replays, entities, 1F);
        List<Particle> drawn = new ArrayList<>();
        Set<String> shown = new HashSet<>();
        float[] transition = {1F};

        for (int i = 0; i < replays.size(); i++)
        {
            Replay replay = replays.get(i);
            IEntity entity = entities.get(i);

            if (entity == null || !ReplayGroups.isEnabled(replay) || i == controller.exception
                || !GroupApplication.isVisible(replay, replay.getTick(controller.getTick())))
            {
                continue;
            }

            FishingLines.forEach(entity.getForm(), entity, (form, holder, entry) ->
            {
                String key = replay.getId() + "/" + entry.instanceId();
                Line line = this.lines.computeIfAbsent(key, (id) -> new Line());

                this.watch(replay);
                shown.add(key);
                this.advance(line, controller, world, replays, replay, places, form, holder, entry);
                drawn.addAll(line.particles);
                transition[0] = controller.getTransition(entity, delta);
            });
        }

        this.lines.entrySet().removeIf((entry) ->
        {
            if (!shown.contains(entry.getKey()))
            {
                entry.getValue().clear();

                return true;
            }

            return false;
        });

        if (!drawn.isEmpty())
        {
            /* Drawn as the game draws its own, writing depth: shaders draw these before the water, which hides what writes none */
            ((IsolatedParticleHost) MinecraftClient.getInstance().particleManager).bbs$renderIsolated(drawn, lightmap, camera, transition[0], false);
        }
    }

    private void watch(Replay replay)
    {
        this.watched.computeIfAbsent(replay, (key) ->
        {
            IValueListener listener = (BaseValue value, int flag) -> this.changed = true;

            replay.postCallback(listener);

            return listener;
        });
    }

    /** Brings a line to the tick of its modifier: one step on, or all over from the ticks before. */
    private void advance(Line line, BaseFilmController controller, ClientWorld world, List<Replay> replays, Replay replay,
        FilmReplayPlaces places, Form form, IEntity holder, RopeTable.Entry entry)
    {
        int target = (int) Math.floor(entry.tick());

        if (target == line.tick)
        {
            return;
        }

        int from = target;

        if (line.tick == Integer.MIN_VALUE || target != line.tick + 1)
        {
            line.clear();
            from = Math.max(0, target - HISTORY);
        }

        for (int tick = from; tick <= target; tick++)
        {
            this.step(line, controller, world, replays, replay, places, form, holder, entry, tick);
        }

        line.tick = target;
    }

    private void step(Line line, BaseFilmController controller, ClientWorld world, List<Replay> replays, Replay replay,
        FilmReplayPlaces places, Form form, IEntity holder, RopeTable.Entry entry, int tick)
    {
        RopeSettings settings = entry.at().apply((float) tick);
        FishingParticles particles = settings == null ? null : settings.particles();
        List<Vector3d> popped = this.move(line, world, particles, tick);

        if (particles == null)
        {
            line.bobber = null;

            return;
        }

        Random random = Random.create(ParticleSeeds.scramble(Objects.hash(particles.seed(), entry.instanceId()) * MIX ^ tick));

        for (Vector3d place : popped)
        {
            ParticleEffect pop = FishingEmission.resolve(particles.pop());

            if (pop != null)
            {
                this.create(line, random, false, pop, place.x, place.y, place.z, 0D, 0D, 0D);
            }
        }

        Vector3d before = line.bobber;
        Vector3d bobber = RopeRenderer.bobberPlace(form, holder, settings, places, 1F);

        line.bobber = bobber;

        if (bobber == null)
        {
            return;
        }

        bobber.add(moved(controller, replays, replay, settings, tick - (int) Math.floor(entry.tick())));

        int way = Objects.hash(particles.seed(), entry.instanceId(), particles.phase().start());
        FishingEmission.Spawner spawner = (bubble, effect, x, y, z, vx, vy, vz) -> this.create(line, random, bubble, effect, x, y, z, vx, vy, vz);

        if (FishingEmission.entered(world, before, bobber))
        {
            FishingEmission.enter(spawner, bobber, new Vector3d(bobber).sub(before), particles, random);
        }

        FishingEmission.emit(spawner, world, bobber, particles, way, random);
    }

    /**
     * Moves the particles of a line a tick on and takes off the dead ones.
     *
     * @return the places where a bubble left where it can live and died of it
     */
    private List<Vector3d> move(Line line, ClientWorld world, FishingParticles particles, int tick)
    {
        List<Vector3d> popped = new ArrayList<>();

        for (Particle particle : line.particles)
        {
            try (VanillaParticleScope scope = VanillaParticleScope.seeded(line.seeds.get(particle) ^ tick * MIX))
            {
                particle.tick();
            }

            if (particles != null && particle.isAlive() && line.bubbles.contains(particle))
            {
                Box box = particle.getBoundingBox();
                Vector3d place = new Vector3d((box.minX + box.maxX) / 2D, box.minY, (box.minZ + box.maxZ) / 2D);

                if (!FishingEmission.lets(world, particles.habitat(), place.x, place.y, place.z))
                {
                    particle.markDead();
                    popped.add(place);
                }
            }
        }

        line.particles.removeIf((particle) ->
        {
            if (particle.isAlive())
            {
                return false;
            }

            line.seeds.remove(particle);
            line.bubbles.remove(particle);

            return true;
        });

        return popped;
    }

    /** A particle of the line, made from the next seed of the random of its tick. */
    private void create(Line line, Random random, boolean bubble, ParticleEffect effect,
        double x, double y, double z, double vx, double vy, double vz)
    {
        if (line.particles.size() >= MAX_PARTICLES)
        {
            return;
        }

        VanillaParticleFactory factory = (VanillaParticleFactory) MinecraftClient.getInstance().particleManager;
        long seed = random.nextLong();
        Particle particle;

        try (VanillaParticleScope scope = VanillaParticleScope.seeded(seed))
        {
            particle = factory.bbs$createParticle(effect, x, y, z, vx, vy, vz);
        }

        if (particle == null)
        {
            return;
        }

        /* The rule of the line takes the place of the water rule of the bubbles of the game */
        ((ManagedVanillaParticle) particle).bbs$freeFromWater();
        line.particles.add(particle);
        line.seeds.put(particle, seed);

        if (bubble || particle instanceof BubbleParticle)
        {
            line.bubbles.add(particle);
        }
    }

    /**
     * How the end of the line was away from where it is now, some ticks back: the places of the replays are only known
     * for now, so what they walked in between is read from their keys. A point of the world does not walk.
     */
    private static Vector3d moved(BaseFilmController controller, List<Replay> replays, Replay holder, RopeSettings settings, int ago)
    {
        Replay anchor = null;

        if (settings.destination() == RopeDestination.ENTITY)
        {
            for (Replay replay : replays)
            {
                if (replay.uid.get().equals(settings.replay()))
                {
                    anchor = replay;
                }
            }
        }
        else if (settings.relative())
        {
            anchor = holder;
        }

        if (anchor == null || ago == 0)
        {
            return new Vector3d();
        }

        float now = anchor.getTick(controller.getTick());
        float then = now + ago;

        return new Vector3d(
            anchor.keyframes.x.interpolate(then) - anchor.keyframes.x.interpolate(now),
            anchor.keyframes.y.interpolate(then) - anchor.keyframes.y.interpolate(now),
            anchor.keyframes.z.interpolate(then) - anchor.keyframes.z.interpolate(now)
        );
    }
}
