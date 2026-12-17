package mchorse.bbs_mod.forms.renderers.particleeffects;

import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.color.render.VanillaParticleColor;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsTable;

import net.minecraft.client.particle.Particle;
import net.minecraft.util.math.Box;

import org.joml.Vector3d;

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
    private final VanillaParticleColor color = new VanillaParticleColor();
    private final Map<Particle, VanillaParticleColor.Snapshot> frozen = new IdentityHashMap<>();
    private final Vector3d feet = new Vector3d();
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

        this.feet.set(feet);
        this.freeze = entry.freeze();
        this.active = this.color.set(VanillaFormColorPass.wholePlanOf(form).forElement(entry.layers().included()),
            new ColorBounds(-half, 0D, -half, half, Math.max(0D, form.hitboxHeight.get()), half));
    }

    /** A particle was made: with the freeze on it keeps what the plan gives it now. */
    public void born(Particle particle)
    {
        if (this.active && this.freeze)
        {
            this.frozen.put(particle, this.take(particle));
        }
    }

    /** Sets the colour of every particle for the draw. */
    public void paint(List<Particle> particles)
    {
        this.frozen.keySet().removeIf((particle) -> !particle.isAlive());

        for (Particle particle : particles)
        {
            ManagedVanillaParticle managed = (ManagedVanillaParticle) particle;

            if (!this.active)
            {
                VanillaParticleColor.paint(managed, null);
            }
            else if (this.freeze)
            {
                VanillaParticleColor.paint(managed, this.frozen.computeIfAbsent(particle, this::take));
            }
            else
            {
                VanillaParticleColor.paint(managed, this.take(particle));
            }
        }
    }

    public void clear()
    {
        this.frozen.clear();
    }

    private VanillaParticleColor.Snapshot take(Particle particle)
    {
        Box box = particle.getBoundingBox();
        double x = (box.minX + box.maxX) / 2D;
        double y = (box.minY + box.maxY) / 2D;
        double z = (box.minZ + box.maxZ) / 2D;

        return this.color.snapshot(x - this.feet.x, y - this.feet.y, z - this.feet.z, x, y, z);
    }
}
