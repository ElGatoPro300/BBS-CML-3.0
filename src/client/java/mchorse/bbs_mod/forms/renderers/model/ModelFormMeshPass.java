package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparencyBrightness;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.model.scene.SceneModel;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorLimbDraw;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintElementViews;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatShellRoutes;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBoneTextures;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGradientAnchor;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellOpacity;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.MaterialUniformScope;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Builds the mesh draw closures (body, color passes, shell passes, glint passes, and depth stamp)
 * executed live or replayed by {@link ModelFormSoftDraw}.
 */
final class ModelFormMeshPass
{
    private final ModelFormShellPass shellPass;

    ModelFormMeshPass(ModelFormShellPass shellPass)
    {
        this.shellPass = shellPass;
    }

    /** The body of the form drawn with the normal and specular intensity of its materials set in the program that draws it. */
    private static void renderBody(ModelInstance model, MatrixStack stack, Supplier<ShaderProgram> selected, Color tint, int illumination, int overlay, StencilMap stencilMap, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, MaterialDrawSettings materials)
    {
        try (MaterialUniformScope scope = new MaterialUniformScope(selected.get(), materials.normal(), materials.specular()))
        {
            model.render(stack, selected, tint, illumination, overlay, stencilMap, shapeKeys, textures, originalMaterials, materials);
        }
    }

    /** The body of the form for its glint, which is cut by the texture of the form. The meshes of a scene have an image each, and say it themselves. */
    private static void renderGlintBody(ModelInstance model, MatrixStack stack, Supplier<ShaderProgram> selected, Color tint, int illumination, int overlay, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, MaterialDrawSettings materials)
    {
        if (model.model instanceof SceneModel)
        {
            model.render(stack, selected, tint, illumination, overlay, null, shapeKeys, textures, originalMaterials, materials);
        }
        else
        {
            model.render(stack, selected, tint, illumination, overlay, null, shapeKeys, Map.of(), false);
        }
    }

    /** The mesh without colour effects, used as the depth-only stamp of several soft bones. */
    Runnable stampDraw(ModelInstance model, MatrixStack newStack, Supplier<ShaderProgram> program, Color color, int light, int overlay, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, MaterialDrawSettings materials)
    {
        return () -> model.render(newStack, program, color, light, overlay, null, shapeKeys, textures, originalMaterials, materials);
    }

    /** The images the body of a form is drawn with, for its outline (Geometry). */
    static OutlineBoneTextures.Images imagesOf(ModelInstance model, Map<String, Link> textures, boolean originalMaterials, Link form, MaterialDrawSettings materials)
    {
        List<Link> meshes = model.model instanceof SceneModel scene ? scene.getMeshImages(textures, originalMaterials, materials) : List.of();

        return new OutlineBoneTextures.Images(textures, meshes, form, materials);
    }

    /** The draw of the mesh, with the images of the form known to the outline (Geometry) while it runs (see OutlineBoneTextures). */
    ModelFormSoftDraw.MeshDraw meshDraw(ModelInstance model, MatrixStack newStack, Supplier<ShaderProgram> program, Color color, int light, int overlay, StencilMap stencilMap, ColorPassPlan colorPlan, ColorBounds colorBounds, GlintTable glintTable, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, OutlineGeometryTable outlineTable, Link shellTexture, ColorElementPlans elements, MaterialDrawSettings materials)
    {
        OutlineGroupShells.Frame group = outlineTable == null ? null : OutlineGroupShells.current();
        ModelFormSoftDraw.MeshDraw body = this.meshDrawBody(model, newStack, program, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys, textures, originalMaterials, outlineTable, shellTexture, elements, materials);
        ModelFormSoftDraw.MeshDraw inner = outlineTable == null ? body : (geometry) ->
        {
            Runnable draw = body.wrap(geometry);

            return () -> OutlineBoneTextures.with(imagesOf(model, textures, originalMaterials, shellTexture, materials), draw);
        };

        OutlineGradientAnchor anchor = outlineTable == null ? null : OutlineGradientAnchor.current();

        if (group == null && anchor == null)
        {
            return inner;
        }

        return (geometry) ->
        {
            Runnable draw = inner.wrap(geometry);

            return () -> OutlineGradientAnchor.with(anchor, () ->
            {
                if (group == null)
                {
                    draw.run();
                }
                else
                {
                    OutlineGroupShells.within(group, draw);
                }
            });
        };
    }

