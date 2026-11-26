package mchorse.bbs_mod.forms.renderers.emission;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.PbrLinks;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

/**
 * The emission pass of a framebuffer form under a shader pack: what its parts draw is redrawn into a buffer of its own where each texel carries its color and, as alpha, the emission of the
 * {@code _s} texture of the part (the alpha of the LabPBR format), and the quad is drawn once more over the first draw, added, with the emission boost of the pack, so only those texels bloom
 * (see docs/architecture/framebuffer-pbr-blueprint.md, FP1). While the pass runs, the model forms draw only their body with the program of the model of BBS in its emission mode, and every
 * other form draws nothing. Render thread only.
 */
public final class FramebufferEmission
{
    /** The texture slot the {@code _s} texture of the texture being bound goes to (the {@code Sampler4} of the model program). */
    private static final int SLOT = 4;
    /** How long a texture that has no {@code _s} is believed, so a texture that loads later is found. */
    private static final long NEGATIVE_MS = 1000L;
    /** How long a form whose parts have no emission leaves the pass alone before looking again. */
    private static final long PROBE_MS = 2000L;

    private static final Map<Link, Entry> SPECULARS = new HashMap<>();

    private static int active;
    private static boolean found;

    private FramebufferEmission()
    {}

    /** @return whether the setting lets framebuffer forms bloom the emission of what they hold */
    public static boolean enabled()
    {
        return BBSSettings.framebufferEmission == null || BBSSettings.framebufferEmission.get();
    }

    /** @return whether the emission pass is drawing: the forms draw only what carries emission */
    public static boolean active()
    {
        return active > 0;
    }

    /** @return whether the last pass met a texture with an {@code _s}: when none did the pass drew nothing and its buffer is not worth drawing */
    public static boolean found()
    {
        return found;
    }

    /** @return the time before which a form whose last pass found no emission is not probed again */
    public static long nextProbe()
    {
        return System.currentTimeMillis() + PROBE_MS;
    }

    /** Notes that the pass drew emission that does not come from a {@code _s} (a luminous paint, a glow, a luminous outline), so its buffer is worth drawing. */
    public static void markFound()
    {
        found = true;
    }

    /** The way the program of the model writes while the pass runs: 1 the emission of the {@code _s}, 2 a flat color (luminous paint and outline), 3 the albedo times a tint (glow). */
    public static void mode(int mode)
    {
        ShaderProgram model = BBSShaders.getModel();
        GlUniform uniform = model == null ? null : model.getUniform("EmissionMode");

        if (uniform != null)
        {
            uniform.set(mode);
        }
    }

    /** Runs a draw as the emission pass: the program of the model writes the emission of its texture instead of its color. */
    public static void run(Runnable draw)
    {
        ShaderProgram model = BBSShaders.getModel();
        GlUniform mode = model == null ? null : model.getUniform("EmissionMode");

        found = false;
        active += 1;

        if (mode != null)
        {
            mode.set(1);
        }

        try
        {
            draw.run();
        }
        finally
        {
            active -= 1;

            if (mode != null)
            {
                mode.set(0);
            }

            RenderSystem.setShaderTexture(SLOT, 0);
        }
    }

    /**
     * Called when a texture is bound by its link to the first slot during the pass: the {@code _s} of it goes to the slot of the emission (nothing when it has none).
     *
     * @return whether the texture has an {@code _s}
     */
    public static boolean bind(Link link)
    {
        Texture specular = specularOf(link);

        if (specular != null)
        {
            found = true;
        }

        RenderSystem.setShaderTexture(SLOT, specular == null ? 0 : specular.id);

        return specular != null;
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

    /** Forgets what was found (a reload of the textures). */
    public static void clear()
    {
        SPECULARS.clear();
    }

    private record Entry(Texture texture, long time)
    {}
}
