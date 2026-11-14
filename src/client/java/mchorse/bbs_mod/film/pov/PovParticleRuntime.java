package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovTrackSampling;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.particle.Particle;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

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
        Transform transform = clip.transform.interpolate(local, new Transform());
        Matrix4f matrix = transform.createMatrix();
        Matrix3f rotation = transform.createRotationMatrix();
        Vector3d origin = new Vector3d(matrix.getTranslation(new Vector3f()));
        Vector3f velocity = new Vector3f(clip.velocity.interpolate(local, new Vector3f()));
        matrix.transformDirection(velocity);
        Vector3f spread = new Vector3f(clip.spread.interpolate(local, new Vector3f()));
        spread.mul(Math.abs(transform.scale.x), Math.abs(transform.scale.y), Math.abs(transform.scale.z));
        float scale = Math.max(0F, clip.size.interpolate(local, 1F))
            * (Math.abs(transform.scale.x) + Math.abs(transform.scale.y) + Math.abs(transform.scale.z)) / 3F;
        if (clip.space.get().equals("actor") && actor != null)
        {
            float birth = clip.burst.get() ? clip.tick.get() - clip.sourceOffset.get() : replayTick;
            float yaw = (float) Math.toRadians(replay.keyframes.yaw.interpolate(birth, (double) actor.getYaw()));
            Vector3f offset = new Vector3f((float) origin.x, (float) origin.y, (float) origin.z).rotateY(-yaw);
            origin.set(offset).add(replay.keyframes.x.interpolate(birth, actor.getX()), replay.keyframes.y.interpolate(birth, actor.getY()),
                replay.keyframes.z.interpolate(birth, actor.getZ()));
            velocity.rotateY(-yaw);
            rotation = new Matrix3f().rotationY(-yaw).mul(rotation);
        }
        else if (clip.space.get().equals("view"))
        {
            origin.z -= 1D;
        }
        String configuration = settings + count + "/" + frequency + "/" + spread + "/" + velocity + "/" + origin + "/" + rotation;
        if (clip.itemUse.get()) configuration += "/item-use/" + itemUseSignature(replay);
        if (local == this.localTick && !Objects.equals(configuration, this.configuration))
        {
            this.emitter.clear();
        }
        this.configuration = configuration;
        this.localTick = local;
        this.form.count.set(count);
        this.form.frequency.set(frequency);
        this.form.offsetX.set(Math.abs(spread.x));
        this.form.offsetY.set(Math.abs(spread.y));
        this.form.offsetZ.set(Math.abs(spread.z));
        this.form.local.set(true);
        this.emitter.configure(clip.seed.get(), clip.burst.get(), scale, Math.max(0, Math.min(2000, PovTrackSampling.held(clip.lifetime, local, 0))));
        this.emitter.setVelocity(velocity);
        this.emitter.setCollision(!clip.space.get().equals("view") && clip.collision.get());
        this.emitter.setEmissionFilter(clip.itemUse.get()
            ? birth -> replay.pov.hand.showUseParticles.interpolate(birth + clip.tick.get() - clip.sourceOffset.get(), true) : null);
        this.emitter.synchronize(origin, rotation, local, local - (float) Math.floor(local));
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
        this.configuration = null;
        this.localTick = Float.NaN;
    }

}
