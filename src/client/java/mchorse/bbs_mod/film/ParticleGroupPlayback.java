package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleGroupSettings;
import mchorse.bbs_mod.forms.particles.IsolatedParticleHost;
import mchorse.bbs_mod.forms.particles.SeededParticleSet;
import mchorse.bbs_mod.forms.renderers.particleeffects.ParticleEffectsEmitting;
import mchorse.bbs_mod.particles.emission.ParticleBudget;
import mchorse.bbs_mod.particles.emission.ParticleTimeline;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.world.ClientWorld;

import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The particles of the Particle groups of a film. As for the modifier of the same family they are made, moved and drawn here, each tick
 * from a seed, so the same tick of a film shows the same particles whenever it is reached: a playhead that stays shows them frozen, and one
 * that jumps gets them made again from the ticks before, reading the keys of each emitter at each of those ticks.
 */
final class ParticleGroupPlayback
{
    /** The ticks made again behind a playhead that jumps. */
    private static final int HISTORY = 100;

    private final Map<String, SeededParticleSet> sets = new HashMap<>();
    private final ParticleStreamPlayback streams = new ParticleStreamPlayback();
    /** The replays whose changes make the particles again: what they gave off before may not be so any more. */
    private final Map<Replay, IValueListener> watched = new IdentityHashMap<>();
    /** The channels with keys of each emitter of each replay, found once and again after a change: most emitters have none. */
    private final Map<Replay, Map<ParticleEmitterEntry, Map<String, KeyframeChannel<?>>>> keyed = new IdentityHashMap<>();
    private boolean changed;

    void clear()
    {
        this.sets.values().forEach(SeededParticleSet::clear);
        this.sets.clear();
        this.watched.forEach((replay, listener) -> replay.removePostCallback(listener));
        this.watched.clear();
        this.keyed.clear();
        this.streams.clear();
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
            this.keyed.clear();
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

            int target = (int) Math.floor(replay.getTick(controller.getTick()));

            this.walk(entity.getForm(), entity, "", (group, holder, prefix) ->
            {
                for (ParticleEmitterEntry emitter : group.emitters.entries())
                {
                    String key = replay.getId() + "/" + prefix + emitter.getId();
                    SeededParticleSet set = this.sets.computeIfAbsent(key, (id) -> new SeededParticleSet(new ParticleBudget(ParticleBudget.DEFAULT_LIMIT)));

                    this.watch(replay);
                    shown.add(key);
                    set.advance(ParticleTimeline.Mode.REBUILD, target, HISTORY, (particles, tick) -> this.step(particles, controller, replay, group, holder, prefix, emitter, target, tick));
                    drawn.addAll(set.getParticles());
                    transition[0] = controller.getTransition(entity, delta);
                }
            }, (stream, holder, prefix) ->
            {
                /* The id of an emitter never starts with a letter and a slash, so this cannot be the key of one */
                String key = replay.getId() + "/" + prefix + "#stream";
                SeededParticleSet set = this.sets.computeIfAbsent(key, (id) -> new SeededParticleSet(new ParticleBudget(ParticleBudget.DEFAULT_LIMIT)));

                this.watch(replay);
                shown.add(key);
                set.advance(ParticleTimeline.Mode.REBUILD, target, HISTORY, (particles, tick) -> this.streams.step(particles, stream, controller, replay, holder, target, tick));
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

    private interface GroupVisitor
    {
        /** @param prefix the path of the form among the parts of the form of the replay: empty for the form itself, {@code 0/} for its first part */
        void group(ParticleGroupForm group, IEntity holder, String prefix);
    }

    private interface StreamVisitor
    {
        void stream(ParticleStreamForm stream, IEntity holder, String prefix);
    }

    /** The Particle groups and streams of a form and of the body parts of it. */
    private void walk(Form form, IEntity entity, String prefix, GroupVisitor groups, StreamVisitor streams)
    {
        if (form == null || !form.visible.get())
        {
            return;
        }

        if (form instanceof ParticleGroupForm group)
        {
            groups.group(group, entity, prefix);
        }
        else if (form instanceof ParticleStreamForm stream)
        {
            streams.stream(stream, entity, prefix);
        }

        List<BodyPart> parts = form.parts.getAllTyped();

        for (int i = 0; i < parts.size(); i++)
        {
            BodyPart part = parts.get(i);

            this.walk(part.getForm(), part.useTarget.get() ? entity : part.getEntity(), StringUtils.combinePaths(prefix, String.valueOf(i)) + "/", groups, streams);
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

    /** The channels of an emitter that have keys, by the name of the value; empty for an emitter with no keys at all. */
    private Map<String, KeyframeChannel<?>> keyedChannels(Replay replay, String prefix, ParticleEmitterEntry emitter)
    {
        return this.keyed.computeIfAbsent(replay, (key) -> new IdentityHashMap<>()).computeIfAbsent(emitter, (entry) ->
        {
            Map<String, KeyframeChannel<?>> found = new HashMap<>();

            for (BaseValue value : entry.getAll())
            {
                KeyframeChannel<?> channel = replay.properties.properties.get(prefix + "emitters/" + entry.getId() + "/" + value.getId());

                if (channel != null && !channel.isEmpty())
                {
                    found.put(value.getId(), channel);
                }
            }

            return found;
        });
    }

    /** What one emitter gives off at one tick, from where its form is then, with its values at that tick. */
    private void step(SeededParticleSet set, BaseFilmController controller, Replay replay, ParticleGroupForm group, IEntity holder,
        String prefix, ParticleEmitterEntry emitter, int target, int tick)
    {
        Map<String, KeyframeChannel<?>> channels = this.keyedChannels(replay, prefix, emitter);
        ParticleGroupSettings.Resolved resolved = ParticleGroupSettings.resolve(emitter, channels.isEmpty() ? null : (name) ->
        {
            KeyframeChannel<?> channel = channels.get(name);

            return channel == null ? null : channel.interpolate(tick);
        });

        if (!ParticleGroupSettings.runsAt(resolved, tick, 0))
        {
            return;
        }

        Vector3f origin = ParticleEffectsEmitting.formOrigin(group, holder, 1F);
        Vector3d place = ParticleEffectsPlayback.placeAt(controller, replay, holder, tick - target).add(origin.x, origin.y, origin.z);

        ParticleEffectsEmitting.emit(set, resolved.settings(), prefix + emitter.getId(), group, tick, resolved.start(), List.of(place), false, true, (particle) -> {});
    }
}