    private ModelFormSoftDraw.MeshDraw meshDrawBody(ModelInstance model, MatrixStack newStack, Supplier<ShaderProgram> program, Color color, int light, int overlay, StencilMap stencilMap, ColorPassPlan colorPlan, ColorBounds colorBounds, GlintTable glintTable, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, OutlineGeometryTable outlineTable, Link shellTexture, ColorElementPlans elements, MaterialDrawSettings materials)
    {
        boolean bodyOff = this.shellPass.bodyHidden;
        boolean splitColor = outlineTable != null && !elements.isWhole();

        ModelFormSoftDraw.MeshDraw whole = (geometry) -> () ->
            this.runMeshDraw(geometry, model, newStack, program, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys, textures, originalMaterials, outlineTable, shellTexture, elements, materials, bodyOff, splitColor);

        ModelFormSoftDraw.MeshDraw result = !splitColor ? whole : (geometry) ->
        {
            Runnable draw = whole.wrap(geometry);

            return () -> ShellOpacity.with(elements.shellOpacities(), draw);
        };

        /* The draw may be replayed from a queue, when the flags of the form are not set any more: they are put back for its duration */
        return (geometry) ->
        {
            Runnable draw = result.wrap(geometry);

            return () ->
            {
                boolean previous = this.shellPass.bodyHidden;

                this.shellPass.bodyHidden = bodyOff;

                try
                {
                    ModelFormShellPass.withSolidLimbs(bodyOff, draw);
                }
                finally
                {
                    this.shellPass.bodyHidden = previous;
                }
            };
        };
    }

