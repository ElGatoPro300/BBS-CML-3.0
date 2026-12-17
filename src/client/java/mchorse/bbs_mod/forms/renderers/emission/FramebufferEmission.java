package mchorse.bbs_mod.forms.renderers.emission;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.graphics.texture.TextureUploadState;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.modifiers.pbr.PbrFormat;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.iris.IrisUtils;
import mchorse.bbs_mod.utils.iris.PackPbrFormat;
import mchorse.bbs_mod.utils.resources.PbrLinks;

import org.joml.Matrix3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.ARBDrawBuffersBlend;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL40;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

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
    /** The texture slot the normal texture goes to (the {@code Sampler5}). */
    private static final int NORMAL_SLOT = 5;
    /** The attachments of the buffer: color, emission, specular, normal. */
    private static final int ATTACHMENTS = 4;
    /** How long a texture that has no {@code _s} is believed, so a texture that loads later is found. */
    private static final long NEGATIVE_MS = 1000L;
    /** How long a form whose models have no {@code _s} leaves the second attachment alone before looking again. */
    private static final long PROBE_MS = 2000L;
    /** The pull of an outline redraw inside a framebuffer form: negative, a push behind the plane of the forms (the layers it repeats are pushed 2; see {@link #pull}). */
    private static final float FILL_PUSH_UNITS = -1.5F;

    private static final Map<Link, Entry> SPECULARS = new HashMap<>();
    private static final Map<Link, Entry> NORMALS = new HashMap<>();
    /** The specular texture of each albedo bound by link during the fill, by GL id: looked up when the model draws, so a group that restores the texture of the form finds its own. */
    private static final Map<Integer, Integer> BY_ALBEDO = new HashMap<>();
    /** The same for the normal texture. */
    private static final Map<Integer, Integer> NORMAL_BY_ALBEDO = new HashMap<>();

    /** The default normal in the LabPBR format (no change), what the fourth attachment is cleared to. */
    private static final float[] DEFAULT_NORMAL = {0.5F, 0.5F, 1F, 1F};
    private static final Vector4f DEFAULT_NORMAL_VEC = new Vector4f(0.5F, 0.5F, 1F, 1F);
    private static final BlendFunction EMISSION_OVER_BLEND = new BlendFunction(
        BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA,
        BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA
    );
    private static final BlendFunction EMISSION_DARKEN_BLEND = new BlendFunction(
        BlendFactor.ZERO, BlendFactor.ONE_MINUS_SRC_ALPHA,
        BlendFactor.ZERO, BlendFactor.ONE_MINUS_SRC_ALPHA
    );
    private static final BlendFunction EMISSION_CLEAR_BLEND = new BlendFunction(
        BlendFactor.ZERO, BlendFactor.ZERO,
        BlendFactor.ZERO, BlendFactor.ZERO
    );

    private static float coverOpacity = 1F;
    private static boolean emissionOnly;
    private static boolean outlineEmits;
    private static boolean colorClosed;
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

    /**
     * @param units how far the redraw of an outline (its luminous base, its glow) is pulled toward the viewer, as polygon offset units, to lie over the layer it repeats
     * @return the same outside a framebuffer form. Inside one filled with its second attachment, a small push <b>behind</b> the plane (a negative pull), a little less than the one of the layers it
     *         repeats: the flat forms of the buffer lie in one plane, so a redraw at or in front of it is drawn over the forms that were drawn before it and are in front of its own
     */
    public static float pull(float units)
    {
        return active ? FILL_PUSH_UNITS : units;
    }

    /** @return whether a framebuffer form is being filled with its second attachment */
    public static boolean filling()
    {
        return active;
    }

    /** Called when a model binds a texture by its link during the fill: the specular texture of it (if it has one) is looked up for the draws that follow. */
    public static void note(Link link, Texture albedo)
    {
        Texture specular = companionOf(link, PbrLinks.SPECULAR, SPECULARS);
        Texture normal = companionOf(link, PbrLinks.NORMAL, NORMALS);

        if (specular == null)
        {
            BY_ALBEDO.remove(albedo.id);
        }
        else
        {
            BY_ALBEDO.put(albedo.id, specular.id);
            found = true;
        }

        if (normal == null)
        {
            NORMAL_BY_ALBEDO.remove(albedo.id);
        }
        else
        {
            NORMAL_BY_ALBEDO.put(albedo.id, normal.id);
            found = true;
        }
    }

    /**
     * A variant of a texture with the PBR values of a Material modifier, bound by itself (not by its link) while the buffer is filled: its specular is the one Iris keeps for it (made from the values),
     * and its normal the {@code _n} of the texture it was made from, only when that one has it. The normal Iris keeps for a variant with no {@code _n} is a wrapper of the default one, which counts as
     * a normal and would make the model write its geometric normal instead of the flat one of a texture with no {@code _n}.
     */
    public static void claimVariant(int variantId, Link albedo)
    {
        int[] companions = IrisUtils.atlasCompanions(variantId);
        Texture normal = companionOf(albedo, PbrLinks.NORMAL, NORMALS);

        if (companions != null && companions[0] != 0)
        {
            BY_ALBEDO.put(variantId, companions[0]);
            found = true;
        }
        else
        {
            BY_ALBEDO.remove(variantId);
        }

        if (normal != null)
        {
            NORMAL_BY_ALBEDO.put(variantId, normal.id);
            found = true;
        }
        else
        {
            NORMAL_BY_ALBEDO.remove(variantId);
        }
    }

    /**
     * For a draw of the vanilla layers (a block, an item, a structure, a mob) while a framebuffer form is filled: whether the texture bound now has PBR of its own, either found by the mod (the
     * texture of a form) or kept by Iris (an atlas with a specular and a normal atlas of the same layout, or the texture of an entity with its {@code _s} and {@code _n}). When it has, the draw
     * is to be made with the program of the model, which writes the attachments.
     */
    public static boolean claimTexture(int albedoId)
    {
        if (BY_ALBEDO.containsKey(albedoId) || NORMAL_BY_ALBEDO.containsKey(albedoId))
        {
            return true;
        }

        int[] atlas = IrisUtils.atlasCompanions(albedoId);

        if (atlas == null)
        {
            return false;
        }

        if (atlas[0] != 0)
        {
            BY_ALBEDO.put(albedoId, atlas[0]);
        }

        if (atlas[1] != 0)
        {
            NORMAL_BY_ALBEDO.put(albedoId, atlas[1]);
        }

        found = true;

        return true;
    }

    /**
     * The program of the model drawing a mesh that the game made (a block, an item): the vertices carry the normals turned already and the light, so it is lit by the normal as the layers of vanilla
     * are (not flat as when the form is filled with the models).
     */
    public static void prepareMeshProgram(GlProgram model)
    {

        boolean unlit = BBSShaders.hasUniform(model, "Unlit");

        boolean normals = BBSShaders.hasUniform(model, "NormalMat");

        if (unlit)
        {
            BBSShaders.uniform(model, "Unlit", 0F);
        }

        if (normals)
        {
            BBSShaders.uniformMatrix3(model, "NormalMat", new Matrix3f());
        }
    }

    /** Tells the program of the model that the vertices of what it draws carry the shade of their faces already (the blocks of a structure): the lightmap stays, the diffuse is not applied again. */
    public static void setNoDiffuse(GlProgram model, boolean on)
    {

        boolean uniform = BBSShaders.hasUniform(model, "NoDiffuse");

        if (uniform)
        {
            BBSShaders.uniform(model, "NoDiffuse", on ? 1F : 0F);
        }
    }

    private static Texture companionOf(Link link, String suffix, Map<Link, Entry> cache)
    {
        if (link == null)
        {
            return null;
        }

        long now = System.currentTimeMillis();
        Entry entry = cache.get(link);

        if (entry != null && (entry.texture != null || now - entry.time < NEGATIVE_MS))
        {
            return entry.texture;
        }

        Texture texture = BBSModClient.getTextures().getTexture(PbrLinks.suffixed(link, suffix), GL11.GL_NEAREST, true);

        if (texture == BBSModClient.getTextures().getError())
        {
            texture = null;
        }

        cache.put(link, new Entry(texture, now));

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

        if (framebuffer.textures.size() < ATTACHMENTS)
        {
            boolean openGl = GlState.isOpenGl();
            int draw = openGl ? GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) : 0;
            int read = openGl ? GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING) : 0;

            try (TextureUploadState textures = new TextureUploadState())
            {
                while (framebuffer.textures.size() < ATTACHMENTS)
                {
                    Texture texture = new Texture();

                    /* The second attachment holds emission that can be brighter than 1 (a glow of intensity past 1), so it is half-float; the others are data in 8 bits */
                    if (framebuffer.textures.size() == 1)
                    {
                        texture.setFormat(TextureFormat.RGBA_F16);
                    }

                    texture.setSize(main.width, main.height);
                    texture.setFilter(GL11.GL_NEAREST);
                    texture.setWrap(GL13.GL_CLAMP_TO_EDGE);
                    texture.setParameter(GL30.GL_TEXTURE_MAX_LEVEL, 0);

                    framebuffer.attach(texture, GL30.GL_COLOR_ATTACHMENT0 + framebuffer.textures.size());
                }
            }

            if (openGl)
            {
                GlState._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
                GlState._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            }

            /* The pack reads the roughness and the reflectance of the quad from the third attachment and its normal from the fourth (see FramebufferSpecularTexture) */
            IrisUtils.trackFramebufferSpecular(main.id, framebuffer.textures.get(2).id, framebuffer.textures.get(3).id);
        }

        setDrawBuffers(framebuffer, GL30.GL_COLOR_ATTACHMENT0, GL30.GL_COLOR_ATTACHMENT1, GL30.GL_COLOR_ATTACHMENT2, GL30.GL_COLOR_ATTACHMENT3);
        setStrength(1F);
        setSpecularFormat(PackPbrFormat.current() == PbrFormat.SEUS_PBR);
        setNormalFlip();
        BY_ALBEDO.clear();
        NORMAL_BY_ALBEDO.clear();
        ShaderDrawScope.setShaderTexture(SLOT, 0);
        ShaderDrawScope.setShaderTexture(NORMAL_SLOT, 0);

        found = false;
        outlineEmits = false;
        active = true;
    }

    /** Called after the fill: one attachment again and the second one open, as any other draw to the buffer expects. */
    public static void end(Framebuffer framebuffer)
    {
        outlineEmits = false;
        active = false;

        setDrawBuffers(framebuffer, GL30.GL_COLOR_ATTACHMENT0);

        if (GlState.isOpenGl())
        {
            GlState._colorMask(1, 15);
            GlState._colorMask(2, 15);
            GlState._colorMask(3, 15);
        }

        setStrength(0F);
        setSpecularFormat(false);
        ShaderDrawScope.setShaderTexture(SLOT, 0);
        ShaderDrawScope.setShaderTexture(NORMAL_SLOT, 0);
    }

    /** @return the attachment the model program wrote, or {@code null} when the buffer has none */
    public static Texture texture(Framebuffer framebuffer)
    {
        return framebuffer.textures.size() > 1 ? framebuffer.textures.get(1) : null;
    }

    /** Called before a program draws while the fill runs: only the program of the model may write the second attachment. */
    public static void onProgram(GlProgram shader)
    {
        if (!GlState.isOpenGl())
        {
            return;
        }

        /* A color effect (a glow, a luminous paint, the darkening of a negative glow) changes the color of the form, never its coverage: the alpha of the buffer is the transparency of the quad and a
         * blend of the effect (the factors it sets on the way to its program) must not lower it. Whether or not the second attachment is used */
        if (fills > 0)
        {
            /* The program of the outline takes the darkening of a negative glow too (its blend has the source factor 0): that one must not lower the alpha of the buffer either */
            boolean darkening = shader == BBSShaders.getOutlineGeometry() && GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB) == GL11.GL_ZERO;

            protectAlpha(darkening || shader == BBSShaders.getSurfaceEmission(false) || shader == BBSShaders.getSurfaceEmission(true) || shader == BBSShaders.getTextEmission());
        }

        if (active)
        {
            boolean body = shader == BBSShaders.getModel();
            /* The program of the text takes the darkening of a negative glow too, told from a glow by its blend (the factor of the source is 0), and that one emits nothing */
            /* The outline emits only where it paints: a draw of it that writes the depth alone (the first attachment closed) must not write the white of its plain mode as emission */
            boolean effect = shader == BBSShaders.getSurfaceEmission(false) || shader == BBSShaders.getTextEmission() && GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB) != GL11.GL_ZERO
                || shader == BBSShaders.getOutlineGeometry() && outlineEmits && colorOpen();
            /* A negative glow takes light from the emission already written (the buffer is shown with that emission added over it, so a darkening that left it would still glow): the same program,
             * with a blend that keeps what is there times what the darkening leaves */
            boolean darken = shader == BBSShaders.getSurfaceEmission(true) || shader == BBSShaders.getTextEmission() && !effect;
            boolean writes = body || effect || darken;
            /* A draw of another program covers what was drawn before it: where it paints (and the first attachment is open for it) the emission under it is gone, as the model program leaves none where it
             * paints. Otherwise the emission of a form (the luminous outline of a billboard, the _s of a model) would bloom through the forms drawn over it */
            boolean covers = !writes && perBufferBlend() && colorOpen();

            /* The specular texture of the albedo that is bound now, or none (which writes no emission) */
            Integer specular = BY_ALBEDO.get(ShaderDrawScope.getShaderTexture(0));

            Integer normal = NORMAL_BY_ALBEDO.get(ShaderDrawScope.getShaderTexture(0));

            ShaderDrawScope.setShaderTexture(SLOT, specular == null ? 0 : specular);
            ShaderDrawScope.setShaderTexture(NORMAL_SLOT, normal == null ? 0 : normal);

            GlState._colorMask(1, writes || covers ? 15 : 0);
            GlState._colorMask(2, body ? 15 : 0);
            GlState._colorMask(3, body ? 15 : 0);

            if (body)
            {
                /* The specular channels and the normal are data: the body replaces what is there, with no blend */
                GlState._disableBlend(2);
                GlState._disableBlend(3);

        boolean hasNormal = BBSShaders.hasUniform(shader, "HasNormal");

                if (hasNormal)
                {
                    BBSShaders.uniformInt(shader, "HasNormal", normal == null ? 0 : 1);
                }
            }

            if (writes)
            {
                blend(body, darken);
            }
            else if (covers)
            {
                /* The program writes nothing to this attachment: the blend takes the source out of it, so what is left is zero where the draw paints */
                GlState._enableBlend(1);

                if (coverOpacity >= 0.999F)
                {
                    blendFunc(1, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ZERO);
                }
                else
                {
                    /* A translucent draw leaves the emission under it by what it does not cover: the destination times (1 - opacity), through the constant of the blend */
                    GL14.glBlendColor(0F, 0F, 0F, 1F - Math.max(0F, coverOpacity));
                    blendFunc(1, GL11.GL_ZERO, GL14.GL_CONSTANT_ALPHA, GL11.GL_ZERO, GL14.GL_CONSTANT_ALPHA);
                }
            }

            /* The redraw of the luminous base of an outline writes the emission only: it is one flat color, which on the first attachment would paint over the gradient or the rainbow of the layer */
            if (effect && emissionOnly)
            {
                colorClosed = true;
                GlState._colorMask(0, 0);
            }

            /* A luminous paint or a glow is emission with no specular texture: the form has something to show */
            if (effect)
            {
                found = true;
            }
        }
    }

    /** @return whether the blend can be set for one attachment alone: OpenGL 4.0, or the extension that brings it to older contexts (Minecraft asks for a 3.2 one, and most cards give the extension) */
    private static boolean perBufferBlend()
    {
        GLCapabilities capabilities = GL.getCapabilities();

        return capabilities.OpenGL40 || capabilities.GL_ARB_draw_buffers_blend;
    }

    private static void blendFunc(int buffer, int srcRgb, int dstRgb, int srcAlpha, int dstAlpha)
    {
        if (GL.getCapabilities().OpenGL40)
        {
            GL40.glBlendFuncSeparatei(buffer, srcRgb, dstRgb, srcAlpha, dstAlpha);
        }
        else
        {
            ARBDrawBuffersBlend.glBlendFuncSeparateiARB(buffer, srcRgb, dstRgb, srcAlpha, dstAlpha);
        }
    }

    /**
     * The opacity of the next draw of a program that writes nothing to the second attachment: it takes that much of the emission under it away (see {@link #onProgram}). Given back to 1 after each draw
     * ({@link #afterDraw}), so a draw that does not say it is opaque.
     */
    public static void coverOpacity(float opacity)
    {
        coverOpacity = opacity;
    }

    /**
     * Whether the effect draws that follow write the second attachment only (the first one is closed): the luminous base of the layers of an outline, which is a flat color and must not paint over
     * the gradient or the rainbow the layer is drawn with. Always set back to false when the redraw is done.
     */
    public static void outlineEmits(boolean value)
    {
        outlineEmits = value;
    }

    /** The outline of a layer writes its own colors as emission, no flat redraw needed: set by the paint of each layer ({@code OutlineGeometryPaint#apply}), false for the draws of the program that do not paint. */
    public static boolean outlineEmits()
    {
        return outlineEmits;
    }

    /** A draw of the program of the model is about to write emission of its own (the outline of a form with a color effect): the fill has something to show. */
    public static void noteEmission()
    {
        if (active)
        {
            found = true;
        }
    }

    public static void emissionOnly(boolean value)
    {
        emissionOnly = value;
    }

    /** @return whether the first attachment takes color now (a draw that only writes the depth closes it, and covers nothing) */
    private static boolean colorOpen()
    {
        try (MemoryStack stack = MemoryStack.stackPush())
        {
            ByteBuffer mask = stack.malloc(4);

            GL30.glGetBooleani_v(GL11.GL_COLOR_WRITEMASK, 0, mask);

            return mask.get(0) != 0 || mask.get(1) != 0 || mask.get(2) != 0;
        }
    }

    /**
     * The blend of the second attachment alone (where the card has it, OpenGL 4): the body replaces what is there (the depth keeps the nearest), and a luminous paint or a glow goes over it with the
     * over operator of premultiplied colors, so the emission of the effect and the one of the {@code _s} compose like the colors do.
     */
    private static void blend(boolean body, boolean darken)
    {
        if (!perBufferBlend())
        {
            return;
        }

        if (darken)
        {
            GlState._enableBlend(1);
            blendFunc(1, GL11.GL_ZERO, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE_MINUS_SRC_ALPHA);

            return;
        }

        if (body)
        {
            GlState._disableBlend(1);
        }
        else
        {
            GlState._enableBlend(1);
            blendFunc(1, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
    }

    /** Called after each draw of the model program (and at the start of the fill): the second attachment is closed again, so what draws next with another program cannot leave garbage in it. */
    public static void afterDraw()
    {
        coverOpacity = 1F;

        if (colorClosed)
        {
            colorClosed = false;
            GlState._colorMask(0, alphaProtected ? 7 : 15);
        }

        if (fills > 0)
        {
            protectAlpha(false);
        }

        if (active)
        {
            GlState._colorMask(1, 0);
            GlState._colorMask(2, 0);
            GlState._colorMask(3, 0);
        }
    }

    /**
     * First thing in the fill, after the scope cleared the attachments: the normal one goes to the default normal (no change; the clear of the scope leaves it at 0, which would read as a normal
     * leaning to the corner) and every attachment but the first is closed until the model program asks for it.
     */
    public static void startFill()
    {
        if (!GlState.isOpenGl())
        {
            if (active)
            {
                Framebuffer fb = Framebuffer.current();
                GpuDevice device = RenderSystem.tryGetDevice();

                if (fb != null && device != null && fb.textures.size() > 3)
                {
                    GpuTexture normalTex = fb.textures.get(3).getGpuTexture();

                    if (normalTex != null && !normalTex.isClosed())
                    {
                        device.createCommandEncoder().clearColorTexture(normalTex, DEFAULT_NORMAL_VEC);
                    }
                }
            }

            coverOpacity = 1F;

            return;
        }

        if (active)
        {
            GL30.glClearBufferfv(GL30.GL_COLOR, 3, DEFAULT_NORMAL);
        }

        afterDraw();
    }

    /**
     * Resolves per-attachment {@link ColorTargetState}s and binds PBR companion samplers for a
     * RenderPearl draw inside a framebuffer fill (Vulkan MRT parity with {@link #onProgram}).
     */
    public static List<ColorTargetState> prepareVulkanDraw(RenderPipeline pipeline, int attachmentCount)
    {
        if (pipeline == null || attachmentCount <= 0 || (!active && fills <= 0))
        {
            return null;
        }

        Object fragment = pipeline.getShaders().get(ShaderType.FRAGMENT);
        boolean isModel = Objects.equals(fragment, BBSShaders.modelPipeline.getShaders().get(ShaderType.FRAGMENT));
        boolean isSurfaceEmission = Objects.equals(fragment, BBSShaders.surfaceEmissionPipeline.getShaders().get(ShaderType.FRAGMENT));
        boolean isSurfaceDarkening = Objects.equals(fragment, BBSShaders.surfaceDarkeningPipeline.getShaders().get(ShaderType.FRAGMENT));
        boolean isTextEmission = Objects.equals(fragment, BBSShaders.textEmissionPipeline.getShaders().get(ShaderType.FRAGMENT));
        boolean isOutline = Objects.equals(fragment, BBSShaders.outlineGeometryPipeline.getShaders().get(ShaderType.FRAGMENT));

        ColorTargetState primary = pipeline.getColorTargetStates().isEmpty()
            ? ColorTargetState.DEFAULT
            : pipeline.getColorTargetStates().get(0);
        boolean blendDarkening = primary.blendFunction().isPresent()
            && primary.blendFunction().get().color().sourceFactor() == BlendFactor.ZERO;
        boolean primaryColorOpen = (primary.writeMask() & ColorTargetState.WRITE_COLOR) != 0;

        boolean body = isModel;
        boolean effect = isSurfaceEmission || (isTextEmission && !blendDarkening) || (isOutline && outlineEmits && primaryColorOpen);
        boolean darken = isSurfaceDarkening || (isTextEmission && !effect);
        boolean writes = body || effect || darken;
        boolean covers = !writes && primaryColorOpen;

        if (active)
        {
            int albedo = ShaderDrawScope.getShaderTexture(0);
            Integer specular = BY_ALBEDO.get(albedo);
            Integer normal = NORMAL_BY_ALBEDO.get(albedo);

            ShaderDrawScope.setShaderTexture(SLOT, specular == null ? 0 : specular);
            ShaderDrawScope.setShaderTexture(NORMAL_SLOT, normal == null ? 0 : normal);

            if (body)
            {
                BBSUniforms.MODEL.set("HasNormal", normal == null ? 0 : 1);
            }

            if (effect)
            {
                found = true;
            }
        }

        int mask0 = primary.writeMask();

        if (active && effect && emissionOnly)
        {
            mask0 = ColorTargetState.WRITE_NONE;
        }
        else if (fills > 0 && ((isOutline && blendDarkening) || isSurfaceEmission || isSurfaceDarkening || isTextEmission))
        {
            mask0 &= ColorTargetState.WRITE_COLOR;
        }

        ColorTargetState target0 = new ColorTargetState(primary.blendFunction(), mask0);
        List<ColorTargetState> targets = new ArrayList<>(attachmentCount);

        targets.add(target0);

        if (attachmentCount > 1)
        {
            if (!active)
            {
                targets.add(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE));
            }
            else if (darken)
            {
                targets.add(new ColorTargetState(Optional.of(EMISSION_DARKEN_BLEND), ColorTargetState.WRITE_ALL));
            }
            else if (body)
            {
                targets.add(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_ALL));
            }
            else if (effect)
            {
                targets.add(new ColorTargetState(Optional.of(EMISSION_OVER_BLEND), ColorTargetState.WRITE_ALL));
            }
            else if (covers)
            {
                BlendFunction coverBlend = coverOpacity >= 0.999F ? EMISSION_CLEAR_BLEND : EMISSION_DARKEN_BLEND;

                targets.add(new ColorTargetState(Optional.of(coverBlend), ColorTargetState.WRITE_ALL));
            }
            else
            {
                targets.add(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE));
            }
        }

        for (int i = 2; i < attachmentCount; i++)
        {
            if (active && body)
            {
                targets.add(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_ALL));
            }
            else
            {
                targets.add(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE));
            }
        }

        coverOpacity = 1F;

        return targets;
    }

    /** The signs of the normal in the space of the quad: the orientation that was verified in game (none flipped). */
    private static void setNormalFlip()
    {
        GlProgram model = BBSShaders.getModel();

        boolean uniform = BBSShaders.hasUniform(model, "NormalFlip");

        if (uniform)
        {
            BBSShaders.uniform(model, "NormalFlip", 1F, 1F);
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

    /** @return whether a framebuffer form is filling its buffer now: what is drawn into it is drawn at once, in the order of the forms, and not queued for the frame of the world */
    public static boolean inFill()
    {
        return fills > 0;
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

            GlState._colorMask(0, protect ? 7 : 15);
        }
    }

    /** The format the pack reads its specular textures in: with SEUS the emission is the blue of the {@code _s} (see PackPbrFormat), with LabPBR its alpha. */
    private static void setSpecularFormat(boolean seus)
    {
        GlProgram model = BBSShaders.getModel();
        BBSShaders.uniformInt(model, "SpecularSeus", seus ? 1 : 0);
    }

    private static void setStrength(float value)
    {
        GlProgram model = BBSShaders.getModel();

        boolean uniform = BBSShaders.hasUniform(model, "EmissionStrength");

        if (uniform)
        {
            BBSShaders.uniform(model, "EmissionStrength", value);
        }
    }

    /** Sets the draw buffers of the buffer, leaving the bindings of the draw and the read framebuffer as they were (the scope of the fill records them right after). */
    private static void setDrawBuffers(Framebuffer framebuffer, int... attachments)
    {
        if (!GlState.isOpenGl())
        {
            framebuffer.attachments(attachments);

            return;
        }

        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

        framebuffer.bind();
        framebuffer.attachments(attachments);
        GlState._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        GlState._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
    }
}
