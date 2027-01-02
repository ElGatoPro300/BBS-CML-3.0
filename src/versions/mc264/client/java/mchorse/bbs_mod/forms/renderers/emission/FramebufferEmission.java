package mchorse.bbs_mod.forms.renderers.emission;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.GpuUniform;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.modifiers.pbr.PbrFormat;
import mchorse.bbs_mod.platform.BuiltMesh;
import mchorse.bbs_mod.platform.Meshes;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.iris.IrisUtils;
import mchorse.bbs_mod.utils.iris.PackPbrFormat;
import mchorse.bbs_mod.utils.resources.PbrLinks;

import org.joml.Matrix3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.shaders.ShaderType;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.GpuTexture;

import org.lwjgl.opengl.GL11;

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
 * draw of the model program ({@link #prepareVulkanDraw} resolves the masks of every draw). Render thread only.</p>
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
    /** The specular texture of each albedo bound by link during the fill, by texture id: looked up when the model draws, so a group that restores the texture of the form finds its own. */
    private static final Map<Integer, Integer> BY_ALBEDO = new HashMap<>();
    /** The same for the normal texture. */
    private static final Map<Integer, Integer> NORMAL_BY_ALBEDO = new HashMap<>();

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

    private static boolean emissionOnly;
    private static boolean outlineEmits;
    private static boolean active;
    private static boolean found;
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
    public static void prepareMeshProgram(GpuProgram model)
    {
        GpuUniform unlit = GpuUniform.of(model, "Unlit");
        GpuUniform normals = GpuUniform.of(model, "NormalMat");

        if (unlit != null)
        {
            BBSShaders.uniform("Unlit", 0F);
        }

        if (normals != null)
        {
            BBSShaders.uniformMatrix3("NormalMat", new Matrix3f());
        }
    }

    /** Tells the program of the model that the vertices of what it draws carry the shade of their faces already (the blocks of a structure): the lightmap stays, the diffuse is not applied again. */
    public static void setNoDiffuse(GpuProgram model, boolean on)
    {
        GpuUniform uniform = model == null ? null : GpuUniform.of(model, "NoDiffuse");

        if (uniform != null)
        {
            BBSShaders.uniform("NoDiffuse", on ? 1F : 0F);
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
     * Gives the buffer its second attachment (once) and draws to both during the fill. The second one is cleared with the first by the scope of the fill and only the draws
     * that {@link #prepareVulkanDraw} lets write reach it: call that first thing in the fill.
     */
    public static void begin(Framebuffer framebuffer)
    {
        Texture main = framebuffer.getMainTexture();

        if (framebuffer.textures.size() < ATTACHMENTS)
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
                texture.setWrap(AddressMode.CLAMP_TO_EDGE);
                texture.setMaxMipLevel(0);

                framebuffer.attach(texture);
            }

            /* The pack reads the roughness and the reflectance of the quad from the third attachment and its normal from the fourth (see FramebufferSpecularTexture) */
            IrisUtils.trackFramebufferSpecular(main.id, framebuffer.textures.get(2).id, framebuffer.textures.get(3).id);
        }

        framebuffer.selectAttachments(0, 1, 2, 3);
        setStrength(1F);
        setSpecularFormat(PackPbrFormat.current() == PbrFormat.SEUS_PBR);
        setNormalFlip();
        BY_ALBEDO.clear();
        NORMAL_BY_ALBEDO.clear();
        DrawLook.setTexture(SLOT, 0);
        DrawLook.setTexture(NORMAL_SLOT, 0);

        found = false;
        outlineEmits = false;
        active = true;
    }

    /** Called after the fill: one attachment again and the second one open, as any other draw to the buffer expects. */
    public static void end(Framebuffer framebuffer)
    {
        outlineEmits = false;
        active = false;

        framebuffer.selectAttachments(0);

        setStrength(0F);
        setSpecularFormat(false);
        DrawLook.setTexture(SLOT, 0);
        DrawLook.setTexture(NORMAL_SLOT, 0);
    }

    /** @return the attachment the model program wrote, or {@code null} when the buffer has none */
    public static Texture texture(Framebuffer framebuffer)
    {
        return framebuffer.textures.size() > 1 ? framebuffer.textures.get(1) : null;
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

    /**
     * First thing in the fill, after the scope cleared the attachments: the normal one goes to the default normal (no change; the clear of the scope leaves it at 0, which would read as a normal
     * leaning to the corner) and every attachment but the first is closed until the model program asks for it.
     */
    public static void startFill()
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
    }

    /**
     * Resolves per-attachment {@link ColorTargetState}s and binds PBR companion samplers for a
     * RenderPearl draw inside a framebuffer fill.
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

        /* RenderPearl currently requires all color targets in an MRT pipeline to share the same BlendFunction. */
        Optional<BlendFunction> sharedBlend = (active && effect && emissionOnly)
            ? Optional.of(darken ? EMISSION_DARKEN_BLEND : EMISSION_OVER_BLEND)
            : primary.blendFunction();
        ColorTargetState target0 = new ColorTargetState(sharedBlend, mask0);
        List<ColorTargetState> targets = new ArrayList<>(attachmentCount);

        targets.add(target0);

        if (attachmentCount > 1)
        {
            int mask1 = active && (darken || body || effect || covers)
                ? ColorTargetState.WRITE_ALL
                : ColorTargetState.WRITE_NONE;

            targets.add(new ColorTargetState(sharedBlend, mask1));
        }

        for (int i = 2; i < attachmentCount; i++)
        {
            int maskN = active && body ? ColorTargetState.WRITE_ALL : ColorTargetState.WRITE_NONE;

            targets.add(new ColorTargetState(sharedBlend, maskN));
        }

        return targets;
    }

    /** The signs of the normal in the space of the quad: the orientation that was verified in game (none flipped). */
    private static void setNormalFlip()
    {
        GpuProgram model = BBSPrograms.getModel();
        GpuUniform uniform = model == null ? null : GpuUniform.of(model, "NormalFlip");

        if (uniform != null)
        {
            BBSShaders.uniform("NormalFlip", 1F, 1F);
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
    }

    /** The format the pack reads its specular textures in: with SEUS the emission is the blue of the {@code _s} (see PackPbrFormat), with LabPBR its alpha. */
    private static void setSpecularFormat(boolean seus)
    {
        BBSShaders.uniformInt("SpecularSeus", seus ? 1 : 0);
    }

    private static void setStrength(float value)
    {
        GpuProgram model = BBSPrograms.getModel();
        GpuUniform uniform = model == null ? null : GpuUniform.of(model, "EmissionStrength");

        if (uniform != null)
        {
            BBSShaders.uniform("EmissionStrength", value);
        }
    }

    /** What each draw writes in the other attachments is decided when it is sent (see {@link #prepareVulkanDraw}): there is nothing to do before it. */
    public static void onProgram(GpuProgram program)
    {}

    /** Nothing either after it. */
    public static void afterDraw()
    {}

    /** Draws a mesh built on the CPU with the program set now. */
    public static void drawCpuMesh(BuiltMesh built)
    {
        if (active && Programs.current() == BBSShaders.getModel())
        {
            /* Its vertices carry their normals turned already */
            BBSShaders.uniformMatrix3("NormalMat", new Matrix3f());
        }

        Meshes.draw(built);
    }
}
