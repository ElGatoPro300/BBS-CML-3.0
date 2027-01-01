package mchorse.bbs_mod.forms.renderers.particleeffects;

import mchorse.bbs_mod.effects.color.render.ParticleAgeRamp;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.color.render.VanillaParticleColor;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.particleeffects.AgeGradient;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsTable;

import net.minecraft.client.particle.Particle;
import net.minecraft.world.phys.AABB;

import org.joml.Vector3d;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The colour of the particles of one emitter: what the colour modifiers of their render layers do to each one. With the freeze at
 * birth on, a particle keeps the parameters and the mask weight it was born with; with it off, every frame gives it new ones. One
 * instance per emitter; {@link #prepare} once a frame, {@link #born} for each new particle and {@link #paint} before the draw.
 */
public final class ParticleEffectsColoring
{
    /** More ages than this in one frame is a cost worth saying once. */
    private static final int MANY_AGES = 256;
    private static final Logger LOGGER = LoggerFactory.getLogger(ParticleEffectsColoring.class);

    private final VanillaParticleColor color = new VanillaParticleColor();
    private final Map<Particle, VanillaParticleColor.Snapshot> frozen = new IdentityHashMap<>();
    /** The colour of each age of this frame, when rules make the plan depend on it. */
    private final Map<Integer, VanillaParticleColor> ages = new HashMap<>();
    private final Vector3d feet = new Vector3d();
    private Form form;
    private ParticleEffectsTable.Entry entry;
    private ColorBounds bounds = ColorBounds.UNIT;
    private boolean ramp;
    private AgeGradient gradient;
    private final float[] tint = new float[4];
    private boolean warned;
    private boolean active;
    private boolean freeze;

    /**
     * Reads the plan the colour modifiers give the render layers of the emitter, for this frame.
     *
     * @param feet where the foot of the form is, which a mask in the Form space is measured from
     */
    public void prepare(Form form, ParticleEffectsTable.Entry entry, Vector3d feet)
    {
        double half = Math.max(0D, form.hitboxWidth.get()) / 2D;

        this.form = form;
        this.entry = entry;
        this.feet.set(feet);
        this.freeze = entry.freeze();
        this.gradient = entry.gradient();
        this.bounds = new ColorBounds(-half, 0D, -half, half, Math.max(0D, form.hitboxHeight.get()), half);
        this.ages.clear();
        this.active = this.color.set(VanillaFormColorPass.wholePlanOf(form).forElement(entry.layers().included()), this.bounds);

        /* With rules in force the plan can depend on the age, so each age is evaluated; with none every age has the plan of the frame */
        this.ramp = ParticleAgeRamp.applies(form);
        this.active |= this.ramp;
    }

    /** A particle was made: with the freeze on it keeps what the plan gives it now. */
    public void born(Particle particle)
    {
        if (this.active && this.freeze)
        {
            this.frozen.put(particle, this.take(particle, this.colorOf(0)));
        }
    }

    /** Sets the colour of every particle for the draw. */
    public void paint(List<Particle> particles)
    {
        this.frozen.keySet().removeIf((particle) -> !particle.isAlive());

        for (Particle particle : particles)
        {
            ManagedVanillaParticle managed = (ManagedVanillaParticle) particle;

            int age = managed.bbs$getAge();
            float[] tint = this.tintOf(particle, age);

            VanillaParticleColor.paint(managed, this.active ? this.snapshotOf(particle, age) : null, tint);
        }
    }

    /** What the gradient by age makes of the colour of a particle: the part of its life it has lived, {@code null} with no gradient. */
    private float[] tintOf(Particle particle, int age)
    {
        if (this.gradient == null)
        {
            return null;
        }

        this.gradient.colorAt((float) age / Math.max(1, particle.getLifetime()), this.tint);

        return this.tint;
    }

    public void clear()
    {
        this.frozen.clear();
    }

    /**
     * What colours a particle of this age: with the freeze on the weights it was born with, put in the effects of its age; with it off
     * the ones of now.
     */
    private VanillaParticleColor.Snapshot snapshotOf(Particle particle, int age)
    {
        VanillaParticleColor color = this.colorOf(age);

        if (!this.freeze)
        {
            return this.take(particle, color);
        }

        VanillaParticleColor.Snapshot born = this.frozen.computeIfAbsent(particle, (key) -> this.take(key, this.colorOf(0)));
        VanillaParticleColor.Snapshot kept = color.withWeights(born.weights());

        /* Effects that are not the ones of its birth (a rule made them another number) cannot keep its weights */
        return kept == null ? this.take(particle, color) : kept;
    }

    /** The colour of an age: the one of the frame, or the evaluation of the rules for that age, made once for the frame. */
    private VanillaParticleColor colorOf(int age)
    {
        if (!this.ramp)
        {
            return this.color;
        }

        VanillaParticleColor found = this.ages.get(age);

        if (found == null)
        {
            found = new VanillaParticleColor();
            found.set(ParticleAgeRamp.planAt(this.form, age).forElement(this.entry.layers().included()), this.bounds);
            this.ages.put(age, found);

            if (this.ages.size() > MANY_AGES && !this.warned)
            {
                this.warned = true;
                LOGGER.warn("The colour of the particles of a modifier is worked out for {} ages every frame: its rules make the plan depend on the age", this.ages.size());
            }
        }

        return found;
    }

    private VanillaParticleColor.Snapshot take(Particle particle, VanillaParticleColor color)
    {
        AABB box = particle.getBoundingBox();
        double x = (box.minX + box.maxX) / 2D;
        double y = (box.minY + box.maxY) / 2D;
        double z = (box.minZ + box.maxZ) / 2D;

        return color.snapshot(x - this.feet.x, y - this.feet.y, z - this.feet.z, x, y, z);
    }
}
