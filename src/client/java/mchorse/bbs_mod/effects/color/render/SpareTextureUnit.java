package mchorse.bbs_mod.effects.color.render;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL33;

/**
 * A texture of ours in a unit that a shader pack does not use: one of the last, which the units a pack hands out one after another do not reach. What was in it is put back when it closes.
 */
public final class SpareTextureUnit implements AutoCloseable
{
    /** How many there are; the graphics card is asked once. */
    private static int units;

    private final int unit;
    private final int previousBinding;
    private final int previousSampler;

    /** @param below how many units under the last one it goes */
    public SpareTextureUnit(int texture, int below)
    {
        if (units == 0)
        {
            units = Math.min(GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS), 32);
        }

        this.unit = Math.max(1, units - 1 - below);

        int previousActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        GL13.glActiveTexture(GL13.GL_TEXTURE0 + this.unit);
        this.previousBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        this.previousSampler = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        /* A sampler of the game goes before what the texture says of itself */
        GL33.glBindSampler(this.unit, 0);
        GL13.glActiveTexture(previousActive);
    }

    /** @return what a sampler has to be set to for reading it */
    public int unit()
    {
        return this.unit;
    }

    @Override
    public void close()
    {
        int previousActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        GL13.glActiveTexture(GL13.GL_TEXTURE0 + this.unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.previousBinding);
        GL33.glBindSampler(this.unit, this.previousSampler);
        GL13.glActiveTexture(previousActive);
    }
}
