package mchorse.bbs_mod.particles.emitter;

import org.joml.Matrix3f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a Step Interpolation keeps of a particle effect between two steps. The simulation never stops (the particles are born, age and
 * die on their real ticks); only what is drawn is held: at every step the state of the live particles is copied, and until the next
 * step the emitter draws the copies instead of the live state, at the partial tick of that moment. A particle born after the step
 * joins the held list at the next one, and one that died in between is still drawn until then.
 *
 * <p>A draw swaps the held state into each particle ({@link #enter}) and puts the live one back ({@link #exit}), so nothing else
 * in the emitter has to know. The arrays keep their capacity, so a refresh does not allocate once warm (apart from the local
 * variables map of a particle that has one).</p>
 */
public final class ParticleStepHold
{
    private static final int DOUBLES = 6;
    private static final int FLOATS = 17;

    private final List<Particle> particles = new ArrayList<>();

    private ParticleEmitter emitter;
    private float key = Float.NaN;
    private float transition;
    private int emitterAge;

    private double[] doubles = new double[DOUBLES * 64];
    private float[] floats = new float[FLOATS * 64];
    private int[] ages = new int[64];
    private Map<String, Double>[] locals = newLocals(64);

    /* The live state of the particle that is being drawn, to put back */
    private final Vector3d livePosition = new Vector3d();
    private final Vector3d livePrevPosition = new Vector3d();
    private final Vector3f liveSpeed = new Vector3f();
    private final Vector3f liveFacing = new Vector3f();
    private final Matrix3f liveMatrix = new Matrix3f();
    private float liveRotation;
    private float livePrevRotation;
    private int liveAge;
    private Map<String, Double> liveLocals;

    @SuppressWarnings("unchecked")
    private static Map<String, Double>[] newLocals(int size)
    {
        return (Map<String, Double>[]) new Map[size];
    }

    /** Forgets what was held, so the next {@link #update} takes a new copy. */
    public void clear()
    {
        this.emitter = null;
        this.key = Float.NaN;
        this.particles.clear();
        Arrays.fill(this.locals, null);
    }

    /**
     * Takes a new copy when the step changed (or the emitter is another one).
     *
     * @param key        the stepped time; a copy is taken whenever it differs from the one of the last update
     * @param transition the partial tick of this frame, kept for the draws until the next step
     */
    public void update(ParticleEmitter emitter, float key, float transition)
    {
        if (this.emitter == emitter && this.key == key)
        {
            return;
        }

        this.emitter = emitter;
        this.key = key;
        this.transition = transition;
        this.emitterAge = emitter.age;
        this.copy(emitter.particles);
    }

    public float transition()
    {
        return this.transition;
    }

    public int emitterAge()
    {
        return this.emitterAge;
    }

    /** @return the particles of the last copy (the ones that were alive at the step) */
    public List<Particle> particles()
    {
        return this.particles;
    }

    private void copy(List<Particle> live)
    {
        int count = live.size();

        this.ensure(count);
        this.particles.clear();
        Arrays.fill(this.locals, null);

        for (int i = 0; i < count; i++)
        {
            Particle particle = live.get(i);
            int d = i * DOUBLES;
            int f = i * FLOATS;

            this.particles.add(particle);

            this.doubles[d] = particle.position.x;
            this.doubles[d + 1] = particle.position.y;
            this.doubles[d + 2] = particle.position.z;
            this.doubles[d + 3] = particle.prevPosition.x;
            this.doubles[d + 4] = particle.prevPosition.y;
            this.doubles[d + 5] = particle.prevPosition.z;

            this.floats[f] = particle.rotation;
            this.floats[f + 1] = particle.prevRotation;
            this.floats[f + 2] = particle.speed.x;
            this.floats[f + 3] = particle.speed.y;
            this.floats[f + 4] = particle.speed.z;
            this.floats[f + 5] = particle.facingDirection.x;
            this.floats[f + 6] = particle.facingDirection.y;
            this.floats[f + 7] = particle.facingDirection.z;
            particle.matrix.get(this.floats, f + 8);

            this.ages[i] = particle.age;
            this.locals[i] = particle.localValues.isEmpty() ? null : new HashMap<>(particle.localValues);
        }
    }

    private void ensure(int count)
    {
        if (count <= this.ages.length)
        {
            return;
        }

        int size = Math.max(count, this.ages.length * 2);

        this.doubles = Arrays.copyOf(this.doubles, size * DOUBLES);
        this.floats = Arrays.copyOf(this.floats, size * FLOATS);
        this.ages = Arrays.copyOf(this.ages, size);
        this.locals = Arrays.copyOf(this.locals, size);
    }

    /** Puts the held state of the particle at {@code index} of {@link #particles()} into it, keeping the live one. */
    public void enter(int index)
    {
        Particle particle = this.particles.get(index);
        int d = index * DOUBLES;
        int f = index * FLOATS;

        this.livePosition.set(particle.position);
        this.livePrevPosition.set(particle.prevPosition);
        this.liveSpeed.set(particle.speed);
        this.liveFacing.set(particle.facingDirection);
        this.liveMatrix.set(particle.matrix);
        this.liveRotation = particle.rotation;
        this.livePrevRotation = particle.prevRotation;
        this.liveAge = particle.age;
        this.liveLocals = particle.localValues;

        particle.position.set(this.doubles[d], this.doubles[d + 1], this.doubles[d + 2]);
        particle.prevPosition.set(this.doubles[d + 3], this.doubles[d + 4], this.doubles[d + 5]);
        particle.rotation = this.floats[f];
        particle.prevRotation = this.floats[f + 1];
        particle.speed.set(this.floats[f + 2], this.floats[f + 3], this.floats[f + 4]);
        particle.facingDirection.set(this.floats[f + 5], this.floats[f + 6], this.floats[f + 7]);
        particle.matrix.set(
            this.floats[f + 8], this.floats[f + 9], this.floats[f + 10],
            this.floats[f + 11], this.floats[f + 12], this.floats[f + 13],
            this.floats[f + 14], this.floats[f + 15], this.floats[f + 16]
        );
        particle.age = this.ages[index];

        if (this.locals[index] != null)
        {
            particle.localValues = this.locals[index];
        }
    }

    /** Puts the live state back into the particle that {@link #enter} changed. */
    public void exit(int index)
    {
        Particle particle = this.particles.get(index);

        particle.position.set(this.livePosition);
        particle.prevPosition.set(this.livePrevPosition);
        particle.speed.set(this.liveSpeed);
        particle.facingDirection.set(this.liveFacing);
        particle.matrix.set(this.liveMatrix);
        particle.rotation = this.liveRotation;
        particle.prevRotation = this.livePrevRotation;
        particle.age = this.liveAge;
        particle.localValues = this.liveLocals;
    }
}
