package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackBodyMask;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.utils.colors.Color;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Glow, restricted color-effect redraws, and glint passes over recorded hulls for {@link OutlineRecordedHulls}.
 */
final class OutlineRecordedHullEffects
{
    private OutlineRecordedHullEffects()
    {}

    /**
     * The halo of the outline: every distinct intensity, radius and tint of glow that some layer asks for is one capture of the glow of the mod,
     * with only the layers that ask for it.
     */
    static void glow(OutlineRecordedHulls.Handle handle, List<OutlineGeometryLayer> layers, ColorBounds bounds, PoseStack stack, float opacity, int mask, Matrix4f base, int atlas)
    {
        boolean packEmission = OutlineGeometryRenderer.packEmission();
        Set<List<Object>> keys = new LinkedHashSet<>();
        Set<List<Object>> luminous = new LinkedHashSet<>();

        for (OutlineGeometryLayer layer : layers)
        {
            OutlineGeometryStyle style = layer.style();

            if (style.glow() != 0F && layer.inflate() > 0F && !(packEmission && style.glow() > 0F) && !(FramebufferEmission.filling() && style.glow() > 0F && OutlineGeometryPaint.varies(style, false)))
            {
                keys.add(List.of(style.glow(), haloOf(style, mask), style.glowTint(), false));
            }

            /* Inside a framebuffer form with a second attachment a luminous layer emits as a glow of its base intensity, with no halo; first, so a negative glow darkens it after */
            if (FramebufferEmission.filling() && style.luminous() && !OutlineGeometryPaint.varies(style, false) && layer.inflate() > 0F)
            {
                luminous.add(List.of(1F, 0F, style.glowTint(), true));
            }
        }

        luminous.addAll(keys);
        keys = luminous;

        for (List<Object> key : keys)
        {
            float intensity = (Float) key.get(0);
            float radius = (Float) key.get(1);
            int tint = (Integer) key.get(2);
            boolean baseKey = (Boolean) key.get(3);
            ColorPassPlan.Step step = new ColorPassPlan.Step(ColorPassPlan.Kind.GLOW, 1F, 1F, 1F, intensity, radius, ColorPassPlan.TintMode.MULTIPLY, List.of());

            FramebufferEmission.emissionOnly(baseKey);

            try
            {
                pass(handle, layers, ColorPassPlan.of(step), (style) -> baseKey ? style.luminous() && style.glowTint() == tint : style.glow() == intensity && haloOf(style, mask) == radius && style.glowTint() == tint, false, bounds, stack, opacity, mask, base, atlas);
            }
            finally
            {
                FramebufferEmission.emissionOnly(false);
            }
        }
    }

    /**
     * @return the radius of the halo of a layer: its own, or 0 (no halo, only the brighter redraw) when the layer is cut to the texels over a form with a silhouette mask
     */
    private static float haloOf(OutlineGeometryStyle style, int mask)
    {
        return mask != 0 && style.alphaMask() ? 0F : style.glowRadius();
    }

    /**
     * The glows and the luminous paints of the color modifiers that a mask or a limb restricts, over the layers of the outline.
     */
    static void restricted(OutlineRecordedHulls.Handle handle, List<OutlineGeometryLayer> layers, ColorPassPlan plan, ColorBounds bounds, PoseStack stack, float opacity, int mask, Matrix4f base, int atlas)
    {
        if (plan == null || plan.isEmpty() || layers.isEmpty())
        {
            return;
        }

        boolean pack = BBSRendering.useIrisWorldEntityShader(true) && !FramebufferEmission.inFill() && OutlineGroupShells.packReadsMask();

        for (ColorPassPlan.Step step : plan.steps())
        {
            boolean glow = step.kind() == ColorPassPlan.Kind.GLOW && !(step.d() > 0F && step.masks().isEmpty() && step.limbs().isEmpty());

            if (!(glow || step.kind() == ColorPassPlan.Kind.LUMINOUS) || !step.reaches(null) || step.d() == 0F || pack && step.kind() == ColorPassPlan.Kind.LUMINOUS)
            {
                continue;
            }

            pass(handle, layers, ColorPassPlan.of(step), (style) -> true, true, bounds, stack, opacity, mask, base, atlas);
        }
    }

