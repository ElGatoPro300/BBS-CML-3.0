package mchorse.bbs_mod.particles.emitter;

import net.minecraft.client.renderer.CompiledShaderProgram;

import java.util.function.Supplier;

/**
 * A change of the colour of a particle that the form that owns the emitter asks for (the colour modifiers), applied to
 * {@code r, g, b, a} after the tint of the effect and before the quad is written. The emitter puts the colour of the particle
 * back afterwards, so the change never builds up from one frame to the next.
 *
 * <p>The form can also ask for redraws of the same particles after the draw (a glow, a luminous paint): {@link #overlays()} says how
 * many, {@link #select} makes {@link #apply} give the colours of one of them, and {@link #setState} / {@link #restoreState} put the
 * blend and depth state of that redraw around its draw.</p>
 */
public interface ParticleColorAdjust
{
    /** Called once before the particles of a draw, so what depends on the emitter (its matrix) is worked out once. */
    public void begin(ParticleEmitter emitter);

    /** @param transition the partial tick the particle is drawn at */
    public void apply(Particle particle, float transition);

    /** @return how many redraws follow the draw */
    public int overlays();

    /** @param overlay the redraw whose colours {@link #apply} gives from now on, or -1 for the draw itself */
    public void select(int overlay);

    /** Sets the blend and depth state of the selected redraw; called right before its draw. */
    public void setState();

    /** Puts back what {@link #setState} changed; called right after the draw. */
    public void restoreState();

    /**
     * @param program the program of the draw
     * @return the program the selected redraw is drawn with: the one of the draw, unless the redraw needs another
     */
    public Supplier<CompiledShaderProgram> redrawProgram(Supplier<CompiledShaderProgram> program);
}