    private void runMeshDraw(UnaryOperator<Runnable> geometry, ModelInstance model, MatrixStack newStack, Supplier<ShaderProgram> program, Color color, int light, int overlay, StencilMap stencilMap, ColorPassPlan colorPlan, ColorBounds colorBounds, GlintTable glintTable, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, OutlineGeometryTable outlineTable, Link shellTexture, ColorElementPlans elements, MaterialDrawSettings materials, boolean bodyOff, boolean splitColor)
    {
        /* From a queue, other forms of the model may have been drawn since */
        if (outlineTable != null)
        {
            model.poseMeshHulls(shapeKeys);
        }

        List<ColorElementPlans.Group> groups = elements.groups();
        float shellAlpha = elements.lowestShellOpacity(color.a);
        boolean anyColoured = groups.stream().anyMatch((group) -> !group.plan().shaderSteps().isEmpty());
        boolean anyPlain = groups.stream().anyMatch((group) -> group.plan().shaderSteps().isEmpty());
        boolean shellPlain = splitColor ? !anyColoured : colorPlan.shaderSteps().isEmpty();

        int modelTexture = ShaderDrawScope.getShaderTexture(0);

        ModelSurfaceColorPass.Draw draw = (selected, tint, illumination) -> geometry.apply(() ->
        {
            if (!bodyOff)
            {
                renderBody(model, newStack, selected, tint, illumination, overlay, stencilMap, shapeKeys, textures, originalMaterials, materials);
            }
        }).run();

        if (stencilMap == null && colorPlan.isHaloOnly())
        {
            if (!BBSRendering.isIrisShadowPass())
            {
                ColorLimbDraw.run(model, colorPlan.glowOnly(), (plan) -> ModelSurfaceColorPass.renderAddedPasses(plan, colorBounds, newStack, program, color, draw));
            }

            return;
        }

        if (stencilMap != null || BBSRendering.isIrisShadowPass())
        {
            ModelSurfaceColorPass.render(colorPlan, colorBounds, stencilMap != null, newStack, program, color, light, draw);

            return;
        }

        if (SoftReplay.isSurfacesOnly())
        {
            this.renderSurfacesOnly(geometry, model, newStack, program, color, light, overlay, colorPlan, colorBounds, glintTable, shapeKeys, textures, originalMaterials, materials, modelTexture, draw);

            OutlineGeometryTable overBody = ModelFormCubeShells.of(resolveShellsWithGlow(outlineTable, colorPlan, groups, outlineTable != null && shellPlain, splitColor));

            if (overBody != null)
            {
                new ModelFormCubeShells(model, newStack, elements, colorBounds, program, color, light, overlay, shellTexture, modelTexture, shapeKeys, textures, originalMaterials, glintTable, bodyOff).draw(overBody, true);
            }

            return;
        }

        if (SoftTransparencyBrightness.isOnly())
        {
            ColorPassPlan glows = SoftTransparencyBrightness.isOnlyGlow() ? colorPlan.glowOnly() : ColorPassPlan.EMPTY;

            ColorLimbDraw.run(model, SoftTransparencyBrightness.plan(glows, color.a), (plan) -> ModelSurfaceColorPass.renderAddedPasses(plan, colorBounds, newStack, program, color, draw));

            return;
        }

        if (SoftGlintDefer.isOnly())
        {
            this.renderGlintOnly(model, newStack, color, light, overlay, glintTable, shapeKeys, textures, originalMaterials, ModelFormCubeShells.around(outlineTable), shellTexture, elements, shellAlpha, modelTexture);

            OutlineGeometryTable overBody = ModelFormCubeShells.of(outlineTable);

            if (overBody != null)
            {
                new ModelFormCubeShells(model, newStack, elements, colorBounds, program, color, light, overlay, shellTexture, modelTexture, shapeKeys, textures, originalMaterials, glintTable, false).drawGlint(overBody);
            }

            return;
        }

        boolean shellFirst = outlineTable != null && shellPlain && SoftReplay.drawsShell() && SoftReplay.drawsLive();
        OutlineGeometryTable outlines = resolveShellsWithGlow(outlineTable, colorPlan, groups, shellFirst, splitColor);
        /* The outlines around every cube are drawn after the body; the ones around the form, which the body paints over, before it (null when there are none) */
        OutlineGeometryTable cubes = SoftReplay.drawsOverBody() ? ModelFormCubeShells.of(outlines) : null;
        OutlineGeometryTable shells = ModelFormCubeShells.around(outlines);

        int[] firstMask = {0};
        int[] shellMask = {0};
        IntSupplier hiddenBy = () -> shellMask[0] != 0 ? shellMask[0] : firstMask[0];

        ModelSurfaceColorPass.Draw added = shells == null || !SoftReplay.drawsLive() ? draw : shellFirst || splitColor ? draw
            : (selected, tint, illumination) ->
            geometry.apply(() ->
            {
                if (!bodyOff)
                {
                    renderBody(model, newStack, selected, tint, illumination, overlay, stencilMap, shapeKeys, textures, originalMaterials, materials);
                }

                ModelFormShellPass.withBodyMask(selected, hiddenBy.getAsInt(), () ->
                    OutlineGeometryRenderer.redraw(model, newStack, shells, selected, tint, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PAINT, null, hiddenBy.getAsInt()));
            }).run();
        ModelSurfaceColorPass.Draw shellOnly = (selected, tint, illumination) ->
            geometry.apply(() -> ModelFormShellPass.withBodyMask(selected, hiddenBy.getAsInt(), () ->
                OutlineGeometryRenderer.redraw(model, newStack, shells, selected, tint, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PAINT, null, hiddenBy.getAsInt()))).run();

        AtomicReference<Runnable> glintFirst = new AtomicReference<>();
        ModelSurfaceColorPass.Draw first = shells == null || shellPlain || !SoftReplay.drawsShell() || splitColor ? draw : (selected, tint, illumination) ->
            geometry.apply(() ->
            {
                ModelFormShellPass.withBodyMask(selected, firstMask[0], () ->
                    OutlineGeometryRenderer.redraw(model, newStack, shells, selected, new Color().set(1F, 1F, 1F, tint.a), illumination, shellTexture, OutlineGeometryRenderer.Redraw.FIRST, null, firstMask[0]));

                Runnable overOutline = glintFirst.get();

                if (overOutline != null)
                {
                    overOutline.run();
                }

                if (!bodyOff)
                {
                    renderBody(model, newStack, selected, tint, illumination, overlay, stencilMap, shapeKeys, textures, originalMaterials, materials);
                }
            }).run();

        Function<ColorElementPlans.Group, ModelSurfaceColorPass.Draw> shellFirstDraw = (group) -> (selected, tint, illumination) ->
            geometry.apply(() -> ModelFormShellPass.withBodyMask(selected, firstMask[0], () ->
                OutlineGeometryRenderer.redraw(model, newStack, shells, selected, new Color().set(1F, 1F, 1F, tint.a), illumination, shellTexture, OutlineGeometryRenderer.Redraw.FIRST, shells.stylesOf(group.membership()), firstMask[0]))).run();
        Function<ColorElementPlans.Group, ModelSurfaceColorPass.Draw> shellOnlyDraw = (group) -> (selected, tint, illumination) ->
            geometry.apply(() -> ModelFormShellPass.withBodyMask(selected, hiddenBy.getAsInt(), () ->
                OutlineGeometryRenderer.redraw(model, newStack, shells, selected, tint, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PAINT, shells.stylesOf(group.membership()), hiddenBy.getAsInt()))).run();

        AtomicReference<Predicate<OutlineGeometryStyle>> liveLayers = new AtomicReference<>();

        if (shells != null && SoftReplay.drawsShell() && (splitColor ? anyPlain : shellPlain))
        {
            this.renderShellColorPass(model, newStack, shells, groups, shellAlpha, color.a, light, shellTexture, overlay, shapeKeys, textures, originalMaterials, glintTable, splitColor, shellMask, liveLayers);
        }

        if (shellFirst)
        {
            OutlineGeometryRenderer.glow(model, newStack, shells, shellAlpha, shellTexture, program, hiddenBy.getAsInt());
        }

        boolean shellGlint = shells != null && glintTable != null && SoftReplay.drawsShell();

        if (shellGlint)
        {
            this.renderShellGlint(model, newStack, shells, elements, shellAlpha, light, shellTexture, overlay, shapeKeys, textures, originalMaterials, glintTable, modelTexture, splitColor, shellPlain, firstMask, shellMask, liveLayers, glintFirst);
        }

        if (shells != null && !shellPlain && SoftReplay.drawsShell() && (bodyOff || shellAlpha < 1F || color.a < 1F || ModelFormShellPass.translucentBones(model) || OutlineGroupShells.usesPremask()))
        {
            firstMask[0] = ModelFormShellPass.bodySilhouette(model, newStack, overlay, shapeKeys, textures, originalMaterials);
        }

        if (splitColor && shells != null)
        {
            this.renderSplitColorBeforeBody(model, newStack, program, color, light, colorBounds, groups, shellFirstDraw, shellOnlyDraw, glintFirst);
        }

        ColorLimbDraw.run(model, SoftTransparencyBrightness.plan(colorPlan, color.a), (plan) ->
        {
            if (shellFirst && !splitColor)
            {
                ModelSurfaceColorPass.renderAddedPasses(new ColorPassPlan(plan.steps().stream().filter((step) -> !ModelFormShellPass.isWholeGlow(step)).toList()), colorBounds, newStack, program, color, shellOnly);
            }

            ModelSurfaceColorPass.render(plan, colorBounds, false, newStack, program, color, light, first, added);
        });

        if (splitColor && shells != null && SoftReplay.drawsLive())
        {
            for (ColorElementPlans.Group group : groups)
            {
                if (!group.plan().shaderSteps().isEmpty())
                {
                    Color groupTint = color.copy();

                    groupTint.a = group.opacity();

                    ColorLimbDraw.run(model, SoftTransparencyBrightness.plan(group.plan(), group.opacity()), (plan) ->
                        ModelSurfaceColorPass.renderAddedPasses(plan, colorBounds, newStack, program, groupTint, shellOnlyDraw.apply(group)));
                }
            }
        }

        Runnable shellDepth = () -> this.renderShellDepth(model, newStack, program, shells, shellTexture, shellAlpha, bodyOff, shellFirst, hiddenBy.getAsInt());

        if (!shellGlint && cubes == null)
        {
            shellDepth.run();
        }

        this.renderBodyGlint(geometry, model, newStack, color, light, overlay, glintTable, shapeKeys, textures, originalMaterials, materials, shells, shellTexture, elements, shellAlpha, modelTexture, bodyOff, shellGlint);

        if (cubes != null)
        {
            new ModelFormCubeShells(model, newStack, elements, colorBounds, program, color, light, overlay, shellTexture, modelTexture, shapeKeys, textures, originalMaterials, glintTable, bodyOff).draw(cubes, SoftReplay.drawsLive());
        }

        if (shellGlint || cubes != null)
        {
            shellDepth.run();
        }
    }

