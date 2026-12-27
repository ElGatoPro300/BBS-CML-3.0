package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparencyBrightness;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.model.scene.SceneModel;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorLimbDraw;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackBodyMask;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintElementViews;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatShellRoutes;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBoneTextures;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellOpacity;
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
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Outline (Geometry) shell passes, body silhouette masking, and deferred post-composite shell/glint routing
 * used by {@link ModelFormDrawPipeline} and {@link ModelFormMeshPass}.
 */
final class ModelFormShellPass
{
    /** The opacity under which the program of a shader pack discards what it draws (measured in game with Complementary: a form is gone under about #28, 0.157; with a margin). */
    static final float PACK_ALPHA_TEST = 0.17F;

    /** Whether the silhouette of the body is made with every limb opaque (the body is hidden: the alphas of its limbs are not what the shells are hidden by). Render thread only. */
    private static boolean solidLimbs;

    /** Whether the draw in progress leaves the body out because it has no opacity while its shells show. */
    boolean bodyHidden;

    static void withSolidLimbs(boolean solid, Runnable action)
    {
        boolean previous = solidLimbs;

        solidLimbs = solid;

        try
        {
            action.run();
        }
        finally
        {
            solidLimbs = previous;
        }
    }

    /** The average color of the glows (each weighted by its intensity, summed in {@code weighted}), packed RGB. */
    static int packTint(float[] weighted, float intensity)
    {
        int r = Math.round(Math.max(0F, Math.min(1F, weighted[0] / intensity)) * 255F);
        int g = Math.round(Math.max(0F, Math.min(1F, weighted[1] / intensity)) * 255F);
        int b = Math.round(Math.max(0F, Math.min(1F, weighted[2] / intensity)) * 255F);

        return r << 16 | g << 8 | b;
    }

    /** Whether a step is a glow that lights the whole form (no mask, no limbs) with a positive intensity: the outline makes it with its own glow. */
    static boolean isWholeGlow(ColorPassPlan.Step step)
    {
        return step.kind() == ColorPassPlan.Kind.GLOW && step.d() > 0F && step.masks().isEmpty() && step.limbs().isEmpty();
    }

    /** The glow of the color modifiers that reach the whole form, which a group of shells makes with the glow of its own layers: added to each group whose plan has no effect of the shader. */
    static OutlineGeometryTable groupGlows(OutlineGeometryTable table, List<ColorElementPlans.Group> groups)
    {
        OutlineGeometryTable result = table;

        for (ColorElementPlans.Group group : groups)
        {
            if (!group.plan().shaderSteps().isEmpty())
            {
                continue;
            }

            float intensity = 0F;
            float radius = 0F;
            float[] glowColor = new float[3];

            for (ColorPassPlan.Step step : group.plan().passes(ColorPassPlan.Kind.GLOW))
            {
                if (isWholeGlow(step))
                {
                    intensity += step.d();
                    radius = Math.max(radius, step.e());
                    glowColor[0] += step.a() * step.d();
                    glowColor[1] += step.b() * step.d();
                    glowColor[2] += step.c() * step.d();
                }
            }

            if (intensity > 0F)
            {
                result = result.withExtraGlow(intensity, radius, packTint(glowColor, intensity), group.membership());
            }
        }

        return result;
    }

    /**
     * Whether a BOBJ model has a bone that is translucent while the form is not (the alpha of a bone of the pose): the form is then drawn in the soft queue
     * and its body does not paint over the faces of the outline that must stay hidden, as a translucent form does not.
     */
    static boolean translucentBones(ModelInstance model)
    {
        if (model.model instanceof Model cubic)
        {
            /* A limb of a cubic model with an opacity of its own (a Color Alpha in Limb scope, a pose): the faces of the outline inside it show through it unless the silhouette of the body hides them,
             * as for a translucent form */
            for (ModelGroup group : cubic.getAllGroups())
            {
                if (group.visible && (!group.cubes.isEmpty() || !group.meshes.isEmpty()) && group.color.a < 1F)
                {
                    return true;
                }
            }

            return false;
        }

        return model.model instanceof BOBJModel bobj && bobj.getVaos().stream().anyMatch((vao) -> vao.updateVertexAlpha() < 1F);
    }

