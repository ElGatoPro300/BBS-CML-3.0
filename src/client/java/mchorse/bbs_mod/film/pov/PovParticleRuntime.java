package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovTrackSampling;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter.EmissionTransform;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import net.minecraft.client.particle.Particle;

import java.util.List;
import java.util.Objects;

/** Per-clip native emitter; no generated particle joins the world's real queues. */
public final class PovParticleRuntime
{
    private final VanillaParticleForm form = new VanillaParticleForm();
    private final VanillaParticleEmitter emitter = new VanillaParticleEmitter(this.form, true);
    private String settings;
    private String configuration;
    private float localTick = Float.NaN;
    private final IValueListener sourceChanged = (value, flag) -> this.emissionsDirty = true;
    private Replay sourceReplay;
    private PovParticleClip sourceClip;
    private IEntity sourceActor;
    private boolean emissionsDirty;

    private static int itemUseSignature(Replay replay)
    {
        int hash = 1;
        for (Keyframe<Boolean> key : replay.pov.hand.showUseParticles.getKeyframes())
        {
            hash = 31 * hash + Float.floatToIntBits(key.getTick());
            hash = 31 * hash + (key.getValue() ? 1 : 0);
        }
        return hash;
    }

    public List<Particle> sample(PovParticleClip clip, Replay replay, IEntity actor, float replayTick)
    {
        this.observe(clip, replay, actor);
        float local = clip.sourceTick(replayTick);
        float alpha = clip.opacity(replayTick) * (float) clip.layout.value(clip.layout.opacity, local);
        if (alpha <= 0F)
        {
            this.clear();
            return List.of();
        }
        String settings = clip.settings.interpolate(local, PovParticleClip.DEFAULT_SETTINGS);
        if (!Objects.equals(this.settings, settings))
        {
            this.settings = settings;
            this.form.settings.set(PovClientParticles.resolve(settings));
        }
        int count = Math.max(0, Math.min(8192, PovTrackSampling.held(clip.count, local, 1)));
        int frequency = Math.max(1, PovTrackSampling.held(clip.frequency, local, 1));
        EmissionTransform transform = PovParticleEmissionTransform.sample(clip, replay, actor, local);
        String configuration = settings + count + "/" + frequency + "/" + transform;
        if (clip.itemUse.get()) configuration += "/item-use/" + itemUseSignature(replay);
        if (local == this.localTick && !Objects.equals(configuration, this.configuration))
        {
            this.emitter.clear();
        }
        this.configuration = configuration;
        this.localTick = local;
        this.form.count.set(count);
        this.form.frequency.set(frequency);
        this.form.local.set(true);
        this.emitter.configure(clip.seed.get(), clip.burst.get(), 1F, Math.max(0, Math.min(2000, PovTrackSampling.held(clip.lifetime, local, 0))));
        this.emitter.setCollision(!clip.space.get().equals("view") && clip.collision.get());
        this.emitter.setEmissionTransform(birth -> PovParticleEmissionTransform.sample(clip, replay, actor, birth));
        this.emitter.setEmissionFilter(clip.itemUse.get()
            ? birth -> replay.pov.hand.showUseParticles.interpolate(birth + clip.tick.get() - clip.sourceOffset.get(), true) : null);
        this.emitter.synchronize(transform.position(), transform.rotation(), local, local - (float) Math.floor(local));
        Color tint = clip.tint.interpolate(local, Color.white());
        for (Particle particle : this.emitter.getParticles())
        {
            ((ManagedVanillaParticle) particle).bbs$tint(tint.r, tint.g, tint.b, tint.a * alpha);
        }
        return this.emitter.getParticles();
    }

    public void clear()
    {
        this.emitter.clear();
        this.emitter.setEmissionFilter(null);
        this.emitter.setEmissionTransform(null);
        this.configuration = null;
        this.localTick = Float.NaN;
        if (this.sourceReplay != null) this.sourceReplay.removePostCallback(this.sourceChanged);
        if (this.sourceClip != null) this.sourceClip.removePostCallback(this.sourceChanged);
        this.sourceReplay = null;
        this.sourceClip = null;
        this.sourceActor = null;
        this.emissionsDirty = false;
    }

    private void observe(PovParticleClip clip, Replay replay, IEntity actor)
    {
        if (this.sourceReplay != replay || this.sourceClip != clip || this.sourceActor != actor)
        {
            this.clear();
            this.sourceReplay = replay;
            this.sourceClip = clip;
            this.sourceActor = actor;
            replay.postCallback(this.sourceChanged);
            clip.postCallback(this.sourceChanged);
        }
        if (this.emissionsDirty)
        {
            this.emitter.clear();
            this.emissionsDirty = false;
        }
    }

}