    private static OutlineGeometryTable resolveShellsWithGlow(OutlineGeometryTable outlineTable, ColorPassPlan colorPlan, List<ColorElementPlans.Group> groups, boolean shellFirst, boolean splitColor)
    {
        float glowIntensity = 0F;
        float glowRadius = 0F;
        float[] glowColor = new float[3];

        for (ColorPassPlan.Step step : shellFirst && !splitColor ? colorPlan.passes(ColorPassPlan.Kind.GLOW) : List.<ColorPassPlan.Step>of())
        {
            if (ModelFormShellPass.isWholeGlow(step))
            {
                glowIntensity += step.d();
                glowRadius = Math.max(glowRadius, step.e());
                glowColor[0] += step.a() * step.d();
                glowColor[1] += step.b() * step.d();
                glowColor[2] += step.c() * step.d();
            }
        }

        if (splitColor && SoftReplay.drawsShell() && SoftReplay.drawsLive())
        {
            return ModelFormShellPass.groupGlows(outlineTable, groups);
        }

        return glowIntensity > 0F ? outlineTable.withExtraGlow(glowIntensity, glowRadius, ModelFormShellPass.packTint(glowColor, glowIntensity)) : outlineTable;
    }

    private void renderSurfacesOnly(UnaryOperator<Runnable> geometry, ModelInstance model, MatrixStack newStack, Supplier<ShaderProgram> program, Color color, int light, int overlay, ColorPassPlan colorPlan, ColorBounds colorBounds, GlintTable glintTable, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, MaterialDrawSettings materials, int modelTexture, ModelSurfaceColorPass.Draw draw)
    {
        ColorLimbDraw.run(model, SoftTransparencyBrightness.plan(colorPlan, color.a), (plan) ->
            ModelSurfaceColorPass.render(plan, colorBounds, false, newStack, program, color, light, draw, draw));

        if (glintTable != null)
        {
            Runnable nearGlint = () -> GlintModelPass.render(GlintElementViews.baseOf(glintTable), color.a, GlintFamily.ENTITY, model.model, newStack, modelTexture, light, (selected, tint, illumination) ->
                geometry.apply(() -> renderGlintBody(model, newStack, selected, tint, illumination, overlay, shapeKeys, textures, originalMaterials, materials)).run());

            if (model.model instanceof BOBJModel)
            {
                GlintModelPass.supportingFormUv(nearGlint);
            }
            else
            {
                GlintModelPass.mirroringFormUv(nearGlint);
            }
        }
    }