    /** @return whether the model has geometry and every limb that has it has no opacity (the form alpha times the one of the limb) */
    static boolean everyLimbHidden(ModelInstance model, float formAlpha)
    {
        if (model.model instanceof BOBJModel bobj)
        {
            List<BOBJModelVAO> vaos = bobj.getVaos();

            /* The alphas of the bones are in the vertices: the update reads the pose of now */
            vaos.forEach(BOBJModelVAO::updateVertexAlpha);

            return !vaos.isEmpty() && vaos.stream().allMatch(BOBJModelVAO::isEveryVertexHidden);
        }

        if (!(model.model instanceof Model cubic))
        {
            return false;
        }

        boolean any = false;

        for (ModelGroup group : cubic.getAllGroups())
        {
            if (!group.visible || (group.cubes.isEmpty() && group.meshes.isEmpty()))
            {
                continue;
            }

            any = true;

            if (SoftOpacityPolicy.classifyBone(formAlpha, group.color.a) != SoftClass.HIDDEN)
            {
                return false;
            }
        }

        return any;
    }

    static int bodySilhouette(ModelInstance model, MatrixStack stack, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials)
    {
        return bodySilhouette(model, stack, overlay, keys, textures, originalMaterials, false);
    }

    /** @param depth whether the depth of the body is needed too (see {@link OutlineBodyMask#depthOf}) */
    static int bodySilhouette(ModelInstance model, MatrixStack stack, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, boolean depth)
    {
        /* A form of a group hides its shells where any body of the group is, not only its own */
        int union = OutlineGroupShells.premask(depth);

        if (union != 0)
        {
            return union;
        }

        int[] silhouette = {0};
        Runnable draw = () -> silhouette[0] = OutlineBodyMask.render(() -> withCulling(model, () ->
            model.render(stack, BBSShaders::getModel, new Color().set(1F, 1F, 1F, 1F), LightmapTextureManager.MAX_LIGHT_COORDINATE, overlay, null, keys, textures, originalMaterials, silhouetteMaterials())), depth);

        if (!VanillaFormColorPass.usesPack())
        {
            draw.run();

            return silhouette[0];
        }

        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;
        int overlaySlot = RenderSystem.getShaderTexture(1);
        int lightmapSlot = RenderSystem.getShaderTexture(2);

        gameRenderer.getLightmapTextureManager().enable();
        gameRenderer.getOverlayTexture().setupOverlayColor();

        try
        {
            VanillaFormColorPass.forcingNativePrograms(draw);
        }
        finally
        {
            RenderSystem.setShaderTexture(1, overlaySlot);
            RenderSystem.setShaderTexture(2, lightmapSlot);
        }

        return silhouette[0];
    }

    /** Runs a draw of the outline with the silhouette of the body set in the program it is given (when that program reads one), and puts it back. */
    static void withBodyMask(Supplier<ShaderProgram> selected, int mask, Runnable draw)
    {
        ShaderProgram program = mask != 0 ? selected.get() : null;
        GlUniform uniform = program == null ? null : program.getUniform("UseBodyMask");

        if (uniform == null)
        {
            draw.run();

            return;
        }

        int previous = RenderSystem.getShaderTexture(3);

        RenderSystem.setShaderTexture(3, mask);
        uniform.set(1);

        try
        {
            draw.run();
        }
        finally
        {
            uniform.set(0);
            RenderSystem.setShaderTexture(3, previous);
        }
    }

