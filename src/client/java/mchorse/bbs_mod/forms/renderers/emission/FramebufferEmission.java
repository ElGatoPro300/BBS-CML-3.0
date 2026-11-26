package mchorse.bbs_mod.forms.renderers.emission;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.iris.IrisUtils;
import mchorse.bbs_mod.utils.resources.PbrLinks;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL40;

import java.util.HashMap;
import java.util.Map;

/**
 * The emission of what a framebuffer form holds, under a shader pack (see docs/architecture/framebuffer-pbr-blueprint.md, FP1m). The buffer of the form is filled once with two color
 * attachments: the program of the model writes the second one (the color of the albedo times the emission of its {@code _s} texture, the alpha of the LabPBR format, and that emission as alpha; the program of a luminous paint or a glow adds its own), and the quad is drawn once more over the first draw with
 * that attachment, added, with the emission boost of the pack, so only what emits blooms.
 *
 * <p>Only the program of the model and the one of the luminous paints and glows write the second attachment. Any other program leaves an output it does not write undefined, so the mask of that attachment is closed except around each
 * draw of the model program ({@link #onProgram} opens it, {@link #afterDraw} closes it), and every form that draws with something else leaves it clean. Render thread only.</p>
 */
public final class FramebufferEmission
{
    /** The texture slot the specular texture goes to (the {@code Sampler4} of the model program). */
    private static final int SLOT = 4;
    /** How long a texture that has no {@code _s} is believed, so a texture that loads later is found. */
    private static final long NEGATIVE_MS = 1000L;
    /** How long a form whose models have no {@code _s} leaves the second attachment alone before looking again. */
    private static final long PROBE_MS = 2000L;

    private static final Map<Link, Entry> SPECULARS = new HashMap<>();
    /** The specular texture of each albedo bound by link during the fill, by GL id: looked up when the model draws, so a group that restores the texture of the form finds its own. */
    private static final Map<Integer, Integer> BY_ALBEDO = new HashMap<>();

    private static boolean active;
    private static boolean found;
    private static boolean alphaProtected;
    private static int fills;

    private FramebufferEmission()
    {}

    /** @return whether the setting lets framebuffer forms bloom the emission of what they hold */
    public static boolean enabled()
    {
        return BBSSettings.framebufferEmission == null || BBSSettings.framebufferEmission.get();
    }

    /** @return whether the last fill met a texture with a specular texture: when none did nothing was written and the second attachment is not worth drawing */
    public static boolean found()
    {
        return found;
    }

    /** @return the time before which a form whose last fill found no specular texture is not tried again */
    public static long nextProbe()
    {
        return System.currentTimeMillis() + PROBE_MS;
    }

    /** @return whether a framebuffer form is being filled with its second attachment */
    public static boolean filling()
    {
        return active;
    }

    /** Called when a model binds a texture by its link during the fill: the specular texture of it (if it has one) is looked up for the draws that follow. */
    public static void note(Link link, Texture albedo)
    {
        Texture specular = specularOf(link);

        if (specular == null)
        {
            BY_ALBEDO.remove(albedo.id);
        }
        else
        {
            BY_ALBEDO.put(albedo.id, specular.id);
            found = true;
        }
    }

    private static Texture specularOf(Link link)
    {
        if (link == null)
        {
            return null;
        }

        long now = System.currentTimeMillis();
        Entry entry = SPECULARS.get(link);

        if (entry != null && (entry.texture != null || now - entry.time < NEGATIVE_MS))
        {
            return entry.texture;
        }

        Texture texture = BBSModClient.getTextures().getTexture(PbrLinks.suffixed(link, PbrLinks.SPECULAR), GL11.GL_NEAREST, true);

        if (texture == BBSModClient.getTextures().getError())
        {
            texture = null;
        }

        SPECULARS.put(link, new Entry(texture, now));

        return texture;
    }

    private record Entry(Texture texture, long time)
    {}

    /** @return whether a framebuffer form drawn now may write and show emission: the setting is on and a shader pack draws the world */
    public static boolean wants(FormRenderingContext context)
    {
        return enabled() && !context.isPicking() && !context.ui && VanillaFormColorPass.usesPack() && !BBSRendering.isIrisShadowPass();
    }

    /**
     * Gives the buffer its second attachment (once) and draws to both during the fill. The second one is cleared with the first by the scope of the fill and then closed (see
     * {@link #afterDraw}): call that first thing in the fill.
     */
    public static void begin(Framebuffer framebuffer)
    {
        Texture main = framebuffer.getMainTexture();

        if (framebuffer.textures.size() < 3)
        {
            int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

            while (framebuffer.textures.size() < 3)
            {
                Texture texture = new Texture();

                texture.setSize(main.width, main.height);
                texture.setFilter(GL11.GL_NEAREST);
                texture.setWrap(GL13.GL_CLAMP_TO_EDGE);
                texture.setParameter(GL30.GL_TEXTURE_MAX_LEVEL, 0);

                framebuffer.attach(texture, GL30.GL_COLOR_ATTACHMENT0 + framebuffer.textures.size());
            }

            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);

            /* The pack reads the roughness and the reflectance of the quad from the third attachment (see FramebufferSpecularTexture) */
            IrisUtils.trackFramebufferSpecular(main.id, framebuffer.textures.get(2).id);
        }