    private void renderGlintOnly(ModelInstance model, MatrixStack newStack, Color color, int light, int overlay, GlintTable glintTable, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, OutlineGeometryTable outlineTable, Link shellTexture, ColorElementPlans elements, float shellAlpha, int modelTexture)
    {
        if (outlineTable == null)
        {
            return;
        }

        int hidden = ModelFormShellPass.bodySilhouette(model, newStack, overlay, shapeKeys, textures, originalMaterials);
        GlintElementViews onShells = GlintElementViews.of(glintTable, outlineTable);
        Runnable onOutline = () -> onShells.eachShellGroup((view, layers, membership) -> GlintModelPass.render(view, FlatShellRoutes.shellGlint(elements.opacityOf(membership, shellAlpha)), GlintFamily.ENTITY, model.model, newStack, modelTexture, light, (selected, tint, illumination) ->
            OutlineGeometryRenderer.redraw(model, newStack, outlineTable, selected, tint, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PLAIN, layers, hidden)));

        if (hidden != 0 && !VanillaFormColorPass.usesPack())
        {
            GlintModelPass.withBodyMask(hidden, () -> GlintModelPass.mirroringFormUv(onOutline));
        }
        else
        {
            GlintModelPass.mirroringFormUv(onOutline);
        }
    }

    private void renderShellColorPass(ModelInstance model, MatrixStack newStack, OutlineGeometryTable shells, List<ColorElementPlans.Group> groups, float shellAlpha, float bodyAlpha, int light, Link shellTexture, int overlay, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, GlintTable glintTable, boolean splitColor, int[] shellMask, AtomicReference<Predicate<OutlineGeometryStyle>> liveLayers)
    {
        Runnable pass = () ->
        {
            if (!splitColor)
            {
                liveLayers.set(this.shellPass.shellColor(model, newStack, shells, shellAlpha, bodyAlpha, light, shellTexture, overlay, shapeKeys, textures, originalMaterials, glintTable, shellMask));

                return;
            }

            List<Predicate<OutlineGeometryStyle>> limits = new ArrayList<>();
            List<Predicate<OutlineGeometryStyle>> lives = new ArrayList<>();

            for (ColorElementPlans.Group group : groups)
            {
                if (group.plan().shaderSteps().isEmpty())
                {
                    Predicate<OutlineGeometryStyle> only = shells.stylesOf(group.membership());
                    int[] mask = {0};

                    limits.add(only);
                    lives.add(this.shellPass.shellColor(model, newStack, shells, group.opacity(), bodyAlpha, light, shellTexture, overlay, shapeKeys, textures, originalMaterials, glintTable, mask, only));
                    shellMask[0] = mask[0] != 0 ? mask[0] : shellMask[0];
                }
            }

            liveLayers.set((style) ->
            {
                for (int i = 0; i < limits.size(); i++)
                {
                    if (limits.get(i).test(style))
                    {
                        return lives.get(i).test(style);
                    }
                }

                return true;
            });
        };

        if (SoftReplay.isPostComposite())
        {
            VanillaFormColorPass.forcingNativePrograms(pass);
        }
        else
        {
            pass.run();
        }
    }

