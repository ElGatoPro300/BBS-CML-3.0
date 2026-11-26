package mchorse.bbs_mod.forms.renderers.emission;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * THROWAWAY spike (see docs/architecture/framebuffer-pbr-blueprint.md, the alternative to the emission pass): the framebuffer form is filled ONCE into a buffer with two color attachments, and the
 * program of the model writes the second one (the albedo as color, a fixed strength as alpha), the others being masked out of it. With {@code -Dbbs.mrt.spike=true} and a shader pack every model form
 * inside a framebuffer form should bloom as a whole ({@code -Dbbs.mrt.alpha=0.8} sets the strength); nothing else inside should. Deleted when the spike is closed.
 */
public final class MrtEmissionSpike
{
    private static final Logger LOGGER = LoggerFactory.getLogger("BBS/MrtSpike");
    private static final boolean ENABLED = Boolean.getBoolean("bbs.mrt.spike");

    private static boolean active;
    private static boolean logged;

    private MrtEmissionSpike()
    {}

    public static boolean enabled()
    {
        return ENABLED;
    }

    /** The second attachment is added to the buffer (once) and both are drawn to; the second one is masked until the program of the model asks for it. */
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

        if (!logged)
        {
            logged = true;
            LOGGER.info("MRT fill: the buffer has {} attachments, the framebuffer status is {}", framebuffer.textures.size(), GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE ? "complete" : "INCOMPLETE");
        }

        ShaderProgram model = BBSShaders.getModel();
        GlUniform strength = model == null ? null : model.getUniform("SpikeEmission");

        if (strength != null)
        {
            strength.set(Math.max(0F, Math.min(1F, Float.parseFloat(System.getProperty("bbs.mrt.alpha", "0.8")))));
        }

        active = true;
    }

    /** Called after the fill: back to one attachment and every channel of the second open. */
    public static void end(Framebuffer framebuffer)
    {
        active = false;

        setDrawBuffers(framebuffer, GL30.GL_COLOR_ATTACHMENT0);
        GL30.glColorMaski(1, true, true, true, true);

        ShaderProgram model = BBSShaders.getModel();
        GlUniform strength = model == null ? null : model.getUniform("SpikeEmission");

        if (strength != null)
        {
            strength.set(0F);
        }
    }

    /** Sets the draw buffers of the buffer, leaving the bindings of the draw and the read framebuffer as they were (the fill records them right after). */
    private static void setDrawBuffers(Framebuffer framebuffer, int... attachments)
    {
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

        framebuffer.bind();
        framebuffer.attachments(attachments);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
    }

    public static Texture texture(Framebuffer framebuffer)
    {
        return framebuffer.textures.size() > 1 ? framebuffer.textures.get(1) : null;
    }

    /** Called after each draw of the model program: the second attachment is closed again, so what draws next with another program (vanilla ones, immediate buffers) cannot leave garbage in it. */
    public static void afterDraw()
    {
        if (active)
        {
            GL30.glColorMaski(1, false, false, false, false);
        }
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
}
