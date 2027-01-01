package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.renderer.CompiledShaderProgram;

/**
 * The shaders the colour passes draw with, by the vertex format of the geometry: a model and most vanilla layers carry
 * the entity format (normal, overlay), the text layers of vanilla do not and have a variant of each program.
 */
public enum ColorShaders
{
    ENTITY, TEXT;

    /** @return the program of the effects that run in the draw (tint, paint, grade) */
    public CompiledShaderProgram base()
    {
        return this == TEXT ? BBSShaders.getTextModel() : BBSShaders.getModel();
    }

    /** @return the program of a glow or luminous redraw; the darkening of a negative glow differs only by its blending, which the pass sets */
    public CompiledShaderProgram emission(boolean darkening)
    {
        return this == TEXT ? BBSShaders.getTextEmission() : BBSShaders.getSurfaceEmission(darkening);
    }

    /** @return the program that writes the radiance of a glow to the halo target */
    public CompiledShaderProgram capture()
    {
        return this == TEXT ? BBSShaders.getTextGlowCapture() : BBSShaders.getGlowCapture();
    }
}