    /**
     * One pass of an effect that redraws the form: the program the effect chooses, with the color and the light it gives, and the
     * layers the predicate accepts drawn in it in the glow mode.
     *
     * @param effect whether the pass is the redraw of an effect of the form: its color is the one of the effect, with no tint of the glow of the layer
     */
    private static void pass(OutlineRecordedHulls.Handle handle, List<OutlineGeometryLayer> layers, ColorPassPlan plan, Predicate<OutlineGeometryStyle> only, boolean effect, ColorBounds bounds, PoseStack stack, float opacity, int mask, Matrix4f base, int atlas)
    {
        boolean pack = BBSRendering.useIrisWorldEntityShader(true) && !FramebufferEmission.inFill() && OutlineGroupShells.packReadsMask();
        Supplier<GlProgram> programs = pack ? BBSShaders.vanilla(BbsRenderPipelines.ENTITY_TRANSLUCENT_CULL) : VanillaFormColorPass.PLAIN;

        ModelSurfaceColorPass.renderAddedPasses(plan, bounds, stack, programs, new Color().set(1F, 1F, 1F, opacity), (selected, shade, lit) ->
        {
            GlProgram shader = selected.get();

            if (shader == null)
            {
                return;
            }

            OutlineGlState saved = OutlineGlState.capture();
            int bound = ShaderDrawScope.getShaderTexture(0);
            boolean openGl = GlState.isOpenGl();
            int cull = openGl ? GL11.glGetInteger(GL11.GL_CULL_FACE_MODE) : GL11.GL_BACK;
            String hiddenUniform = mask != 0 && !VanillaFormColorPass.usesPack()
                ? BBSShaders.hasUniform(shader, "UseMask") ? "UseMask" : BBSShaders.hasUniform(shader, "UseBodyMask") ? "UseBodyMask" : null
                : null;
            int previousMask = ShaderDrawScope.getShaderTexture(3);

            GlState._enableCull();

            if (openGl)
            {
                GL11.glCullFace(GL11.GL_FRONT);
            }

            GlState._enableDepthTest();
            GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);

            boolean offset = openGl && GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);

            GlState._enablePolygonOffset();
            DepthConvention.pullTowardCamera(1F, 128F);

            if (hiddenUniform != null)
            {
                ShaderDrawScope.setShaderTexture(3, mask);
                BBSShaders.uniformInt(shader, hiddenUniform, 1);
            }

            try
            {
                for (OutlineGeometryLayer layer : layers)
                {
                    if (layer.inflate() > 0F && only.test(layer.style()))
                    {
                        OutlineLayerPaint paint = new OutlineLayerPaint(shader, true, bounds, true, shade, OutlineGeometryRenderer.Redraw.GLOW, mask, lit, null, atlas, base, false);

                        paint = effect ? paint.asEffect() : paint;
                        paint.drawLayer(stack, OutlineRecordedHulls.shellDraw(handle, paint, layer), true, layer.style(), layer.inflate(), opacity);
                    }
                }
            }
            finally
            {
                if (hiddenUniform != null)
                {
                    BBSShaders.uniformInt(shader, hiddenUniform, 0);
                    ShaderDrawScope.setShaderTexture(3, previousMask);
                }

                if (!offset)
                {
                    GlState._disablePolygonOffset();
                }

                GlState._polygonOffset(0F, 0F);

                if (openGl)
                {
                    GL11.glCullFace(cull);
                }

                ShaderDrawScope.setShaderTexture(0, bound);
                saved.restore();
            }
        });
    }

    /**
     * The glint of the modifiers of the form over its outline, as the model form gives it to its shells.
     */
    static void glint(OutlineRecordedHulls.Handle handle, List<OutlineGeometryLayer> layers, GlintTable table, PoseStack stack, float opacity, int light, int mask, int atlas)
    {
        if (table == null || table.isEmpty())
        {
            return;
        }

        boolean anyMask = false;

        for (OutlineGeometryLayer layer : layers)
        {
            anyMask |= layer.style().alphaMask();
        }

        int silhouette = anyMask ? OutlineSilhouette.ofGame(atlas) : 0;
        int texture = anyMask ? (silhouette != 0 ? silhouette : atlas) : 0;
        int white = ShaderDrawScope.getTextureGlId(OutlineGeometryPaint.WHITE);
        Runnable draw = () -> GlintModelPass.render(table, opacity, GlintFamily.ENTITY, null, stack, texture, light, (selected, tint, lit) ->
        {
            GlProgram program = selected.get();

            if (program == null)
            {
                return;
            }

            OutlineGlState saved = OutlineGlState.capture();
            boolean openGl = GlState.isOpenGl();
            int cull = openGl ? GL11.glGetInteger(GL11.GL_CULL_FACE_MODE) : GL11.GL_BACK;

            GlState._enableCull();

            if (openGl)
            {
                GL11.glCullFace(GL11.GL_FRONT);
            }

            GlState._enableDepthTest();
            GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
            GlState._depthMask(false);

            boolean own = program == BBSShaders.getEnchantGlint();

            if (mask != 0 && !own && !PackBodyMask.supports(program))
            {
                saved.restore();

                if (openGl)
                {
                    GL11.glCullFace(cull);
                }

                return;
            }

            PackBodyMask hidden = mask != 0 && !own ? new PackBodyMask(program, mask, 1) : null;

            try
            {
                for (OutlineGeometryLayer layer : layers)
                {
                    float[] flat = OutlineGeometryPaint.flat(layer.style(), opacity);

                    if (flat == null || layer.inflate() <= 0F)
                    {
                        continue;
                    }

                    OutlineRecordedHulls.Shell shell = handle.shell(layer.inflate());
                    int count = layer.style().walls() ? handle.hull.vertexCount() : handle.hull.firstWall();

                    /* The own program limits the glint to the texels of the slot 1; the program of a pack does it by the mask of the glint */
                    ShaderDrawScope.setShaderTexture(1, layer.style().alphaMask() ? atlas : white);
                    ModelVAORenderer.renderRange(program, shell.vao(), stack, tint.r, tint.g, tint.b, flat[3], lit, OutlineImmediateLayers.OVERLAY, 0, count);
                }
            }
            finally
            {
                if (hidden != null)
                {
                    hidden.close();
                }

                if (openGl)
                {
                    GL11.glCullFace(cull);
                }

                saved.restore();
            }
        });

        /* The depth the hull wrote came from other programs (or from none, in a replay of the queue): the glint tests less or equal */
        Runnable behind = () -> GlintModelPass.beforeBody(draw);

        GlintModelPass.withBodyMask(mask, () -> GlintModelPass.withRecordedHull(behind));
    }

    /**
     * The glint over the hull of a form behind a mask, under a shader pack whose program cannot hide it:
     * it goes after the frame, with the own program of the glint, which reads the mask.
     *
     * @return whether it was queued; otherwise the caller draws it now
     */
    static boolean deferGlint(OutlineRecordedHulls.Handle handle, List<OutlineGeometryLayer> layers, GlintTable table, PoseStack stack, float opacity, int light, int mask, int atlas)
    {
        if (table == null || table.isEmpty() || mask == 0 || !VanillaFormColorPass.usesPack() || PackBodyMask.supports(BBSShaders.program(BbsRenderPipelines.ENTITY_TRANSLUCENT_CULL)))
        {
            return false;
        }

        if (BBSModClient.getSoftTransparency().getQueue().isFlushing() || BBSModClient.getSoftTransparency().getPostComposite().isFlushing())
        {
            return false;
        }

        PoseStack kept = SoftFlatDraw.copyOf(stack);
        OutlineGroupShells.Frame group = OutlineGroupShells.current();

        return SoftFlatDraw.deferPostComposite(false, false, true, () -> SoftFlatDraw.eyeDistanceSq(kept), () -> VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() ->
        {
            int[] whole = {0};

            OutlineGroupShells.within(group, () -> whole[0] = OutlineGroupShells.premask());

            int again = whole[0] != 0 ? whole[0] : OutlineRecordedHulls.maskOf(handle, kept);

            try
            {
                glint(handle, layers, table, kept, opacity, light, again, atlas);
            }
            finally
            {
                if (again != 0)
                {
                    ShaderDrawScope.setShaderTexture(3, 0);
                }
            }
        })));
    }
}