    private void renderShellGlint(ModelInstance model, MatrixStack newStack, OutlineGeometryTable shells, ColorElementPlans elements, float shellAlpha, int light, Link shellTexture, int overlay, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, GlintTable glintTable, int modelTexture, boolean splitColor, boolean shellPlain, int[] firstMask, int[] shellMask, AtomicReference<Predicate<OutlineGeometryStyle>> liveLayers, AtomicReference<Runnable> glintFirst)
    {
        boolean[] shellGlintDeferred = {false};
        GlintElementViews overShells = GlintElementViews.of(glintTable, shells);
        /* Under a pack the silhouette reaches the glint through the scope withBodyMask below, in a texture unit of its own. The redraw must not also set it as its argument: that puts it in the unit of the
         * mask by alpha of the glint (GlintAlphaMask), which then reads the silhouette in place of the texture of the model and discards the whole glint of the outline of a soft form */
        Runnable glintOver = () -> GlintModelPass.beforeBody(() -> overShells.eachShellGroup((view, layers, membership) -> GlintModelPass.render(view, FlatShellRoutes.shellGlint(elements.opacityOf(membership, shellAlpha)), GlintFamily.ENTITY, model.model, newStack, modelTexture, light, (selected, tint, illumination) ->
            OutlineGeometryRenderer.redraw(model, newStack, shells, selected, tint, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PLAIN, GlintElementViews.both(liveLayers.get(), layers), VanillaFormColorPass.usesPack() ? 0 : shellMask[0] != 0 ? shellMask[0] : firstMask[0]))));
        Runnable glintShell = () ->
        {
            int hidden = shellMask[0] != 0 ? shellMask[0] : firstMask[0];

            if (hidden != 0 && (!VanillaFormColorPass.usesPack() || ModelFormShellPass.packGlintMasks()))
            {
                GlintModelPass.withBodyMask(hidden, glintOver);
            }
            else if (hidden != 0 && (shellGlintDeferred[0] || this.shellPass.deferShellGlint(model, newStack, overlay, shapeKeys, textures, originalMaterials, firstMask, shellMask, glintOver)))
            {
                shellGlintDeferred[0] = true;
            }
            else
            {
                glintOver.run();
            }
        };
        Runnable overOutline;

        if (model.model instanceof BOBJModel)
        {
            overOutline = () -> GlintModelPass.supportingFormUv(() -> GlintModelPass.withModelMask(glintShell));
        }
        else
        {
            overOutline = () -> GlintModelPass.mirroringFormUv(glintShell);
        }

        if (!splitColor && shellPlain)
        {
            overOutline.run();
        }
        else
        {
            glintFirst.set(overOutline);
        }
    }