        setDrawBuffers(framebuffer, GL30.GL_COLOR_ATTACHMENT0, GL30.GL_COLOR_ATTACHMENT1, GL30.GL_COLOR_ATTACHMENT2);
        setStrength(1F);
        BY_ALBEDO.clear();
        RenderSystem.setShaderTexture(SLOT, 0);

        found = false;
        active = true;
    }

    /** Called after the fill: one attachment again and the second one open, as any other draw to the buffer expects. */
    public static void end(Framebuffer framebuffer)
    {
        active = false;

        setDrawBuffers(framebuffer, GL30.GL_COLOR_ATTACHMENT0);
        GL30.glColorMaski(1, true, true, true, true);
        GL30.glColorMaski(2, true, true, true, true);
        setStrength(0F);
        RenderSystem.setShaderTexture(SLOT, 0);
    }

    /** @return the attachment the model program wrote, or {@code null} when the buffer has none */
    public static Texture texture(Framebuffer framebuffer)
    {
        return framebuffer.textures.size() > 1 ? framebuffer.textures.get(1) : null;
    }

    /** Called before a program draws while the fill runs: only the program of the model may write the second attachment. */
    public static void onProgram(ShaderProgram shader)
    {
        /* A color effect (a glow, a luminous paint, the darkening of a negative glow) changes the color of the form, never its coverage: the alpha of the buffer is the transparency of the quad and a
         * blend of the effect (the factors it sets on the way to its program) must not lower it. Whether or not the second attachment is used */
        if (fills > 0)
        {
            protectAlpha(shader == BBSShaders.getSurfaceEmission(false) || shader == BBSShaders.getSurfaceEmission(true));
        }

        if (active)
        {
            boolean body = shader == BBSShaders.getModel();
            boolean effect = shader == BBSShaders.getSurfaceEmission(false);
            boolean writes = body || effect;

            /* The specular texture of the albedo that is bound now, or none (which writes no emission) */
            Integer specular = BY_ALBEDO.get(RenderSystem.getShaderTexture(0));

            RenderSystem.setShaderTexture(SLOT, specular == null ? 0 : specular);

            GL30.glColorMaski(1, writes, writes, writes, writes);
            GL30.glColorMaski(2, body, body, body, body);

            if (body)
            {
                /* The specular channels are data: the body replaces what is there, with no blend */
                GL30.glDisablei(GL11.GL_BLEND, 2);
            }

            if (writes)
            {
                blend(body);
            }

            /* A luminous paint or a glow is emission with no specular texture: the form has something to show */
            if (effect)
            {
                found = true;
            }
        }
    }

    /**
     * The blend of the second attachment alone (where the card has it, OpenGL 4): the body replaces what is there (the depth keeps the nearest), and a luminous paint or a glow goes over it with the
     * over operator of premultiplied colors, so the emission of the effect and the one of the {@code _s} compose like the colors do.
     */
    private static void blend(boolean body)
    {
        if (!GL.getCapabilities().OpenGL40)
        {
            return;
        }

        if (body)
        {
            GL40.glDisablei(GL11.GL_BLEND, 1);
        }
        else
        {
            GL40.glEnablei(GL11.GL_BLEND, 1);
            GL40.glBlendFuncSeparatei(1, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
    }

    /** Called after each draw of the model program (and at the start of the fill): the second attachment is closed again, so what draws next with another program cannot leave garbage in it. */
    public static void afterDraw()
    {
        if (fills > 0)
        {
            protectAlpha(false);
        }

        if (active)
        {
            GL30.glColorMaski(1, false, false, false, false);
            GL30.glColorMaski(2, false, false, false, false);
        }
    }

    /** Says whether the specular attachment of the buffer holds what the fill just wrote, for the pack to read it (or the default specular texture when it does not). */
    public static void publish(Framebuffer framebuffer, boolean valid)
    {
        if (framebuffer.textures.size() > 0)
        {
            IrisUtils.presentFramebufferSpecular(framebuffer.getMainTexture().id, valid);
        }
    }

    /** A framebuffer form starts filling its buffer (with the second attachment or not): the color effects drawn until {@link #exitFill} keep the alpha of the buffer. */
    public static void enterFill()
    {
        fills += 1;
    }

    public static void exitFill()
    {
        fills = Math.max(0, fills - 1);

        if (fills == 0)
        {
            protectAlpha(false);
        }
    }

    /** Closes (or opens again) the alpha channel of the first attachment; only touched when a color effect draws, so what other passes set for the color mask stays. */
    private static void protectAlpha(boolean protect)
    {
        if (protect != alphaProtected)
        {
            alphaProtected = protect;

            GL30.glColorMaski(0, true, true, true, !protect);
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
