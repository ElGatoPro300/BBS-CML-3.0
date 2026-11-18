package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.RenderStateGuard;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftOwnerStamp;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.effects.color.render.ColorShaders;
import mchorse.bbs_mod.effects.color.render.FlatQuadGlow;
import mchorse.bbs_mod.effects.color.render.MaskedModelColorPass;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.TextColorPass;
import mchorse.bbs_mod.effects.color.render.TextPassState;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.effects.glint.render.GlintVanillaPass;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatShellRoutes;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineAfterComposite;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryModifiers;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGradientAnchor;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextContour;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGeometry;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGlint;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGlow;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGrid;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextPass;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextQuads;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellGroupPasses;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisTextProgram;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public class LabelFormRenderer extends FormRenderer<LabelForm>
{
    public static void fillQuad(BufferBuilder builder, MatrixStack stack, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, float x4, float y4, float z4, float r, float g, float b, float a)
    {
        Matrix4f matrix4f = stack.peek().getPositionMatrix();

        /* 1 - BR, 2 - BL, 3 - TL, 4 - TR */
        builder.vertex(matrix4f, x1, y1, z1).color(r, g, b, a).texture(0F, 0F);
        builder.vertex(matrix4f, x2, y2, z2).color(r, g, b, a).texture(0F, 0F);
        builder.vertex(matrix4f, x3, y3, z3).color(r, g, b, a).texture(0F, 0F);
        builder.vertex(matrix4f, x1, y1, z1).color(r, g, b, a).texture(0F, 0F);
        builder.vertex(matrix4f, x3, y3, z3).color(r, g, b, a).texture(0F, 0F);
        builder.vertex(matrix4f, x4, y4, z4).color(r, g, b, a).texture(0F, 0F);
    }

    private static final float SCALE = 1F / 16F;

    /** Draws and flushes the text; a redraw (glow, luminous paint) is the text alone, in the colour it is given. */
    private interface TextDraw
    {
        void draw(boolean redraw, int color);
    }

    public LabelFormRenderer(LabelForm form)
    {
        super(form);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        int color = this.form.color.get().getARGBColor();
        String text = StringUtils.processColoredText(this.form.text.get());
        List<String> wrap = context.batcher.getFont().wrap(text, x2 - x1 - 4);

        int th = context.batcher.getFont().getHeight();
        int lineHeight = th + 4;
        int h = th + (wrap.size() - 1) * lineHeight;
        int y = (y2 + y1) / 2 - h / 2;

        for (String s : wrap)
        {
            context.batcher.textShadow(s, x1 + 2, y, color);

            y += lineHeight;
        }
    }

    @Override
    public void render3D(FormRenderingContext context)
    {
        context.stack.push();

        if (this.form.billboard.get())
        {
            MatrixStackUtils.billboard(context.stack);
        }

        /* The shells of the outline that are faint or translucent are queued apart (see routeShells) */
        Set<FlatShellRoutes.Key> routes = this.routeShells(context);

        /* A label that is translucent goes to the soft queue, sorted with the other soft forms by its distance: drawn live, the depth its glyphs write cut the soft forms behind it */
        if (this.deferSoft(context, routes))
        {
            context.stack.pop();

            return;
        }

        this.withRoutes(routes, null, () -> this.drawLabel(context));

        context.stack.pop();
    }

    /** The groups of shells that were queued apart for the draw that is running, and the one group a draw made for it draws (and nothing else of the label), or {@code null}. */
    private Set<FlatShellRoutes.Key> routed = Set.of();
    private FlatShellRoutes.Key onlyShell;

    private void withRoutes(Set<FlatShellRoutes.Key> routes, FlatShellRoutes.Key only, Runnable draw)
    {
        Set<FlatShellRoutes.Key> previous = this.routed;
        FlatShellRoutes.Key previousOnly = this.onlyShell;

        this.routed = routes;
        this.onlyShell = only;

        try
        {
            draw.run();
        }
        finally
        {
            this.routed = previous;
            this.onlyShell = previousOnly;
        }
    }

    /**
     * The same two routes the model form has for the shells that are not as opaque as an opaque form (see {@link FlatShellRoutes}), for the outline of the text: a group of shells that is
     * <b>faint</b> (under {@link FlatShellRoutes#FAINT} with a shader pack) goes after the frame, with the programs of the mod, which have no alpha test; one that is <b>translucent</b>, on an
     * <b>opaque body</b>, goes to the soft queue, sorted and with no depth write. What is queued is a replay of the label that draws only that group (nothing of the text, its shadow, its
     * background or its glint), and the draw of the label leaves the group out. A preview, a picking draw and a replay of a queue route nothing.
     *
     * @return the groups that were queued
     */
    private Set<FlatShellRoutes.Key> routeShells(FormRenderingContext context)
    {
        Set<FlatShellRoutes.Key> routes = new HashSet<>();

        if (context.isPicking() || context.ui || BBSModClient.getSoftTransparency().getQueue().isFlushing() || BBSModClient.getSoftTransparency().getPostComposite().isFlushing())
        {
            return routes;
        }

        /* A label with no outline has nothing to route */
        OutlineGeometryTable table = OutlineGeometryModifiers.wholeTableOf(this.form);

        if (table == null || table.isEmpty())
        {
            return routes;
        }

        Color probe = this.form.color.get().copy();

        probe.mul(context.color);

        float alpha = this.alpha(context, probe.a);
        ColorPassPlan wholePlan = ColorModifierPlans.planOf(this.form);

        ShellGroupPasses.eachByMembership(this.form, wholePlan, ShellGroupPasses.formOpacityOf(wholePlan, alpha), alpha, GlintModifierPlans.tableOf(this.form), (pass) ->
        {
            float opacity = pass.opacity();

            if (opacity <= 0F || opacity >= 0.999F)
            {
                return;
            }

            FlatShellRoutes.Key key = FlatShellRoutes.Key.of(pass);
            MatrixStack kept = SoftFlatDraw.copyOf(context.stack);
            FormRenderingContext copy = this.copyOf(context, kept, context.light);
            Runnable run = () -> this.withRoutes(Set.of(), key, () -> this.replay(kept, copy));
            boolean queued;

            /* No route after the frame for the faint ones (13.38): the copies of the text, drawn by the layers of the text as the body is, keep their opacity down to 0 in the pass of the pack */
            if (alpha >= 0.999F)
            {
                queued = BBSModClient.getSoftTransparency().getGate().shouldDefer(opacity, false, false) && SoftFlatDraw.tryDefer(opacity, false, false, false, () -> this.faceDistanceSq(kept), run);
            }
            else
            {
                queued = false;
            }

            if (queued)
            {
                routes.add(key);
            }
        });

        return routes;
    }

    /**
     * Queues the draw of a label whose opacity is soft (see {@code SoftOpacityPolicy}). The draw is replayed with a context of its own, a copy of the values it reads, as the one of
     * the caller is moved on when the form is done. The depth the glyphs write stays: the layers of the outline are ordered by it inside the draw.
     *
     * @return {@code true} if the draw was queued and must not be drawn live
     */
    private boolean deferSoft(FormRenderingContext context, Set<FlatShellRoutes.Key> routes)
    {
        if (context.isPicking())
        {
            return false;
        }

        Color probe = this.form.color.get().copy();

        probe.mul(context.color);

        float alpha = this.alpha(context, probe.a);
        MatrixStack kept = SoftFlatDraw.copyOf(context.stack);
        FormRenderingContext copy = this.copyOf(context, kept, context.light);
        Runnable draw = () -> this.withRoutes(routes, null, () -> this.replay(kept, copy));

        /* No shading: with a shader pack the label is drawn after the pack composed the frame, so the lighting and shadows of the pack do not touch it; it keeps the light of the world, as
         * without a pack, and its layers (the outline and its walls) use the program of BBS and not the one of the pack. The draw is flat, so it does not test against the depth the pack
         * captured (as the billboard) */
        if (SoftFlatDraw.tryDeferPostComposite(alpha, this.form.noshadingOpacity.get(), context.ui, false, false, false, () -> this.faceDistanceSq(kept), () -> VanillaFormColorPass.forcingNativePrograms(() -> OutlineAfterComposite.run(() -> this.withRoutes(routes, null, () -> this.replay(kept, copy))))))
        {
            return true;
        }

        return SoftFlatDraw.tryDefer(alpha, context.ui, false, false, () -> this.faceDistanceSq(kept), draw);
    }

    /**
     * Sort key of the text: where the look ray reaches its rectangle (the nearest point of it when it misses), in eye space and pulled a little toward the camera, as for a billboard. The
     * origin of the label is not where the text is (it is anchored), so sorted by it the text was drawn over forms that stand in front of it.
     */
    private double faceDistanceSq(MatrixStack kept)
    {
        TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
        int w = renderer.getWidth(StringUtils.processColoredText(this.form.text.get())) - 1;
        int h = renderer.fontHeight - 2;
        float x = -w * this.form.anchorX.get();
        float y = -h * this.form.anchorY.get();
        Matrix4f eye = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(kept.peek().getPositionMatrix());
        Vector3f p1 = eye.transformPosition(new Vector3f(x * SCALE, -y * SCALE, 0F));
        Vector3f p2 = eye.transformPosition(new Vector3f((x + w) * SCALE, -y * SCALE, 0F));
        Vector3f p3 = eye.transformPosition(new Vector3f(x * SCALE, -(y + h) * SCALE, 0F));

        return SoftOwnerStamp.sortDistance(SoftSortKey.faceDistanceSq(
            new double[] {p1.x, p1.y, p1.z},
            new double[] {p2.x - p1.x, p2.y - p1.y, p2.z - p1.z},
            new double[] {p3.x - p1.x, p3.y - p1.y, p3.z - p1.z},
            new double[] {0D, 0D, 0D},
            new double[] {0D, 0D, -1D},
            0.05D
        ));
    }

    /** @return a context of its own with the values the draw of the label reads, so it can be replayed after the caller moved on */
    private FormRenderingContext copyOf(FormRenderingContext context, MatrixStack stack, int light)
    {
        FormRenderingContext copy = new FormRenderingContext().set(context.type, null, stack, light, context.overlay, context.transition);

        copy.ui = context.ui;
        copy.color = context.color;

        return copy;
    }

    private void replay(MatrixStack stack, FormRenderingContext context)
    {
        stack.push();

        try
        {
            this.drawLabel(context);
        }
        finally
        {
            stack.pop();
        }
    }

    /** Draws the text, its shadow, its background and its effects, in the space of the label (the billboard already applied). */
    private void drawLabel(FormRenderingContext context)
    {
        TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        float scale = SCALE;
        int light = context.light;
        /* Where the masks of the colour modifiers are measured: the form before its pixels are scaled to blocks */
        MatrixStack root = context.isPicking() ? null : SoftFlatDraw.copyOf(context.stack);

        MatrixStackUtils.scaleStack(context.stack, scale, -scale, scale);

        RenderSystem.disableCull();

        try
        {
            if (context.isPicking())
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    this.setupTarget(context, BBSShaders.getPickerModelsProgram());
                    RenderSystem.setShader(BBSShaders::getPickerModelsProgram);
                });

                light = 0;
            }

            if (this.form.max.get() <= 10)
            {
                this.renderString(context, root, consumers, renderer, light);
            }
            else
            {
                this.renderLimitedString(context, root, consumers, renderer, light);
            }
        }
        finally
        {
            CustomVertexConsumerProvider.clearRunnables();
        }

        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    /**
     * Draws the text with the colour modifiers of the form: the opacity went to the colours, the effects that run in the
     * draw (tint, paint, grade, with their masks) change the shader of the text layers.
     *
     * @param draw draws the text and flushes it, as the text is drawn while the effects are set
     */
    private void drawText(FormRenderingContext context, MatrixStack root, int x, int y, int w, int h, Color color, int light, TextDraw draw)
    {
        if (root == null)
        {
            draw.draw(false, color.getARGBColor());

            return;
        }

        ColorBounds bounds = TextColorPass.bounds(SCALE, x, y, w, h);
        ColorPassPlan colorPlan = ColorElementPlans.bodyOf(ColorModifierPlans.planOf(this.form));
        int base = VanillaFormColorPass.usesPack() ? darkened(color, colorPlan) : color.getARGBColor();

        /* With a pack the luminous paints are not drawn with its program (it would light the flat color again): they are drawn after the pack composed the frame */
        ColorPassPlan afterPack = VanillaFormColorPass.luminousAfterPack(colorPlan, bounds);

        if (!afterPack.isEmpty())
        {
            this.deferLuminous(context, root, bounds, afterPack, color, draw);
        }

        TextColorPass.run(colorPlan, bounds, root, color, light, (program, tint, illumination) ->
        {
            ShaderProgram effect = VanillaFormColorPass.shaderOf(program);
            boolean redraw = effect != null && (ModelSurfaceColorPass.isRedrawing() || FlatQuadGlow.isCapturing());

            if (!redraw)
            {
                if (effect != null)
                {
                    CustomVertexConsumerProvider.hijackVertexFormat((layer) -> RenderSystem.setShader(() -> effect));
                }

                draw.draw(false, base);

                return;
            }

            /* A darkening glow with a pack: the text was drawn dimmed already (the program of the mod does not show in the buffers of a pack) */
            if (VanillaFormColorPass.usesPack() && GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB) == GL11.GL_ZERO && !FlatQuadGlow.isCapturing())
            {
                return;
            }

            /* A redraw takes its colour from the modulator (it can be brighter than a vertex colour holds) and keeps the glyphs white */
            int alpha = (int) (MathUtils.clamp(tint.a, 0F, 1F) * 255F) << 24;

            redrawGlow(effect, tint, false, (r, g, b) -> draw.draw(true, alpha | channel(r) << 16 | channel(g) << 8 | channel(b)));
        });
    }

    /**
     * Queues the luminous paints of the form to the queue that is drawn after the shader pack composed the frame: the text is drawn again, in the flat color of each paint, with the
     * program of the mod (nothing of the pack is left to follow then). The stack of the draw is kept, as it is moved on when the form is done.
     */
    private void deferLuminous(FormRenderingContext context, MatrixStack root, ColorBounds bounds, ColorPassPlan plan, Color color, TextDraw draw)
    {
        MatrixStack kept = SoftFlatDraw.copyOf(context.stack);
        Color base = color.copy();

        SoftFlatDraw.deferPostComposite(context.ui, false, true, () -> SoftFlatDraw.eyeDistanceSq(kept), () ->
        {
            context.stack.push();
            context.stack.peek().getPositionMatrix().set(kept.peek().getPositionMatrix());
            context.stack.peek().getNormalMatrix().set(kept.peek().getNormalMatrix());

            try
            {
                VanillaFormColorPass.forcingNativePrograms(() -> ModelSurfaceColorPass.renderAddedPasses(plan, bounds, root, VanillaFormColorPass.PLAIN, ColorShaders.TEXT, base, (program, tint, illumination) ->
                {
                    ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

                    if (effect == null)
                    {
                        return;
                    }

                    int alpha = (int) (MathUtils.clamp(tint.a, 0F, 1F) * 255F) << 24;

                    redrawGlow(effect, tint, false, (r, g, b) -> draw.draw(true, alpha | channel(r) << 16 | channel(g) << 8 | channel(b)));
                }));
            }
            finally
            {
                context.stack.pop();
            }
        });
    }

    /** @return the color of the text dimmed by the darkening glows that reach the whole form: 1 minus their intensities, down to black */
    private static int darkened(Color color, ColorPassPlan plan)
    {
        float sum = 0F;

        for (ColorPassPlan.Step step : plan.passes(ColorPassPlan.Kind.GLOW))
        {
            if (step.d() < 0F && step.masks().isEmpty() && step.limbs().isEmpty())
            {
                sum -= step.d();
            }
        }

        float dim = Math.max(0F, 1F - sum);

        return new Color().set(color.r * dim, color.g * dim, color.b * dim, color.a).getARGBColor();
    }

    /**
     * Draws text in a color unless it is invisible: the text renderer of the game takes an alpha below 4 (of 255) for a color written without one and draws the text opaque, so a label
     * whose opacity is brought to nothing came back at 100 %.
     */
    private static void drawVisible(TextRenderer renderer, String text, float x, float y, int argb, boolean shadow, Matrix4f matrix, VertexConsumerProvider provider, TextRenderer.TextLayerType type, int background, int light)
    {
        if ((argb >>> 24) < 4)
        {
            return;
        }

        renderer.draw(text, x, y, argb, shadow, matrix, provider, type, background, light);
    }

    private static int channel(float value)
    {
        return (int) (MathUtils.clamp(value, 0F, 1F) * 255F + 0.5F);
    }


    /** The units of polygon offset one pixel of depth of the layers of the outline (0.2 behind the text is 80: a margin the rounding of the depth does not cross). */
    private static final float UNITS_PER_DEPTH = 400F;
    /** The offset of depth the draw that is running puts on its layers (0 for none). */
    private static float offsetUnits;

    /** Puts the offset of depth on the layer that is about to be drawn: a text layer sets up its own state when it starts, so it is set again by the hook. */
    private static void applyOffset()
    {
        if (offsetUnits > 0F)
        {
            RenderSystem.polygonOffset(1F, offsetUnits);
            RenderSystem.enablePolygonOffset();
        }
    }

    /** @return the program of the text layers of the pack when it takes the emission boost (the pack blooms what is drawn with it), or {@code null} */
    private static ShaderProgram emissiveText()
    {
        if (!VanillaFormColorPass.usesPack())
        {
            return null;
        }

        ShaderProgram program = IrisTextProgram.get();
        boolean supported = PackEmission.supports(program);

        return supported ? program : null;
    }

    /**
     * Runs the redraw of a glow of the text: the state of the pass is put back as each text layer starts (vanilla sets its own), and the brightness is
     * either the emission of the program of the pack, when it takes it (the glyphs keep a color that fits, and the pack blooms them in it), or the color
     * of the program of the effect of the mod. A darkening glow and the capture of the halo never use the emission.
     *
     * @param once whether copies that overlap must add their light once (depth is written, and a strict test)
     * @param draw draws the glyphs, given the factor of each channel of their color
     */
    private static void redrawGlow(ShaderProgram effect, Color tint, boolean once, OutlineTextGlow.Copies draw)
    {
        Runnable state = TextPassState.capture();
        boolean capture = FlatQuadGlow.isCapturing();
        boolean additive = !capture && GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB) != GL11.GL_ZERO;

        boolean masked = !capture && ModelSurfaceColorPass.redrawingMasked() && VanillaFormColorPass.usesPack() && MaskedModelColorPass.supportsRedraw(effect);
        ShaderProgram pack = masked ? (PackEmission.supports(effect) ? effect : null) : !capture && GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB) != GL11.GL_ZERO ? emissiveText() : null;
        float factor = Math.max(1F, Math.max(tint.r, Math.max(tint.g, tint.b)));
        Consumer<RenderLayer> previous = CustomVertexConsumerProvider.getHijack();

        CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
        {
            state.run();
            applyOffset();

            if (once && !capture)
            {
                RenderSystem.depthMask(true);
                RenderSystem.depthFunc(GL11.GL_LESS);

                /* The copies of a layer are one text shifted inside its plane: where they overlap they have the same depth but for rounding, so no depth test can make only one of them
                 * draw. An additive redraw would then add its light a random number of times in the shape of the copies; drawn over, with the alpha of the glow, every copy that
                 * passes writes the same color and the number of copies does not matter (as for the layers, whose glow is baked into their color) */
                if (additive)
                {
                    RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
                }
            }

            if (pack == null || masked)
            {
                RenderSystem.setShader(() -> effect);
            }
        });

        if (pack == null)
        {
            RenderSystem.setShaderColor(tint.r, tint.g, tint.b, 1F);
        }

        try (PackEmission boost = pack == null ? null : new PackEmission(pack, factor * Math.min(1F, Math.abs(ModelSurfaceColorPass.redrawingIntensity()))))
        {
            if (pack == null)
            {
                draw.run(1F, 1F, 1F);
            }
            else
            {
                draw.run(tint.r / factor, tint.g / factor, tint.b / factor);
            }
        }
        finally
        {
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);

            if (previous == null)
            {
                CustomVertexConsumerProvider.clearRunnables();
            }
            else
            {
                CustomVertexConsumerProvider.hijackVertexFormat(previous);
            }
        }
    }

    /** The colour modifiers of the form: the opacity reaches the text, its shadow and its background. */
    private float alpha(FormRenderingContext context, float alpha)
    {
        return context.isPicking() ? alpha : ColorElementPlans.bodyOf(ColorModifierPlans.planOf(this.form)).alphaOfForm(alpha);
    }

    private void renderString(FormRenderingContext context, MatrixStack root, CustomVertexConsumerProvider consumers, TextRenderer renderer, int light)
    {
        String content = StringUtils.processColoredText(this.form.text.get());
        float transition = context.getTransition();
        int w = renderer.getWidth(content) - 1;
        int h = renderer.fontHeight - 2;
        int x = (int) (-w * this.form.anchorX.get());
        int y = (int) (-h * this.form.anchorY.get());

        Color shadowColor = this.form.shadowColor.get().copy();
        Color color = this.form.color.get().copy();

        color.mul(context.color);

        color.a = this.alpha(context, color.a);
        shadowColor.mul(context.color);
        shadowColor.a = this.alpha(context, shadowColor.a);

        this.drawText(context, root, x, y, w, h, color, light, (redraw, argb) ->
        {
            if (!redraw)
            {
                this.drawOutline(context, root, consumers, renderer, light, color.a, List.of(new OutlineLine(content, x, y)), x, y, w, h);
            }

            /* A draw made for one group of shells draws nothing else */
            if (this.onlyShell != null)
            {
                return;
            }

            if (!redraw && shadowColor.a > 0)
            {
                context.stack.push();
                context.stack.translate(0F, 0F, -0.1F);
                drawVisible(renderer, 
                    content,
                    x + this.form.shadowX.get(),
                    y + this.form.shadowY.get(),
                    shadowColor.getARGBColor(), false,
                    context.stack.peek().getPositionMatrix(),
                    consumers,
                    TextRenderer.TextLayerType.NORMAL,
                    0,
                    light
                );
                context.stack.pop();
            }

            drawVisible(renderer, 
                content,
                x,
                y,
                argb, false,
                context.stack.peek().getPositionMatrix(),
                consumers,
                TextRenderer.TextLayerType.NORMAL,
                0,
                light
            );

            RenderSystem.enableDepthTest();

            consumers.draw();
        });

        if (this.onlyShell == null)
        {
            this.drawGlint(context, root, consumers, renderer, color.a, light, List.of(new OutlineLine(content, x, y)));

            this.renderShadow(context, x, y, w, h);
        }
    }

    /** The lines of the outline the silhouette was made for, and the silhouette (made again when they change). */
    private List<String> silhouetteKey;
    /** The lines the glyph quads of the glint were made for, and the quads. */
    private List<String> glintKey;
    private List<OutlineTextGrid.Quad> glintQuads = List.of();
    private OutlineTextGrid silhouette;

    /** @return the glyph quads of the lines (in pixels of the font), made again only when the lines change */
    private List<OutlineTextGrid.Quad> glyphQuads(TextRenderer renderer, List<OutlineLine> lines)
    {
        List<String> key = new ArrayList<>();

        for (OutlineLine line : lines)
        {
            key.add(line.text() + "@" + line.x() + "," + line.y());
        }

        if (!key.equals(this.glintKey))
        {
            this.glintKey = key;
            this.glintQuads = OutlineTextQuads.quadsOf((provider) ->
            {
                for (OutlineLine line : lines)
                {
                    renderer.draw(line.text(), line.x(), line.y(), 0xFFFFFFFF, false, new Matrix4f(), provider, TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
                }
            });
        }

        return this.glintQuads;
    }

    /** @return the silhouette of the lines of the text, or {@code null} when it cannot be made (the copies are drawn then) */
    private OutlineTextGrid silhouette(TextRenderer renderer, List<OutlineLine> lines)
    {
        List<String> key = new ArrayList<>();

        for (OutlineLine line : lines)
        {
            key.add(line.text() + "@" + line.x() + "," + line.y());
        }

        if (!key.equals(this.silhouetteKey))
        {
            this.silhouetteKey = key;
            this.silhouette = OutlineTextQuads.gridOf((provider) ->
            {
                for (OutlineLine line : lines)
                {
                    renderer.draw(line.text(), line.x(), line.y(), 0xFFFFFFFF, false, new Matrix4f(), provider, TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
                }
            });
        }

        return this.silhouette;
    }

    /** @return whether what is drawn goes to a screen (an orthographic projection: the preview of the editor, the menu of a model block), where a shader pack composes nothing */
    private static boolean isScreen()
    {
        return Math.abs(RenderSystem.getProjectionMatrix().m33() - 1F) < 1.0E-4F;
    }

    /** A line of the text and where it starts, in pixels of the font. */
    private record OutlineLine(String text, int x, int y)
    {}

    /**
     * The Outline (Geometry) of the text: the text drawn again in the color of the outline, shifted around its place and behind it (see
     * {@link OutlineTextPass}). Before the shadow and the text, which are drawn over it.
     */
    private void drawOutline(FormRenderingContext context, MatrixStack root, CustomVertexConsumerProvider consumers, TextRenderer renderer, int light, float opacity, List<OutlineLine> lines, int x, int y, int w, int h)
    {
        ColorPassPlan wholePlan = context.isPicking() ? ColorPassPlan.EMPTY : ColorModifierPlans.planOf(this.form);
        GlintTable wholeGlint = context.isPicking() ? null : GlintModifierPlans.tableOf(this.form);

        ModelOutlineRenderer contour = ModelOutlineRenderer.get();

        /* A text with no opacity draws no layer of the game, so it would not reach the contour of a Visual outline: its glyphs give it the shape of the body (see OutlineTextContour) */
        if (contour.isActive() && !context.isPicking() && channel(opacity) < 4 && this.onlyShell == null)
        {
            OutlineTextContour.captureBody(this.glyphQuads(renderer, lines), new Matrix4f(context.stack.peek().getPositionMatrix()));
        }

        /* Each group of shells (the render layers) is drawn with the effects, the opacity and the glints that reach it, and its layers of the game go to the contour of the outlines that reach
         * those render layers */
        ShellGroupPasses.eachByMembership(this.form, wholePlan, ShellGroupPasses.formOpacityOf(wholePlan, opacity), opacity, wholeGlint, (pass) ->
        {
            FlatShellRoutes.Key key = FlatShellRoutes.Key.of(pass);

            /* A draw made for one group of shells draws only that one; the others leave out the groups that were queued apart */
            if (this.onlyShell != null)
            {
                if (!this.onlyShell.equals(key))
                {
                    return;
                }
            }
            else if (this.routed.contains(key))
            {
                /* Its shells are drawn from the queue, but the contour of the Visual outlines is made now (nothing of it is seen: no colour and no depth) */
                if (contour.isActive())
                {
                    try (RenderStateGuard guard = new RenderStateGuard())
                    {
                        RenderSystem.colorMask(false, false, false, false);
                        RenderSystem.depthMask(false);

                        contour.withShellScope(pass.membership(), () -> this.drawOutlineGroup(context, root, consumers, renderer, light, pass.opacity(), lines, x, y, w, h, pass.plan(), pass.glint()));
                    }
                }

                return;
            }

            contour.withShellScope(pass.membership(), () -> this.drawOutlineGroup(context, root, consumers, renderer, light, pass.opacity(), lines, x, y, w, h, pass.plan(), pass.glint()));
        });
    }

    /** The outline of the text for one group of shells: its effects ({@code wholePlan}) and glints ({@code shellGlint}). */
    private void drawOutlineGroup(FormRenderingContext context, MatrixStack root, CustomVertexConsumerProvider consumers, TextRenderer renderer, int light, float opacity, List<OutlineLine> lines, int x, int y, int w, int h, ColorPassPlan wholePlan, GlintTable shellGlint)
    {
        boolean glowing = !context.isPicking() && root != null;
        ColorBounds glowBounds = TextColorPass.bounds(SCALE, x, y, w, h);
        ColorPassPlan formGlow = glowing ? VanillaFormColorPass.glowEffectsOf(wholePlan, glowBounds) : null;
        ShaderProgram emissiveProgram = glowing ? emissiveText() : null;
        /* The copies are in the plane of the text: how far back the outline is is an offset of depth of its draw (a shift along Z is only behind from the front) */
        OutlineTextPass.Copy copy = (dx, dy, depth, argb, lineLight) ->
        {
            for (OutlineLine line : lines)
            {
                drawVisible(renderer, line.text(), line.x() + dx, line.y() + dy, argb, false, context.stack.peek().getPositionMatrix(), consumers, TextRenderer.TextLayerType.NORMAL, 0, lineLight);
            }
        };
        OutlineTextPass.Flush emit = (emission, depth) ->
        {
            /* Strict: where copies of a layer overlap only the first is drawn, so a translucent outline is not darker there */
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LESS);

            Consumer<RenderLayer> previous = CustomVertexConsumerProvider.getHijack();

            offsetUnits = depth * UNITS_PER_DEPTH;
            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                if (previous != null)
                {
                    previous.accept(layer);
                }

                applyOffset();
            });
            applyOffset();

            /* The glow of the layer: the emission of the pack when its program takes it, or else a color of the program brighter than the color of the layer
             * (a vertex color holds 1 at most) */
            boolean emitted = emission > 0F && emissiveProgram != null;

            if (emission > 0F && !emitted)
            {
                RenderSystem.setShaderColor(1F + emission, 1F + emission, 1F + emission, 1F);
            }

            try (PackEmission boost = emitted ? new PackEmission(emissiveProgram, emission) : null)
            {
                consumers.draw();
            }
            finally
            {
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
                offsetUnits = 0F;
                RenderSystem.disablePolygonOffset();
                RenderSystem.polygonOffset(0F, 0F);

                if (previous == null)
                {
                    CustomVertexConsumerProvider.clearRunnables();
                }
                else
                {
                    CustomVertexConsumerProvider.hijackVertexFormat(previous);
                }
            }

            RenderSystem.depthFunc(GL11.GL_LEQUAL);
        };

        /* With the option "Walls in flat parts" a layer with no glow is made from the exact silhouette of the text, a sheet with walls; the rest (and a text whose silhouette cannot be
         * read) keep the copies. The tint, paint and grade of the form go in the scopes of the program that draws the layer; the glows with a mask and the luminous paints are redrawn after */
        OutlineTextPass.Geometry geometry = context.isPicking() || root == null || formGlow == null ? null : (layer, index, count) ->
        {
            if (!OutlineTextGeometry.eligible(layer))
            {
                return false;
            }

            /* The exact silhouette is drawn by the entity program of the pack, which drops what has under about 0.157 of opacity; the copies go through the layers of the text, as the body of the
             * label does, which keeps its opacity down to 0: a faint outline in the pass of the pack is made of copies (no route after the frame, so no change of brightness) */
            if (FlatShellRoutes.faintAfterFrame() && OutlineAfterComposite.usesPackProgram() && opacity < FlatShellRoutes.FAINT)
            {
                return false;
            }

            OutlineTextGrid grid = this.silhouette(renderer, lines);

            if (grid == null)
            {
                return false;
            }

            Matrix4f toForm = new Matrix4f(root.peek().getPositionMatrix()).invert();

            ColorPassPlan steps = wholePlan.forLimb(null).visibleIn(glowBounds).shaderSteps();

            OutlineTextGeometry.draw(grid, layer, index, count, new Matrix4f(context.stack.peek().getPositionMatrix()), toForm, glowBounds, steps, root, opacity, light);

            return true;
        };

        /* The silhouette of a group of forms is being made: the text goes into it as it is */
        if (context.isPicking() && OutlineBodyMask.drawing())
        {
            OutlineTextGrid whole = this.silhouette(renderer, lines);

            if (whole != null)
            {
                OutlineTextGeometry.drawIntoMask(whole, new Matrix4f(context.stack.peek().getPositionMatrix()));
            }
        }

        /* The label is the owner of its group (it leaves its box and its matrix for the parts that draw after it) or a part of one (it takes where its gradients are laid) */
        OutlineGradientAnchor anchor = root == null || context.isPicking() ? null : OutlineGroupShells.anchorFor(this.form, () -> glowBounds, root.peek().getPositionMatrix());

        OutlineGradientAnchor.with(anchor, () -> OutlineTextPass.draw(this.form, formGlow, opacity, context.isPicking(), light, copy, emit, geometry));

        if (root == null || context.isPicking())
        {
            return;
        }

        /* The glow of the layers (their own and the one of a color modifier). The masks that are relative to the form are placed in the box of the text itself, the one the text is
         * drawn with, and not in that box grown by the widest layer: in a bigger box the same mask cuts at another height in the outline than in the text */
        ColorBounds bounds = glowBounds;
        ColorPassPlan plan = VanillaFormColorPass.glowEffectsOf(wholePlan, bounds);

        OutlineTextGlow.glow(this.form, plan, opacity, false, bounds, root, copy, (program, tint, restricted, copies) ->
        {
            ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

            if (effect == null)
            {
                return;
            }

            /* The brightness of a glow is baked into the draw of the layers (their emission, or a brighter color; a darkening glow dims their color): their
             * copies overlap, and a redraw of them would add their light more than once. Only the halo is left to this pass */
            if (!restricted && !FlatQuadGlow.isCapturing())
            {
                return;
            }

            /* The copies of a glow are drawn over the outline with the state of the pass, and where they overlap only the first adds its light */
            redrawGlow(effect, tint, true, (r, g, b) -> copies.run(r, g, b));
        }, emit, geometry != null);

        /* The glow (of the layers, and the ones with a mask), the luminous paints and the glint over the layers made from the silhouette */
        OutlineTextGrid grid = geometry == null || !OutlineTextGeometry.needsRedraw(this.form, plan) ? null : this.silhouette(renderer, lines);

        if (grid != null)
        {
            OutlineTextGeometry.redraw(grid, this.form, plan, glowBounds, root, new Matrix4f(context.stack.peek().getPositionMatrix()), new Matrix4f(root.peek().getPositionMatrix()).invert(), opacity);
        }

        GlintTable glint = geometry == null ? null : shellGlint;
        OutlineTextGrid glinted = glint == null || glint.isEmpty() ? null : this.silhouette(renderer, lines);

        if (glinted != null)
        {
            Matrix4f glintMatrix = new Matrix4f(context.stack.peek().getPositionMatrix());

            /* On a screen (the preview of the editor, the menu of a model block) the glint program of a shader pack stretches the glint of the sheet and the walls (it reads their UV as they
             * come and gets an orthographic projection), and no frame is composed there: the program of BBS draws it, as without a pack */
            /* The glint is hidden where the outline is: by the silhouette of the group of forms the label belongs to (0 for a label alone, which hides nothing) */
            int whole = OutlineGroupShells.premask();

            if (OutlineAfterComposite.usesPackProgram() && isScreen())
            {
                VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() -> GlintModelPass.withBodyMask(whole, () -> OutlineTextGeometry.glint(glint, glinted, this.form, root, glintMatrix, opacity, light))));
            }
            else
            {
                GlintModelPass.withBodyMask(whole, () -> OutlineTextGeometry.glint(glint, glinted, this.form, root, glintMatrix, opacity, light));
            }
        }
    }

    /**
     * The glint of the modifier over the text: the main text drawn again as the glint layer alone (not its shadow text
     * nor its plate). The glyph quads write depth only where the text shader keeps a pixel, so the glint lands on the
     * letters.
     */
    private void drawGlint(FormRenderingContext context, MatrixStack root, CustomVertexConsumerProvider consumers, TextRenderer renderer, float opacity, int light, List<OutlineLine> lines)
    {
        if (context.isPicking())
        {
            return;
        }

        GlintTable table = GlintModifierPlans.bodyTableOf(this.form);

        if (table == null || table.isEmpty())
        {
            return;
        }

        /* The glint of BBS over the glyph quads of the text, which are made once for the lines: the vanilla glint layer stays on the letters only by an exact depth test, and its program
         * (or the one of a shader pack, which replaces it) rounds a vertex differently from the one of the text, so it fought at random pixels */
        this.glyphQuads(renderer, lines);

        Matrix4f matrix = new Matrix4f(context.stack.peek().getPositionMatrix());

        boolean pack = OutlineAfterComposite.usesPackProgram();

        if (!pack || isScreen())
        {
            if (pack)
            {
                VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() -> OutlineTextGlint.draw(table, this.glintQuads, root, matrix, opacity, light)));
            }
            else
            {
                OutlineTextGlint.draw(table, this.glintQuads, root, matrix, opacity, light);
            }

            return;
        }

        /* With a shader pack the glint is drawn after the pack composed the frame, with the program of BBS (nothing of the pack is left to follow then, and the program has the coverage of
         * the glyphs, so it does not need the exact depth): queued like the luminous paints of the form. When the queue is not available the glint of the pack is used */
        List<OutlineTextGrid.Quad> quads = this.glintQuads;
        MatrixStack kept = SoftFlatDraw.copyOf(context.stack);
        MatrixStack keptRoot = SoftFlatDraw.copyOf(root);

        if (!quads.isEmpty() && SoftFlatDraw.deferPostComposite(context.ui, false, true, () -> SoftFlatDraw.eyeDistanceSq(kept), () ->
            VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() -> OutlineTextGlint.draw(table, quads, keptRoot, matrix, opacity, light)))))
        {
            return;
        }

        GlintVanillaPass.render(table, opacity, GlintFamily.ITEM, false, () ->
        {
            for (OutlineLine line : lines)
            {
                renderer.draw(line.text(), line.x(), line.y(), 0xFFFFFFFF, false, context.stack.peek().getPositionMatrix(), consumers, TextRenderer.TextLayerType.NORMAL, 0, light);
            }

            RenderSystem.enableDepthTest();
            consumers.draw();
        });
    }

    private void renderLimitedString(FormRenderingContext context, MatrixStack root, CustomVertexConsumerProvider consumers, TextRenderer renderer, int light)
    {
        float transition = context.getTransition();
        int w = 0;
        int h = renderer.fontHeight - 2;
        String content = StringUtils.processColoredText(this.form.text.get());
        List<String> lines = FontRenderer.wrap(renderer, content, this.form.max.get());

        if (lines.size() <= 1)
        {
            this.renderString(context, root, consumers, renderer, light);

            return;
        }

        for (int i = 0; i < lines.size(); i++)
        {
            lines.set(i, lines.get(i).trim());
        }

        for (String line : lines)
        {
            w = Math.max(renderer.getWidth(line) - 1, w);
            h += 12;
        }

        h -= 12;

        int x = (int) (-w * this.form.anchorX.get());
        int y = (int) (-h * this.form.anchorY.get());
        int width = w;
        int height = h;

        Color shadowColor = this.form.shadowColor.get().copy();

        shadowColor.mul(context.color);

        shadowColor.a = this.alpha(context, shadowColor.a);

        Color cColor = this.form.color.get();

        cColor.mul(context.color);

        cColor.a = this.alpha(context, cColor.a);

        this.drawText(context, root, x, y, width, h, cColor, light, (redraw, argb) ->
        {
            int y2 = y;

            if (!redraw)
            {
                List<OutlineLine> outlined = new ArrayList<>();
                int y3 = y;

                for (String line : lines)
                {
                    outlined.add(new OutlineLine(line, x + (this.form.anchorLines.get() ? (int) ((width - renderer.getWidth(line)) * this.form.anchorX.get()) : 0), y3));
                    y3 += 12;
                }

                this.drawOutline(context, root, consumers, renderer, light, cColor.a, outlined, x, y, width, height);
            }

            /* A draw made for one group of shells draws nothing else */
            if (this.onlyShell != null)
            {
                return;
            }

            if (!redraw && shadowColor.a > 0)
            {
                context.stack.push();
                context.stack.translate(0F, 0F, -0.1F);

                for (String line : lines)
                {
                    int x2 = x + (this.form.anchorLines.get() ? (int) ((width - renderer.getWidth(line)) * this.form.anchorX.get()) : 0);

                    drawVisible(renderer, 
                        line,
                        x2 + this.form.shadowX.get(),
                        y2 + this.form.shadowY.get(),
                        shadowColor.getARGBColor(), false,
                        context.stack.peek().getPositionMatrix(),
                        consumers,
                        TextRenderer.TextLayerType.NORMAL,
                        0,
                        light
                    );

                    y2 += 12;
                }

                context.stack.pop();

                y2 = y;
            }

            for (String line : lines)
            {
                int x2 = x + (this.form.anchorLines.get() ? (int) ((width - renderer.getWidth(line)) * this.form.anchorX.get()) : 0);

                drawVisible(renderer, 
                    line,
                    x2,
                    y2,
                    argb, false,
                    context.stack.peek().getPositionMatrix(),
                    consumers,
                    TextRenderer.TextLayerType.NORMAL,
                    0,
                    light
                );

                y2 += 12;
            }

            consumers.draw();

            RenderSystem.enableDepthTest();
        });

        List<OutlineLine> glintLines = new ArrayList<>();
        int glintY = y;

        for (String line : lines)
        {
            glintLines.add(new OutlineLine(line, x + (this.form.anchorLines.get() ? (int) ((width - renderer.getWidth(line)) * this.form.anchorX.get()) : 0), glintY));

            glintY += 12;
        }

        if (this.onlyShell == null)
        {
            this.drawGlint(context, root, consumers, renderer, cColor.a, light, glintLines);

            this.renderShadow(context, x, y, w, h);
        }
    }

    private void renderShadow(FormRenderingContext context, int x, int y, int w, int h)
    {
        float offset = this.form.offset.get();
        Color color = this.form.background.get().copy();

        color.mul(context.color);

        color.a = this.alpha(context, color.a);

        if (color.a <= 0)
        {
            return;
        }

        context.stack.push();
        context.stack.translate(0, 0, -0.2F);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        fillQuad(
            builder, context.stack,
            x + w + offset, y - offset, 0,
            x - offset, y - offset, 0,
            x - offset, y + h + offset, 0,
            x + w + offset, y + h + offset, 0,
            color.r, color.g, color.b, color.a
        );

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(builder.end());
        context.stack.pop();
    }
}
