package mchorse.bbs_mod.forms.renderers.particleeffects;

import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.SeededParticleSet;
import mchorse.bbs_mod.forms.particles.VanillaParticleEffects;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsSettings;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsSpecs;
import mchorse.bbs_mod.particles.emission.ParticleEmission;
import mchorse.bbs_mod.particles.emission.ParticleSeeds;

import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceLocation;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** What the film and the editor preview share to give particles off: the particle of the game, the places and the spawning. */
public final class ParticleEffectsEmitting
{
    private ParticleEffectsEmitting()
    {}

    /** The particle of the game for the stored one, {@code null} when it does not name one. */
    public static ParticleOptions resolve(ParticleEffectsSettings settings)
    {
        ParticleSettings particle = new ParticleSettings();

        particle.particle = ResourceLocation.tryParse(settings.particle());
        particle.arguments = settings.arguments();

        return VanillaParticleEffects.resolve(particle);
    }

    /** Where the foot of a form is, in the space of its entity, turned as the entity is and not moved: the place a group of emitters stands on. */
    public static Vector3f formOrigin(Form form, IEntity entity, float transition)
    {
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);

        if (renderer == null || entity == null)
        {
            return new Vector3f();
        }

        return BaseFilmController.getMatrixForRenderWithRotation(entity, entity.getX(), entity.getY(), entity.getZ(), transition)
            .mul(renderer.formMatrix(transition)).transformPosition(new Vector3f());
    }

    /**
     * Where the bones of a form are, in the space of the entity but turned as the entity is and not moved: the places the particles
     * of a Limb scope come from. A bone the form does not have gives no place.
     */
    public static List<Vector3f> bonePlaces(Form form, IEntity entity, List<String> bones, float transition)
    {
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);
        List<Vector3f> places = new ArrayList<>();

        if (renderer == null || entity == null)
        {
            return places;
        }

        MatrixCache matrices = renderer.collectMatrices(entity, transition);
        Matrix4f base = matrices.has("") ? matrices.get("").matrix() : null;
        Matrix4f local = BaseFilmController.getMatrixForRenderWithRotation(entity, entity.getX(), entity.getY(), entity.getZ(), transition)
            .mul(renderer.formMatrix(transition));

        if (base == null || Math.abs(base.determinant()) < 1.0E-12F)
        {
            return places;
        }

        Matrix4f inverse = new Matrix4f(base).invert();

        for (String id : bones)
        {
            LimbTarget target = LimbTarget.parse(id);

            if (target != null && matrices.has(target.getBone()))
            {
                Vector3f point = inverse.mul(matrices.get(target.getBone()).matrix(), new Matrix4f()).getTranslation(new Vector3f());

                places.add(local.transformPosition(point));
            }
        }

        return places;
    }

    /**
     * Gives one tick of an emitter off at some places: one emitter of its own at each, so two bones do not give the same particles.
     *
     * @param places   where each emitter stands, in the space the particles are made in; one for a form with no bones
     * @param atBones  whether the places are bones
     * @param burstNow whether a burst happens at this tick
     * @param born     told of each particle that was made
     */
    public static void emit(SeededParticleSet set, ParticleEffectsSettings settings, String instanceId, Form form, int tick,
        List<Vector3d> places, boolean atBones, boolean burstNow, Consumer<Particle> born)
    {
        emit(set, settings, instanceId, form, tick, 0, places, atBones, burstNow, born);
    }

    /** @param phase the tick a continuous emitter counts its frequency from */
    public static void emit(SeededParticleSet set, ParticleEffectsSettings settings, String instanceId, Form form, int tick, int phase,
        List<Vector3d> places, boolean atBones, boolean burstNow, Consumer<Particle> born)
    {
        ParticleOptions effect = resolve(settings);

        if (effect == null || settings.burst() && !burstNow)
        {
            return;
        }

        ParticleEffectsSpecs.Emitter emitter = ParticleEffectsSpecs.of(settings, instanceId, form.hitboxWidth.get(), form.hitboxHeight.get(), tick, phase, atBones);

        for (int i = 0; i < places.size(); i++)
        {
            Vector3d place = places.get(i);

            for (ParticleEmission.Spawn spawn : ParticleEmission.spawns(emitter.spec().withSeed(ParticleSeeds.scramble(emitter.spec().seed() + i)), tick))
            {
                Particle particle = set.spawn(effect, spawn, place.x + emitter.x(), place.y + emitter.y(), place.z + emitter.z());

                if (particle != null)
                {
                    born.accept(particle);
                }
            }
        }
    }
}