    private void renderSplitColorBeforeBody(ModelInstance model, MatrixStack newStack, Supplier<ShaderProgram> program, Color color, int light, ColorBounds colorBounds, List<ColorElementPlans.Group> groups, Function<ColorElementPlans.Group, ModelSurfaceColorPass.Draw> shellFirstDraw, Function<ColorElementPlans.Group, ModelSurfaceColorPass.Draw> shellOnlyDraw, AtomicReference<Runnable> glintFirst)
    {
        for (ColorElementPlans.Group group : groups)
        {
            Color groupTint = color.copy();

            groupTint.a = group.opacity();

            boolean coloured = !group.plan().shaderSteps().isEmpty();

            ColorLimbDraw.run(model, SoftTransparencyBrightness.plan(group.plan(), group.opacity()), (plan) ->
            {
                if (coloured && SoftReplay.drawsShell())
                {
                    ModelSurfaceColorPass.render(plan.shaderSteps(), colorBounds, false, newStack, program, groupTint, light, shellFirstDraw.apply(group), shellFirstDraw.apply(group));
                }

                if (!coloured && SoftReplay.drawsShell() && SoftReplay.drawsLive())
                {
                    ModelSurfaceColorPass.renderAddedPasses(new ColorPassPlan(plan.steps().stream().filter((step) -> !ModelFormShellPass.isWholeGlow(step)).toList()), colorBounds, newStack, program, groupTint, shellOnlyDraw.apply(group));
                }
            });
        }

        Runnable overShell = glintFirst.get();

        if (overShell != null)
        {
            overShell.run();
        }
    }

    private void renderShellDepth(ModelInstance model, MatrixStack newStack, Supplier<ShaderProgram> program, OutlineGeometryTable shells, Link shellTexture, float shellAlpha, boolean bodyOff, boolean shellFirst, int rim)
    {
        if (shells == null || !SoftReplay.drawsLive())
        {
            return;
        }

        if (!SoftReplay.isReplaying() && SoftOpacityPolicy.classify(shellAlpha) == SoftClass.OPAQUE)
        {
            if (!bodyOff)
            {
                OutlineGeometryRenderer.drawDepth(model, newStack, shells, shellTexture, OutlineGroupShells.premask());
            }
            else if (rim != 0 && !VanillaFormColorPass.usesPack())
            {
                OutlineGeometryRenderer.drawDepth(model, newStack, shells, shellTexture, rim);
            }
        }

        if (!shellFirst)
        {
            OutlineGeometryRenderer.glow(model, newStack, shells, shellAlpha, shellTexture, program, rim);
        }
    }

    private void renderBodyGlint(UnaryOperator<Runnable> geometry, ModelInstance model, MatrixStack newStack, Color color, int light, int overlay, GlintTable glintTable, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, MaterialDrawSettings materials, OutlineGeometryTable shells, Link shellTexture, ColorElementPlans elements, float shellAlpha, int modelTexture, boolean bodyOff, boolean shellGlint)
    {
        if (bodyOff)
        {
            return;
        }

        boolean shellInGlint = shells != null && SoftReplay.drawsLive() && !shellGlint;
        GlintElementViews views = GlintElementViews.of(glintTable, shellInGlint ? shells : null);
        Runnable glint = views.isWhole() ? () -> GlintModelPass.render(glintTable, color.a, GlintFamily.ENTITY, model.model, newStack, modelTexture, light, (selected, tint, illumination) ->
            geometry.apply(() ->
            {
                renderGlintBody(model, newStack, selected, tint, illumination, overlay, shapeKeys, textures, originalMaterials, materials);

                if (shellInGlint)
                {
                    OutlineGeometryRenderer.redraw(model, newStack, shells, selected, tint, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PLAIN);
                }
            }).run())
            : () ->
            {
                GlintModelPass.render(views.base(), color.a, GlintFamily.ENTITY, model.model, newStack, modelTexture, light, (selected, tint, illumination) ->
                    geometry.apply(() -> renderGlintBody(model, newStack, selected, tint, illumination, overlay, shapeKeys, textures, originalMaterials, materials)).run());

                if (shellInGlint)
                {
                    views.eachShellGroup((view, layers, membership) -> GlintModelPass.render(view, FlatShellRoutes.shellGlint(elements.opacityOf(membership, shellAlpha)), GlintFamily.ENTITY, model.model, newStack, modelTexture, light, (selected, tint, illumination) ->
                        geometry.apply(() -> OutlineGeometryRenderer.redraw(model, newStack, shells, selected, tint, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PLAIN, layers)).run()));
                }
            };

        if (model.model instanceof BOBJModel)
        {
            GlintModelPass.supportingFormUv(glint);
        }
        else
        {
            GlintModelPass.mirroringFormUv(glint);
        }
    }
}
