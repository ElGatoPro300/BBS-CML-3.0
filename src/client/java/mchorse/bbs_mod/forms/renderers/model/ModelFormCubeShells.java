package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparencyBrightness;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorLimbDraw;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintElementViews;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatShellRoutes;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellOpacity;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The outlines (Geometry) of a model form that go around every cube, or whose inner lines are fading: the body does not paint over them, so they are drawn after
 * it, through the color effects that reach them, with their glow and their glint, and the depth decides what is seen. The body has written its depth by then (an
 * opaque one, a soft one drawn as a whole, or the depth stamp of a soft one drawn in pieces); only an invisible one has none, and its silhouette brings it.
 *
 * @param color        the color of the form, with the opacity of the body
 * @param modelTexture the texture the glint of the form is sized for
 * @param glint        the glints of the form, or {@code null} when it has none or another draw makes them (see {@link #drawGlint})
 * @param hidden       whether the body is invisible
 */
record ModelFormCubeShells(
    ModelInstance model,
    MatrixStack stack,
    ColorElementPlans elements,
    ColorBounds bounds,
    Supplier<ShaderProgram> program,
    Color color,
    int light,
    int overlay,
    Link texture,
    int modelTexture,
    ShapeKeys keys,
    Map<String, Link> textures,
    boolean originalMaterials,
    GlintTable glint,
    boolean hidden
)
{
    /** @return the outlines that are drawn here, or {@code null} when there are none */
    static OutlineGeometryTable of(OutlineGeometryTable outlines)
    {
        return outlines == null ? null : outlines.onlyStyles(OutlineGeometryRenderer::showsOverBody);
    }

    /** @return the other ones, which go around the form and are drawn before the body, or {@code null} when there are none */
    static OutlineGeometryTable around(OutlineGeometryTable outlines)
    {
        return outlines == null ? null : outlines.onlyStyles((style) -> !OutlineGeometryRenderer.showsOverBody(style));
    }

    /** @param added whether the luminous paints and the limited glows of the color modifiers are drawn over the outlines too */
    void draw(OutlineGeometryTable cubes, boolean added)
    {
        Runnable draw = () -> this.drawNow(cubes, added);
        Runnable faded = this.elements.isWhole() ? draw : () -> ShellOpacity.with(this.elements.shellOpacities(), draw);

        if (SoftReplay.isPostComposite())
        {
            VanillaFormColorPass.forcingNativePrograms(faded);
        }
        else
        {
            faded.run();
        }
    }

    private void drawNow(OutlineGeometryTable cubes, boolean added)
    {
        OutlineGeometryTable now = cubes;
        Predicate<OutlineGeometryStyle> later = this.afterFrame(cubes);

        if (later != null && this.defer(cubes.onlyStyles(later)))
        {
            now = cubes.onlyStyles(later.negate());
        }

        int mask = this.silhouette(cubes);

        if (now != null)
        {
            this.drawColor(now, added, mask);
        }

        OutlineGeometryRenderer.glow(this.model, this.stack, cubes, this.lowestOpacity(), this.texture, this.program, mask);

        if (now != null)
        {
            this.drawGlint(now, mask);
        }
    }

    private float lowestOpacity()
    {
        return this.elements.lowestShellOpacity(this.color.a);
    }

    /** @return the silhouette of the body, or 0 when nothing needs it: only the inner lines that fade and an invisible body (its depth then) do */
    private int silhouette(OutlineGeometryTable cubes)
    {
        if (!this.hidden && !cubes.hasStyle(OutlineGeometryRenderer::fades))
        {
            return 0;
        }

        int[] mask = {0};

        ModelFormShellPass.withSolidLimbs(this.hidden, () ->
            mask[0] = ModelFormShellPass.bodySilhouette(this.model, this.stack, this.overlay, this.keys, this.textures, this.originalMaterials, this.hidden));

        return mask[0];
    }

    /** The depth of the outlines and then their color, so the nearest one of a pixel is the one that is seen. */
    private void drawColor(OutlineGeometryTable cubes, boolean added, int mask)
    {
        OutlineGeometryRenderer.drawDepth(this.model, this.stack, cubes, this.texture, mask);

        if (this.elements.isWhole())
        {
            this.drawGroup(cubes, this.elements.body(), this.color.a, null, added, mask);

            return;
        }

        for (ColorElementPlans.Group group : this.elements.groups())
        {
            this.drawGroup(cubes, group.plan(), group.opacity(), cubes.stylesOf(group.membership()), added, mask);
        }
    }

    private void drawGroup(OutlineGeometryTable cubes, ColorPassPlan plan, float opacity, Predicate<OutlineGeometryStyle> only, boolean added, int mask)
    {
        Color tinted = this.color.copy();

        tinted.a = opacity;

        ColorPassPlan effects = SoftTransparencyBrightness.plan(plan, opacity);
        ModelSurfaceColorPass.Draw paint = (selected, tint, illumination) ->
            OutlineGeometryRenderer.redraw(this.model, this.stack, cubes, selected, tint, illumination, this.texture, OutlineGeometryRenderer.Redraw.PAINT, only, mask);

        if (!plan.shaderSteps().isEmpty())
        {
            ModelSurfaceColorPass.Draw first = (selected, tint, illumination) ->
                OutlineGeometryRenderer.redraw(this.model, this.stack, cubes, selected, new Color().set(1F, 1F, 1F, tint.a), illumination, this.texture, OutlineGeometryRenderer.Redraw.FIRST, only, mask);

            ColorLimbDraw.run(this.model, effects, (limbs) -> ModelSurfaceColorPass.render(limbs, this.bounds, false, this.stack, this.program, tinted, this.light, first, paint));

            return;
        }

        OutlineGeometryRenderer.drawColor(this.model, this.stack, cubes, opacity, this.light, this.texture, only, mask);

        if (added)
        {
            /* The glow that reaches the whole form is in the glow of the outlines already */
            ColorLimbDraw.run(this.model, effects, (limbs) ->
                ModelSurfaceColorPass.renderAddedPasses(new ColorPassPlan(limbs.steps().stream().filter((step) -> !ModelFormShellPass.isWholeGlow(step)).toList()), this.bounds, this.stack, this.program, tinted, paint));
        }
    }

    /** The glint of the form over the outlines, for a form whose glint waits for the ones of its pieces. */
    void drawGlint(OutlineGeometryTable cubes)
    {
        this.drawGlint(cubes, this.silhouette(cubes));
    }

    private void drawGlint(OutlineGeometryTable cubes, int mask)
    {
        /* The program of a pack that does not read the silhouette would show the glint of the faces that an invisible body hides */
        if (this.glint == null || this.hidden && VanillaFormColorPass.usesPack() && !ModelFormShellPass.packGlintMasks())
        {
            return;
        }

        Runnable draw = () -> GlintModelPass.beforeBody(() -> GlintElementViews.of(this.glint, cubes).eachShellGroup((view, layers, membership) ->
            GlintModelPass.render(view, FlatShellRoutes.shellGlint(this.elements.opacityOf(membership, this.lowestOpacity())), GlintFamily.ENTITY, this.model.model, this.stack, this.modelTexture, this.light, (selected, tint, illumination) ->
                OutlineGeometryRenderer.redraw(this.model, this.stack, cubes, selected, tint, illumination, this.texture, OutlineGeometryRenderer.Redraw.PLAIN, layers, mask))));

        if (this.model.model instanceof BOBJModel)
        {
            GlintModelPass.supportingFormUv(() -> GlintModelPass.withModelMask(draw));
        }
        else
        {
            GlintModelPass.mirroringFormUv(draw);
        }
    }

    /**
     * @return the layers that a shader pack cannot draw and wait for it to compose the frame, as the ones around the form do (see {@link ModelFormShellPass#shellColor}): all of them when they are so
     *         faint that the pack drops them, and the luminous ones when it gives them no emission; {@code null} for none
     */
    private Predicate<OutlineGeometryStyle> afterFrame(OutlineGeometryTable cubes)
    {
        if (!VanillaFormColorPass.usesPack() || SoftReplay.isPostComposite() || !this.elements.isWhole() || !this.elements.body().shaderSteps().isEmpty() || !ModelFormShellPass.canDrawAfterPack())
        {
            return null;
        }

        if (this.color.a > 0F && this.color.a < ModelFormShellPass.PACK_ALPHA_TEST && FlatShellRoutes.faintAfterFrame())
        {
            return (style) -> true;
        }

        return cubes.hasLuminous() && !OutlineGeometryRenderer.packEmission() ? OutlineGeometryStyle::luminous : null;
    }

    /** @return whether the outlines were queued to be drawn after the pack composed the frame, with the programs of the mod and the pose of now */
    private boolean defer(OutlineGeometryTable cubes)
    {
        Consumer<Runnable> pose = ModelFormShellPass.poseOf(this.model);

        if (pose == null)
        {
            return false;
        }

        ModelFormCubeShells kept = new ModelFormCubeShells(this.model, SoftFlatDraw.copyOf(this.stack), this.elements, this.bounds, this.program, this.color.copy(), this.light, this.overlay, this.texture,
            this.modelTexture, this.keys.copy(), this.textures, this.originalMaterials, this.glint, this.hidden);

        return SoftFlatDraw.deferPostComposite(false, false, true, () -> SoftFlatDraw.eyeDistanceSq(kept.stack), () -> pose.accept(() -> VanillaFormColorPass.forcingNativePrograms(() ->
        {
            GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

            gameRenderer.getLightmapTextureManager().enable();
            gameRenderer.getOverlayTexture().setupOverlayColor();

            try
            {
                int mask = kept.silhouette(cubes);

                kept.drawColor(cubes, false, mask);
                GlintModelPass.forcingOwnProgram(() -> kept.drawGlint(cubes, mask));
            }
            finally
            {
                RenderSystem.setShaderTexture(3, 0);
                gameRenderer.getOverlayTexture().teardownOverlayColor();
                gameRenderer.getLightmapTextureManager().disable();
            }
        })));
    }
}
