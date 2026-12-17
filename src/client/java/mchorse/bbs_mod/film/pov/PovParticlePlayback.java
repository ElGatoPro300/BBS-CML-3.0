package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.particles.IsolatedParticleHost;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One controller owns/retires its emitter runtimes; sheet drawing is batched once per native pass. */
public final class PovParticlePlayback
{
    private final Map<PovParticleClip, PovParticleRuntime> runtimes = new IdentityHashMap<>();

    public void render(BaseFilmController controller, LightmapTextureManager lightmap, Camera camera, float delta)
    {
        if (controller.film == null)
        {
            this.clear();
            return;
        }
        List<Particle> particles = new ArrayList<>();
        Set<PovParticleClip> active = Collections.newSetFromMap(new IdentityHashMap<>());
        PovPlaybackFrame pov = PovPlaybackFrame.current(delta);
        List<Replay> replays = controller.film.replays.getList();
        for (int i = 0; i < replays.size() && particles.size() < 8192; i++)
        {
            Replay replay = replays.get(i);
            IEntity actor = controller.getEntities().get(i);
            if (!ReplayGroups.isEnabled(replay) || actor == null || i == controller.exception
                || pov != null && pov.replay() == replay && pov.clip() != null && !pov.clip().actions.get())
            {
                continue;
            }
            float tick = replay.getTick(controller.getTick()) + controller.getTransition(actor, delta);
            for (PovParticleClip clip : replay.pov.actions.getClips(PovParticleClip.class))
            {
                if (particles.size() >= 8192)
                {
                    break;
                }
                if (clip.space.get().equals("view") || clip.opacity(tick) <= 0F)
                {
                    continue;
                }
                active.add(clip);
                List<Particle> sampled = this.runtimes.computeIfAbsent(clip, key -> new PovParticleRuntime()).sample(clip, replay, actor, tick);
                particles.addAll(sampled.subList(0, Math.min(sampled.size(), 8192 - particles.size())));
            }
        }
        this.runtimes.entrySet().removeIf(entry ->
        {
            if (!active.contains(entry.getKey()))
            {
                entry.getValue().clear();
                return true;
            }
            return false;
        });
        if (!particles.isEmpty())
        {
            ((IsolatedParticleHost) MinecraftClient.getInstance().particleManager).bbs$renderIsolated(particles, lightmap, camera, delta, true);
        }
    }

    public void clear()
    {
        this.runtimes.values().forEach(PovParticleRuntime::clear);
        this.runtimes.clear();
    }
}
