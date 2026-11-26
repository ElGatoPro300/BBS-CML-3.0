package mchorse.bbs_mod.forms.renderers.emission;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

/**
 * The emission of what a framebuffer form holds, under a shader pack (see docs/architecture/framebuffer-pbr-blueprint.md, FP1m). The buffer of the form is filled once with two color
 * attachments: the program of the model writes the second one (the color of the albedo and, as alpha, the strength of the emission), and the quad is drawn once more over the first draw with
 * that attachment, added, with the emission boost of the pack, so only what emits blooms.
 *
 * <p>Only the program of the model writes the second attachment. Any other program leaves an output it does not write undefined, so the mask of that attachment is closed except around each
 * draw of the model program ({@link #onProgram} opens it, {@link #afterDraw} closes it), and every form that draws with something else leaves it clean. Render thread only.</p>
 */
public final class FramebufferEmission
{
    private static boolean active;

    private FramebufferEmission()
    {}

    /** @return whether the setting lets framebuffer forms bloom the emission of what they hold */
    public static boolean enabled()
    {
        return BBSSettings.framebufferEmission == null || BBSSettings.framebufferEmission.get();
    }

    /**
     * The strength every model writes, until the emission of the {@code _s} textures is read (the next phase of the blueprint): 0 (nothing glows, and the attachment is not even used) unless a
     * test value is given with {@code -Dbbs.fbemission.strength=0.8}.
     */
    public static float strength()
    {
        return Math.max(0F, Math.min(1F, Float.parseFloat(System.getProperty("bbs.fbemission.strength", "0"))));
    }

    /** @return whether a framebuffer form drawn now is to write and show emission: the setting is on, a shader pack draws the world and there is a strength to write */
    public static boolean wants(FormRenderingContext context)
    {
        return enabled() && strength() > 0F && !context.isPicking() && !context.ui && VanillaFormColorPass.usesPack() && !BBSRendering.isIrisShadowPass();
    }

    /**
     * Gives the buffer its second attachment (once) and draws to both during the fill. The second one is cleared with the first by the scope of the fill and then closed (see
     * {@link #afterDraw}): call that first thing in the fill.
     */
    public static void begin(Framebuffer framebuffer)
    {
        Texture main = framebuffer.getMainTexture();

        if (framebuffer.textures.size() < 2)
        {
            Texture texture = new Texture();

            texture.setSize(main.width, main.height);
            texture.setFilter(GL11.GL_NEAREST);
            texture.setWrap(GL13.GL_CLAMP_TO_EDGE);
            texture.setParameter(GL30.GL_TEXTURE_MAX_LEVEL, 0);

            int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

            framebuffer.attach(texture, GL30.GL_COLOR_ATTACHMENT1);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        }

        setDrawBuffers(framebuffer, GL30.GL_COLOR_ATTACHMENT0, GL30.GL_COLOR_ATTACHMENT1);
        setStrength(strength());

        active = true;
    }

    /** Called after the fill: one attachment again and the second one open, as any other draw to the buffer expects. */
    public static void end(Framebuffer framebuffer)
    {
        active = false;

        setDrawBuffers(framebuffer, GL30.GL_COLOR_ATTACHMENT0);
        GL30.glColorMaski(1, true, true, true, true);
        setStrength(0F);
    }

    /** @return the attachment the model program wrote, or {@code null} when the buffer has none */
    public static Texture texture(Framebuffer framebuffer)
    {
        return framebuffer.textures.size() > 1 ? framebuffer.textures.get(1) : null;
    }

    /** Called before a program draws while the fill runs: only the program of the model may write the second attachment. */
    public static void onProgram(ShaderProgram shader)
    {
        if (active)
        {
            boolean writes = shader == BBSShaders.getModel();

            GL30.glColorMaski(1, writes, writes, writes, writes);
        }
    }

    /** Called after each draw of the model program (and at the start of the fill): the second attachment is closed again, so what draws next with another program cannot leave garbage in it. */
    public static void afterDraw()
    {
        if (active)
        {
            GL30.glColorMaski(1, false, false, false, false);
        }
    }

    private static void setStrength(float value)
    {
        ShaderProgram model = BBSShaders.getModel();
        GlUniform uniform = model == null ? null : model.getUniform("EmissionStrength");

        if (uniform != null)
        {
            uniform.set(value);
        }
    }

    /** Sets the draw buffers of the buffer, leaving the bindings of the draw and the read framebuffer as they were (the scope of the fill records them right after). */
    private static void setDrawBuffers(Framebuffer framebuffer, int... attachments)
    {
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

        framebuffer.bind();
        framebuffer.attachments(attachments);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
    }
}