    /** @return whether the glint program of the pack reads the silhouette of the body (it was patched): the glint over the shells then stays in the pass of the pack, behind the mask */
    static boolean packGlintMasks()
    {
        return VanillaFormColorPass.usesPack() && PackBodyMask.supports(BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ARMOR_ENTITY_GLINT));
    }

    /**
     * The pose a draw made later (the queue after the shader pack) has to put back before it draws, as a function that runs the draw with it: the groups of a cubic model, the bones of a
     * BOBJ one (the armature is shared by every form that uses the model); {@code null} for another kind of model. The shape keys and the images of the form go with it, for its outline.
     */
    static Consumer<Runnable> poseOf(ModelInstance model)
    {
        if (model.model instanceof Model cubic)
        {
            ModelPoseSnapshot pose = ModelPoseSnapshot.capture(cubic.getAllGroups());

            return withForm(model, pose::during);
        }

        if (model.model instanceof BOBJModel bobj)
        {
            BobjPoseSnapshot pose = BobjPoseSnapshot.capture(bobj.getArmature());

            if (bobj instanceof SceneModel scene)
            {
                Consumer<Runnable> morphs = scene.captureMorphs();

                return withForm(model, (draw) -> pose.during(() -> morphs.accept(draw)));
            }

            return withForm(model, pose::during);
        }

        return null;
    }

    private static Consumer<Runnable> withForm(ModelInstance model, Consumer<Runnable> pose)
    {
        OutlineBoneTextures.Images images = OutlineBoneTextures.images();
        Consumer<Runnable> keys = model.captureHullKeys();

        return (draw) -> pose.accept(() -> OutlineBoneTextures.with(images, () -> keys.accept(draw)));
    }

    /** What the form does to the materials of its model, for the silhouette of the body: it is cut by the images the body has, with none of what the Material modifier does to their relief. */
    private static MaterialDrawSettings silhouetteMaterials()
    {
        MaterialDrawSettings materials = OutlineBoneTextures.materials();

        return materials.withTable(materials.baseTexture(), null, 0);
    }

    /**
     * Whether a draw queued after the shader pack composed the frame can be hidden by what is in front of it: it needs the depth of the
     * scene, which the setting {@code postCompositeDepth} puts back. Without it the queue draws with no depth test, and the inside of the
     * outline and the paint would show through everything, so they stay on the route of the pack.
     */
    static boolean canDrawAfterPack()
    {
        return BBSSettings.postCompositeDepth == null || BBSSettings.postCompositeDepth.get();
    }

    /**
     * Runs a draw of the body with the culling of its model, as the body is drawn: a model that is not culled shows its back faces, which a translucent
     * form lets through, so the silhouette of the body that hides the outline has to have them too (the caller puts the state back).
     */
    private static void withCulling(ModelInstance model, Runnable draw)
    {
        if (model.culling)
        {
            RenderSystem.enableCull();
        }
        else
        {
            RenderSystem.disableCull();
        }

        if (solidLimbs && model.model instanceof BOBJModel bobj && bobj.getVao() != null)
        {
            bobj.getVaos().forEach((vao) -> vao.setSolidAlpha(true));

            try
            {
                draw.run();
            }
            finally
            {
                bobj.getVaos().forEach((vao) -> vao.setSolidAlpha(false));
            }

            return;
        }

        if (!solidLimbs || !(model.model instanceof Model cubic))
        {
            draw.run();

            return;
        }

        /* The alpha of a limb multiplies the one of the draw: a hidden body has the silhouette of every limb, or the shells would show inside it */
        List<ModelGroup> groups = new ArrayList<>(cubic.getAllGroups());
        float[] saved = new float[groups.size()];

        for (int i = 0; i < saved.length; i++)
        {
            saved[i] = groups.get(i).color.a;
            groups.get(i).color.a = 1F;
        }

        try
        {
            draw.run();
        }
        finally
        {
            for (int i = 0; i < saved.length; i++)
            {
                groups.get(i).color.a = saved[i];
            }
        }
    }

    /**
     * The outline of a form drawn in pieces: its color, and its glow. When the render layers give the groups of shells other effects or
     * opacities than the body's, each group is drawn with its own.
     */
    Runnable shellPieces(ModelInstance model, MatrixStack stack, OutlineGeometryTable outlines, ColorElementPlans elements, Color color, ColorBounds bounds, Supplier<ShaderProgram> program, int light, Link texture, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, GlintTable glint)
    {
        OutlineGeometryTable shells = ModelFormCubeShells.around(outlines);
        OutlineGeometryTable cubes = ModelFormCubeShells.of(outlines);
        Color tinted = color.copy();
        Runnable draw = () ->
        {
            if (cubes != null)
            {
                new ModelFormCubeShells(model, stack, elements, bounds, program, tinted, light, overlay, texture, 0, keys.copy(), textures, originalMaterials, null, false).draw(cubes, false);
            }

            if (shells == null)
            {
                return;
            }

            if (elements.isWhole())
            {
                if (elements.body().shaderSteps().isEmpty())
                {
                    int[] hidden = {0};

                    this.shellColor(model, stack, shells, color.a, color.a, light, texture, overlay, keys.copy(), textures, originalMaterials, glint, hidden);
                    OutlineGeometryRenderer.glow(model, stack, shells, color.a, texture, program, hidden[0]);
                }
                else
                {
                    int hidden = this.shellEffects(model, stack, shells, elements.body(), bounds, program, color, light, texture, overlay, keys.copy(), textures, originalMaterials, null);

                    OutlineGeometryRenderer.glow(model, stack, shells, color.a, texture, program, hidden);
                }

                return;
            }

            int[] hidden = {0};

            for (ColorElementPlans.Group group : elements.groups())
            {
                Predicate<OutlineGeometryStyle> only = shells.stylesOf(group.membership());

                if (group.plan().shaderSteps().isEmpty())
                {
                    int[] mask = {0};

                    this.shellColor(model, stack, shells, group.opacity(), color.a, light, texture, overlay, keys.copy(), textures, originalMaterials, glint, mask, only);
                    hidden[0] = mask[0] != 0 ? mask[0] : hidden[0];
                }
                else
                {
                    Color tint = color.copy();

                    tint.a = group.opacity();

                    int mask = this.shellEffects(model, stack, shells, group.plan(), bounds, program, tint, light, texture, overlay, keys.copy(), textures, originalMaterials, only);

                    hidden[0] = mask != 0 ? mask : hidden[0];
                }
            }

            OutlineGeometryRenderer.glow(model, stack, shells, elements.lowestShellOpacity(color.a), texture, program, hidden[0]);
        };

        return elements.isWhole() ? draw : () -> ShellOpacity.with(elements.shellOpacities(), draw);
    }

    /**
     * The outline of a form with color effects (tint, paint, grade) that is drawn after the depth stamp of a soft form made of pieces, which cannot have it inside the draw of each piece (they
     * leave depth alone): the outline of the first draw, through the effects, with nothing of the body. With the front surfaces of the form in the depth buffer only its rim shows.
     */
    private int shellEffects(ModelInstance model, MatrixStack stack, OutlineGeometryTable shells, ColorPassPlan plan, ColorBounds bounds, Supplier<ShaderProgram> program, Color color, int light, Link texture, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, Predicate<OutlineGeometryStyle> limit)
    {
        /* The body is translucent: it cannot paint over the faces of the outline that must stay hidden (the ones inside it, or in front of another part), so they are discarded where the silhouette of the
         * body is, as the outline of a form with no color effect does (see shellColor). The model program reads it; the program of a pack does not (nothing is hidden there) */
        int mask = bodySilhouette(model, stack, overlay, keys, textures, originalMaterials);
        ModelSurfaceColorPass.Draw first = (selected, tint, illumination) -> withBodyMask(selected, mask, () ->
            OutlineGeometryRenderer.redraw(model, stack, shells, selected, new Color().set(1F, 1F, 1F, tint.a), illumination, texture, OutlineGeometryRenderer.Redraw.FIRST, limit, mask));
        ModelSurfaceColorPass.Draw added = (selected, tint, illumination) -> withBodyMask(selected, mask, () ->
            OutlineGeometryRenderer.redraw(model, stack, shells, selected, tint, illumination, texture, OutlineGeometryRenderer.Redraw.PAINT, limit, mask));

        ColorLimbDraw.run(model, SoftTransparencyBrightness.plan(plan, color.a), (limbs) -> ModelSurfaceColorPass.render(limbs, bounds, false, stack, program, color, light, first, added));

        return mask;
    }

    /**
     * The glint over the shells of a form with colour effects, behind the silhouette of the body (a translucent or invisible body), under a shader pack whose program cannot hide it: it goes after
     * the frame with the own program of the glint, which reads the mask, with the pose of now and the mask made again there (the masks the draw uses are put in the arrays it reads and put back).
     *
     * @return whether it was queued; otherwise the caller draws it now, as it did
     */
    boolean deferShellGlint(ModelInstance model, MatrixStack stack, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, int[] firstMask, int[] shellMask, Runnable glintOver)
    {
        Consumer<Runnable> pose = poseOf(model);

        if (pose == null || !canDrawAfterPack() || SoftReplay.isPostComposite() || packGlintMasks() || PackBodyMask.supports(BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL)))
        {
            return false;
        }

        if (BBSModClient.getSoftTransparency().getQueue().isFlushing() || BBSModClient.getSoftTransparency().getPostComposite().isFlushing())
        {
            return false;
        }

        ShapeKeys frozen = keys.copy();
        boolean solid = solidLimbs;

        return SoftFlatDraw.deferPostComposite(false, false, true, () -> SoftFlatDraw.eyeDistanceSq(stack), () -> pose.accept(() -> VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() ->
        {
            solidLimbs = solid;

            int mask;

            try
            {
                mask = bodySilhouette(model, stack, overlay, frozen, textures, originalMaterials);
            }
            finally
            {
                solidLimbs = false;
            }

            int first = firstMask[0];
            int shell = shellMask[0];

            firstMask[0] = mask;
            shellMask[0] = mask;

            try
            {
                Runnable inner = () -> GlintModelPass.withBodyMask(mask, glintOver);

                if (model.model instanceof BOBJModel)
                {
                    GlintModelPass.supportingFormUv(() -> GlintModelPass.withModelMask(inner));
                }
                else
                {
                    GlintModelPass.mirroringFormUv(inner);
                }
            }
            finally
            {
                firstMask[0] = first;
                shellMask[0] = shell;
                RenderSystem.setShaderTexture(3, 0);
            }
        }))));
    }

    /** @param maskOut receives the texture of the silhouette of the body that hides the outline (0 for none), for the glint over it */
    Predicate<OutlineGeometryStyle> shellColor(ModelInstance model, MatrixStack stack, OutlineGeometryTable shells, float opacity, float bodyAlpha, int light, Link texture, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, GlintTable glint, int[] maskOut)
    {
        return this.shellColor(model, stack, shells, opacity, bodyAlpha, light, texture, overlay, keys, textures, originalMaterials, glint, maskOut, null);
    }

    /**
     * The color pass of the outline (Geometry).
     *
     * @param limit the layers this call draws (the ones of a group of shells), or {@code null} for all
     */
    Predicate<OutlineGeometryStyle> shellColor(ModelInstance model, MatrixStack stack, OutlineGeometryTable shells, float opacity, float bodyAlpha, int light, Link texture, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, GlintTable glint, int[] maskOut, Predicate<OutlineGeometryStyle> limit)
    {
        Predicate<OutlineGeometryStyle> now = null;
        boolean translucent = opacity < 1F || bodyAlpha < 1F || translucentBones(model) || this.bodyHidden;
        boolean afterFrame = this.bodyHidden && glint != null && !glint.isEmpty() && VanillaFormColorPass.usesPack() && !packGlintMasks() && !SoftReplay.isPostComposite() && poseOf(model) != null && canDrawAfterPack();
        boolean faint = opacity > 0F && opacity < PACK_ALPHA_TEST && FlatShellRoutes.faintAfterFrame() && VanillaFormColorPass.usesPack() && !SoftReplay.isPostComposite() && poseOf(model) != null && canDrawAfterPack();
        boolean inPassMask = translucent && !afterFrame && !faint && VanillaFormColorPass.usesPack() && PackBodyMask.supports(BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL));
        boolean deferAll = translucent && !inPassMask;
        Predicate<OutlineGeometryStyle> later = GlintElementViews.both(deferAll ? (style) -> true : OutlineGeometryStyle::luminous, limit);
        boolean solid = solidLimbs;

        Consumer<Runnable> pose = poseOf(model);

        if (VanillaFormColorPass.usesPack() && !SoftReplay.isPostComposite() && pose != null && (shells.hasLuminous() || deferAll) && canDrawAfterPack() && (!OutlineGeometryRenderer.packEmission() || deferAll))
        {
            MatrixStack copy = SoftFlatDraw.copyOf(stack);
            ShapeKeys frozen = keys.copy();

            if (SoftFlatDraw.deferPostComposite(false, false, true, () -> SoftFlatDraw.eyeDistanceSq(copy), () -> pose.accept(() -> VanillaFormColorPass.forcingNativePrograms(() ->
            {
                GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

                gameRenderer.getLightmapTextureManager().enable();
                gameRenderer.getOverlayTexture().setupOverlayColor();

                try
                {
                    solidLimbs = solid;

                    /* The silhouette of the body, drawn flat with the matrices of this entry: the alpha of the texture cuts out its holes */
                    int mask = OutlineBodyMask.render(() -> withCulling(model, () ->
                        model.render(copy, BBSShaders::getModel, new Color().set(1F, 1F, 1F, 1F), LightmapTextureManager.MAX_LIGHT_COORDINATE, overlay, null, frozen, textures, originalMaterials, silhouetteMaterials())));

                    OutlineGeometryRenderer.drawColor(model, copy, shells, opacity, light, texture, later, mask);

                    /* The glint over those layers goes after them (the pack cannot light it now): with the own program of the glint, which
                     * discards where the mask of the body is set, as the color of the outline does */
                    if (glint != null && texture != null)
                    {
                        int modelTexture = BBSModClient.getTextures().getTexture(texture).id;
                        GlintElementViews views = GlintElementViews.of(glint, shells);
                        Runnable glintShell = () -> GlintModelPass.withBodyMask(mask, () -> GlintModelPass.forcingOwnProgram(() -> views.eachShellGroup((view, layers) -> GlintModelPass.render(view, opacity, GlintFamily.ENTITY, model.model, copy, modelTexture, light, (selected, tint, illumination) ->
                            OutlineGeometryRenderer.redraw(model, copy, shells, selected, tint, illumination, texture, OutlineGeometryRenderer.Redraw.PLAIN, GlintElementViews.both(later, layers))))));

                        GlintModelPass.mirroringFormUv(glintShell);
                    }
                }
                finally
                {
                    solidLimbs = false;
                    RenderSystem.setShaderTexture(3, 0);
                    gameRenderer.getOverlayTexture().teardownOverlayColor();
                    gameRenderer.getLightmapTextureManager().disable();
                }
            }))))
            {
                now = deferAll ? (style) -> false : (style) -> !style.luminous();
            }
        }

        int mask = 0;
        int union = OutlineGroupShells.premask();

        if (union != 0)
        {
            mask = union;
            maskOut[0] = mask;
        }
        else if (translucent && (!VanillaFormColorPass.usesPack() || inPassMask))
        {
            mask = bodySilhouette(model, stack, overlay, keys, textures, originalMaterials);
            maskOut[0] = mask;
        }

        try
        {
            now = GlintElementViews.both(now, limit);
            OutlineGeometryRenderer.drawColor(model, stack, shells, opacity, light, texture, now, mask);
        }
        finally
        {
            if (mask != 0)
            {
                RenderSystem.setShaderTexture(3, 0);
            }
        }

        return now;
    }
}
