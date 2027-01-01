package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.graphics.GpuProgram;

/**
 * The shaders the colour passes draw with, by the vertex format of the geometry: a model and most vanilla layers carry
 * the entity format (normal, overlay), the text layers of vanilla do not and have a variant of each program.
 */
public enum ColorShaders
{
    ENTITY, TEXT;

    /** @return the program of the effects that run in the draw (tint, paint, grade) */
    public GpuProgram base()
    {
        return this == TEXT ? BBSPrograms.getTextModel() : BBSPrograms.getModel();
    }

    /** @return the program of a glow or luminous redraw; the darkening of a negative glow differs only by its blending, which the pass sets */
    public GpuProgram emission(boolean darkening)
    {
        return this == TEXT ? BBSPrograms.getTextEmission() : BBSPrograms.getSurfaceEmission(darkening);
    }

    /** @return the program that writes the radiance of a glow to the halo target */
    public GpuProgram capture()
    {
        return this == TEXT ? BBSPrograms.getTextGlowCapture() : BBSPrograms.getGlowCapture();
    }
}
