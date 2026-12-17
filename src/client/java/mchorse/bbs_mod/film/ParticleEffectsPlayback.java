package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.IsolatedParticleHost;
import mchorse.bbs_mod.forms.particles.SeededParticleSet;
import mchorse.bbs_mod.forms.particles.VanillaParticleEffects;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsSettings;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsSpecs;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsTable;
import mchorse.bbs_mod.particles.emission.ParticleBudget;
import mchorse.bbs_mod.particles.emission.ParticleEmission;
import mchorse.bbs_mod.particles.emission.ParticleTimeline;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.util.Identifier;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The particles of the Particle effects modifiers of a film. They are not the ones of the world: they are made, moved and
 * drawn here, each tick from a seed, so the same tick of a film shows the same particles whenever it is reached. A
 * playhead that stays shows them frozen, and one that jumps gets them made again from the ticks before.
 */
final class ParticleEffectsPlayback
{
    /** The ticks made again behind a playhead that jumps. */
    private static final int HISTORY = 100;

    private final Map<String, SeededParticleSet> sets = new HashMap<>();
    /** The replays whose changes make the particles again: what they gave off before may not be so any more. */
    private final Map<Replay, IValueListener> watched = new IdentityHashMap<>();
    private boolean changed;

    void clear()
    {
        this.sets.values().forEach(SeededParticleSet::clear);
        this.sets.clear();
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
            this.sets.values().forEach(SeededParticleSet::clear);
            this.changed = false;
        }

        List<Replay> replays = controller.film.replays.getList();
        List<Particle> drawn = new ArrayList<>();
        Set<String> shown = new HashSet<>();
        float[] transition = {1F};

        for (int i = 0; i < replays.size(); i++)
        {
            Replay replay = replays.get(i);
            IEntity entity = controller.getEntities().get(i);

            if (entity == null || !ReplayGroups.isEnabled(replay) || i == controller.exception
                || !GroupApplication.isVisible(replay, replay.getTick(controller.getTick())))
            {
                continue;
            }

            ParticleEffectsLines.forEach(entity.getForm(), entity, (form, holder, entry) ->
            {
                String key = replay.getId() + "/" + entry.instanceId();
                SeededParticleSet set = this.sets.computeIfAbsent(key, (id) -> new SeededParticleSet(new ParticleBudget(ParticleBudget.DEFAULT_LIMIT)));
                int target = (int) Math.floor(entry.tick());

                this.watch(replay);
                shown.add(key);
                set.advance(ParticleTimeline.Mode.REBUILD, target, HISTORY, (particles, tick) -> this.step(particles, controller, replay, form, holder, entry, target, tick));
                drawn.addAll(set.getParticles());
                transition[0] = controller.getTransition(entity, delta);
            });
        }

        this.sets.entrySet().removeIf((entry) ->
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

    /** What one emitter gives off at one tick, from where its form is then. */
    private void step(SeededParticleSet set, BaseFilmController controller, Replay replay, Form form, IEntity holder,
        ParticleEffectsTable.Entry entry, int target, int tick)
    {
        ParticleEffectsSettings settings = entry.at().apply((float) tick);

        if (settings == null)
        {
            return;
        }

        ParticleEffect effect = resolve(settings);
        ParticleEffectsSpecs.Emitter emitter = ParticleEffectsSpecs.of(settings, entry.instanceId(), form.hitboxWidth.get(), form.hitboxHeight.get(), tick);

        if (effect == null || settings.burst() && !ParticleEffectsSpecs.burstStarts(settings, entry.at().apply((float) (tick - 1))))
        {
            return;
        }

        Vector3d place = this.placeAt(controller, replay, holder, tick - target);

        for (ParticleEmission.Spawn spawn : ParticleEmission.spawns(emitter.spec(), tick))
        {
            set.spawn(effect, spawn, place.x + emitter.x(), place.y + emitter.y(), place.z + emitter.z());
        }
    }

    /** Where the foot of the entity was some ticks before or after now: its place, and how far its keys walked in between. */
    private Vector3d placeAt(BaseFilmController controller, Replay replay, IEntity entity, int ago)
    {
        Vector3d place = new Vector3d(entity.getX(), entity.getY(), entity.getZ());

        if (ago != 0)
        {
            float now = replay.getTick(controller.getTick());
            float then = now + ago;

            place.add(
                replay.keyframes.x.interpolate(then) - replay.keyframes.x.interpolate(now),
                replay.keyframes.y.interpolate(then) - replay.keyframes.y.interpolate(now),
                replay.keyframes.z.interpolate(then) - replay.keyframes.z.interpolate(now));
        }

        return place;
    }

    /** The particle of the game for the stored one, {@code null} when it does not name one. */
    private static ParticleEffect resolve(ParticleEffectsSettings settings)
    {
        ParticleSettings particle = new ParticleSettings();

        particle.particle = Identifier.tryParse(settings.particle());
        particle.arguments = settings.arguments();

        return VanillaParticleEffects.resolve(particle);
    }
}
