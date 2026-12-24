package mchorse.bbs_mod.effects.color.render;

import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * Gives a program of a shader pack the silhouette of the body for a draw, so it leaves out the fragments that the body covers (the program was patched to
 * read {@code bbsBodyMask} by the screen coordinate when {@code bbsUseMask} is on, see
 * {@link mchorse.bbs_mod.effects.color.render.iris.ColorMaskShaderTransformer}). The mask goes in a texture unit the pack does not use, and everything the
 * scope changes is put back when it closes. A program that was not patched has no such uniform and the scope does nothing. The modes are the
 * ones of {@code bbs_body_mask.glsl}, the cut of the programs of the mod.
 */
public final class PackBodyMask implements AutoCloseable
{
    /** What a patched fragment shader declares, and the condition under which it leaves a fragment out. A pack drops what has little opacity, so a partial opacity leaves out a share of the pixels.
     * The patch goes in after Iris rewrites {@code gl_FragCoord} to the classic depth for the pack, so the depth it reads is the one of the engine (see {@link mchorse.bbs_mod.graphics.DepthConvention}). */
    public static final String DECLARATIONS = "uniform sampler2D bbsBodyMask;\nuniform int bbsUseMask;\nuniform float bbsMaskedOpacity;\n"
        + "bool bbsBodyCuts()\n{\nif (bbsUseMask == 0) { return false; }\n"
        + "vec4 body = texelFetch(bbsBodyMask, ivec2(gl_FragCoord.xy), 0);\n"
        + "if (bbsUseMask == 2 ? body.r <= 0.0 : body.a <= 0.01) { return false; }\n"
        + "if (bbsUseMask == 2 && gl_FragCoord.z < body.r) { return true; }\n"
        + "return fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) >= bbsMaskedOpacity;\n}\n";
    public static final String CUT = "if (bbsBodyCuts()) { discard; }";

    private final int program;
    private final int useLocation;
    private final int samplerLocation;
    private final int opacityLocation;
    private final int unit;
    private final int previousActive;
    private final int previousBinding;
    private final int previousSampler;

    /** @return whether the program reads the silhouette of the body */
    public static boolean supports(GlProgram shader)
    {
        return shader != null && GL20.glGetUniformLocation(shader.getProgramId(), "bbsUseMask") >= 0 && GL20.glGetUniformLocation(shader.getProgramId(), "bbsBodyMask") >= 0;
    }

    /** The texture unit of the mask: one of the last, which the units a pack hands out one after another do not reach. */
    private static int unit(int below)
    {
        return Math.max(1, Math.min(GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS), 32) - 1 - below);
    }

    public PackBodyMask(GlProgram shader, int texture)
    {
        this(shader, texture, 0);
    }

    /**
     * @param below how many units under the last one the mask goes: the glint program of a pack has the mask by alpha ({@code GlintAlphaMask}) in the last one, so the silhouette goes in the one
     *              before
     */
    public PackBodyMask(GlProgram shader, int texture, int below)
    {
        this(shader, texture, below, 1, 0F);
    }

    /**
     * @param mode    1 for the silhouette, 2 for the depth of the body (the texture is then the one of the depth)
     * @param opacity how much of what is over the body is drawn
     */
    public PackBodyMask(GlProgram shader, int texture, int below, int mode, float opacity)
    {
        this.program = shader.getProgramId();
        this.useLocation = GL20.glGetUniformLocation(this.program, "bbsUseMask");
        this.samplerLocation = GL20.glGetUniformLocation(this.program, "bbsBodyMask");
        this.opacityLocation = GL20.glGetUniformLocation(this.program, "bbsMaskedOpacity");
        this.unit = unit(below);
        this.previousActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        GL13.glActiveTexture(GL13.GL_TEXTURE0 + this.unit);

        this.previousBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        this.previousSampler = this.samplerLocation < 0 ? 0 : GL20.glGetUniformi(this.program, this.samplerLocation);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL13.glActiveTexture(this.previousActive);
        this.set(this.unit, mode, opacity);
    }

    private void set(int sampler, int use, float opacity)
    {
        if (this.useLocation < 0 || this.samplerLocation < 0)
        {
            return;
        }

        int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(this.program);
            GL20.glUniform1i(this.samplerLocation, sampler);
            GL20.glUniform1i(this.useLocation, use);
            GL20.glUniform1f(this.opacityLocation, opacity);
        }
        finally
        {
            GL20.glUseProgram(current);
        }
    }

    @Override
    public void close()
    {
        this.set(this.previousSampler, 0, 0F);
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + this.unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.previousBinding);
        GL13.glActiveTexture(this.previousActive);
    }
}
