package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.ik.ModelIKDebug;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.physics.ModelPhysicsDebug;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.effects.color.render.ModelColorBounds;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.effects.material.render.MaterialModifierPlans;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.BodyPartHoles;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBoneTextures;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryModifiers;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGradientAnchor;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.material.MaterialTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;
import mchorse.bbs_mod.utils.pose.BoneTextures;
import mchorse.bbs_mod.utils.pose.Pose;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Shared model mesh / item / armor draw orchestrator used by UI preview and world paths.
 */
public final class ModelFormDrawPipeline
{
    private final ModelForm form;
    private final MatrixCache bones;
    private final Supplier<Pose> pose;
    private final ModelFormSoftDraw softDraw = new ModelFormSoftDraw();
    private final ModelFormShellPass shellPass = new ModelFormShellPass();
    private final ModelFormMeshPass meshPass = new ModelFormMeshPass(this.shellPass);
    private final ModelFormGeometry geometry;
    private final ModelFormEquipmentPass equipmentPass;

    public ModelFormDrawPipeline(ModelForm form, MatrixCache bones, Supplier<Pose> pose, Supplier<IAnimator> animator)
    {
        this.form = form;
        this.bones = bones;
        this.pose = pose;
        this.geometry = new ModelFormGeometry(form);
        this.equipmentPass = new ModelFormEquipmentPass(form, bones, this.geometry, animator, this.softDraw);
    }

    public void renderModel(IEntity target, Supplier<ShaderProgram> program, MatrixStack stack, ModelInstance model, int light, int overlay, Color color, boolean ui, StencilMap stencilMap, float transition)
    {
        this.renderModel(target, program, stack, model, light, overlay, color, color.a, null, ui, stencilMap, transition, (bone) -> true);
    }

    /**
     * @param formOpacity the opacity of the form before the Color Alpha modifiers: the shells of the outline take their own alphas from it (render layers)
     * @param poseAlphas  the opacity the pose gave each limb before the limb alphas that reach the body were written into it, or {@code null}
     * @param equipment   the bones whose armor and items are drawn, or {@code null} for none
     */
    public void renderModel(IEntity target, Supplier<ShaderProgram> program, MatrixStack stack, ModelInstance model, int light, int overlay, Color color, float formOpacity, Map<String, Float> poseAlphas, boolean ui, StencilMap stencilMap, float transition, Predicate<String> equipment)
    {
        boolean previousCulling = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        try
        {
            if (model.culling)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }

            /* The gradients a body part gets from the modifier of its owner are laid along the height of the owner (see OutlineGradientAnchor) */
            OutlineGradientAnchor anchor = stencilMap != null ? null : OutlineGroupShells.anchorFor(this.form, () -> ModelColorBounds.of(model.model), stack.peek().getPositionMatrix());

            OutlineGradientAnchor.with(anchor, () -> this.renderGeometry(target, program, stack, model, light, overlay, color, formOpacity, poseAlphas, ui, stencilMap, transition, equipment));
        }
        finally
        {
            if (previousCulling)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }
        }
    }

    /** What the hands hold, seen from the eyes, once the arms are drawn. */
    public void renderFirstPersonItems(IEntity target, MatrixStack stack, ModelInstance model, Color color, int light, float transition)
    {
        this.equipmentPass.renderFirstPerson(target, stack, model, color, light, transition);
    }

    public ModelFormGeometry getGeometry()
    {
        return this.geometry;
    }

    /**
     * Works out what the geometry modifiers do in the draw that comes next, once the model has its final pose.
     *
     * @param bodyParts adds what hangs from a bone, as it is posed
     */
    public void prepareGeometry(FormRenderingContext context, ModelInstance model, BiConsumer<String, List<GeometryPiece.Part>> bodyParts)
    {
        this.geometry.clear();

        if (!(model.model instanceof Model || model.model instanceof BOBJModel) || !this.geometry.isAsked(context))
        {
            return;
        }

        /* What is worn and held is measured where it is going to be drawn */
        this.captureMatrices(model);
        this.geometry.prepare(
            model, context, new LimbSkins(model, this.form, this.pose.get()),
            (bone, out) ->
            {
                if (context.renderEquipment)
                {
                    this.equipmentPass.measure(context.entity, model, bone, context.ui, context.getTransition(), out);
                }
            },
            context.skipBodyParts ? (bone, out) -> {} : bodyParts
        );
    }


    public void captureMatrices(ModelInstance model)
    {
        model.captureMatrices(this.bones);
    }

    private void renderGeometry(IEntity target, Supplier<ShaderProgram> program, MatrixStack stack, ModelInstance model, int light, int overlay, Color color, float formOpacity, Map<String, Float> poseAlphas, boolean ui, StencilMap stencilMap, float transition, Predicate<String> equipment)
    {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

        gameRenderer.getLightmapTextureManager().enable();
        gameRenderer.getOverlayTexture().setupOverlayColor();

        MatrixStack newStack = new MatrixStack();

        MatrixStackUtils.multiply(newStack, stack.peek().getPositionMatrix());
        newStack.peek().getNormalMatrix().set(stack.peek().getNormalMatrix());

        if (ui)
        {
            newStack.peek().getNormalMatrix().getScale(Vectors.EMPTY_3F);
            newStack.peek().getNormalMatrix().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);
        }

        Map<String, Link> textures = BoneTextures.resolve(model.model, this.pose.get(), model.materialOwners);
        Link baseTexture = this.form.texture.get() != null ? this.form.texture.get() : model.texture;
        MaterialTable materialTable = stencilMap == null ? MaterialModifierPlans.tableOf(this.form) : null;
        MaterialDrawSettings materials = MaterialDrawSettings.capture(this.form).withTable(baseTexture, materialTable, System.identityHashCode(this.form));
        /* Layers mixed over the texture leave the materials with their own; one that covers it counts as the texture */
        Link ownTexture = this.form.texture.getFoundation();
        boolean originalMaterials = ownTexture == null || ownTexture.equals(model.texture);
        ColorPassPlan formPlan = ColorModifierPlans.planOf(this.form);
        ColorBounds colorBounds = formPlan.isEmpty() ? null : ModelColorBounds.of(model.model);
        GlintTable glintTable = GlintModifierPlans.tableOf(this.form);
        ShapeKeys shapeKeys = this.form.shapeKeys.get();

        if (BodyPartHoles.isHole(this.form))
        {
            if (!BBSRendering.isIrisShadowPass())
            {
                cutHole(this.meshPass.stampDraw(model, newStack, program, Color.white(), light, overlay, shapeKeys, textures, originalMaterials, materials));
            }

            this.endGeometry(gameRenderer, model);

            return;
        }

        OutlineGeometryTable shells = stencilMap == null ? OutlineGeometryModifiers.tableOf(this.form) : null;

        /* The hulls of the meshes (the OBJ parts) follow the shape keys of this form */
        if (shells != null)
        {
            model.poseMeshHulls(shapeKeys);
        }
        boolean shelled = shells != null && OutlineGeometryRenderer.supports(model);
        Link shellTexture = this.form.texture.get() != null ? this.form.texture.get() : model.texture;
        ColorElementPlans elements = ColorElementPlans.of(formPlan, colorBounds, shelled ? shells : null, formOpacity, color.a, poseAlphas);
        ColorPassPlan colorPlan = elements.body();

        float shellAlpha = 0F;

        for (ColorElementPlans.Group group : elements.groups())
        {
            shellAlpha = Math.max(shellAlpha, group.opacity());
        }

        /* A shell whose own color is see-through (or whose Intensity fades it) lets what is behind be seen as one of a see-through form does */
        float shellFaint = shelled ? shells.lowestAlpha() : 1F;
        boolean hidden = stencilMap == null && !ui && shelled && !BBSRendering.isIrisShadowPass() && SoftOpacityPolicy.classify(shellAlpha) != SoftClass.HIDDEN
            && (SoftOpacityPolicy.classify(color.a) == SoftClass.HIDDEN || ModelFormShellPass.everyLimbHidden(model, color.a));
        boolean shellsSoft = stencilMap == null && !ui && shelled && !hidden && !BBSRendering.isIrisShadowPass() && SoftOpacityPolicy.classify(color.a) == SoftClass.OPAQUE
            && SoftOpacityPolicy.classify(elements.lowestShellOpacity(color.a) * shellFaint) == SoftClass.SOFT;
        OutlineGeometryTable bodyShells = shelled && !shellsSoft ? shells : null;

        ModelFormSoftDraw.Request request = new ModelFormSoftDraw.Request(model, newStack, color.a, ui, stencilMap != null,
            this.form.noshadingOpacity.get(), colorPlan.isEmpty() && glintTable == null, !colorPlan.passes(ColorPassPlan.Kind.GLOW).isEmpty(), glintTable != null, program, BBSShaders::getModel,
            (shader) -> this.meshPass.meshDraw(model, newStack, shader, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys.copy(), textures, originalMaterials, bodyShells, shellTexture, elements, materials),
            (shader) -> this.meshPass.stampDraw(model, newStack, shader, color, light, overlay, shapeKeys.copy(), textures, originalMaterials, materials),
            bodyShells != null ? this.shellPass.shellPieces(model, newStack, shells, elements, color, colorBounds, program, light, shellTexture, overlay, shapeKeys, textures, originalMaterials, glintTable) : null,
            hidden, shellAlpha * shellFaint);

        this.shellPass.bodyHidden = hidden;

        /* A halo is drawn at once: there is no surface to sort */
        boolean haloOnly = stencilMap == null && colorPlan.isHaloOnly();
        boolean queued = !haloOnly && this.softDraw.submit(request);

        if (!queued)
        {
            ModelFormSoftDraw.MeshDraw live = this.meshPass.meshDraw(model, newStack, program, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys, textures, originalMaterials, bodyShells, shellTexture, elements, materials);

            if (!haloOnly && !model.culling && !ui && stencilMap == null && SoftOpacityPolicy.isSoft(color.a) && !BBSRendering.isIrisShadowPass())
            {
                SoftReplay.of(model, newStack, true).run(live);
            }
            else
            {
                live.wrap(UnaryOperator.identity()).run();
            }
        }

        this.shellPass.bodyHidden = false;

        if (shellsSoft)
        {
            ModelFormSoftDraw.Request shellRequest = new ModelFormSoftDraw.Request(model, newStack, shellAlpha * shellFaint, ui, false,
                this.form.noshadingOpacity.get(), colorPlan.isEmpty() && glintTable == null, !colorPlan.passes(ColorPassPlan.Kind.GLOW).isEmpty(), glintTable != null, program, BBSShaders::getModel,
                (shader) -> this.meshPass.meshDraw(model, newStack, shader, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys.copy(), textures, originalMaterials, shells, shellTexture, elements, materials),
                (shader) -> this.meshPass.stampDraw(model, newStack, shader, color, light, overlay, shapeKeys.copy(), textures, originalMaterials, materials),
                null, true, shellAlpha * shellFaint);

            this.shellPass.bodyHidden = true;

            if (!this.softDraw.submit(shellRequest))
            {
                this.meshPass.meshDraw(model, newStack, program, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys, textures, originalMaterials, shells, shellTexture, elements, materials).wrap(UnaryOperator.identity()).run();
            }

            this.shellPass.bodyHidden = false;
        }

        if (stencilMap == null)
        {
            ModelOutlineRenderer.get().captureModel(model, newStack, color, light, overlay, this.form.shapeKeys.get(), textures, originalMaterials, materials);

            if (shelled)
            {
                OutlineBoneTextures.with(ModelFormMeshPass.imagesOf(model, textures, originalMaterials, shellTexture, materials), () ->
                    ModelOutlineRenderer.get().captureShells(model, newStack, shells, shellTexture, light, () -> ModelFormShellPass.bodySilhouette(model, newStack, overlay, this.form.shapeKeys.get(), textures, originalMaterials)));
            }
        }

        if (stencilMap == null && this.form != null && model.model != null)
        {
            ModelIKDebug.render(newStack, model.model, this.form);
            ModelPhysicsDebug.render(newStack, model.model, this.form, target == null ? 0 : target.getAge(), "");
        }

        this.endGeometry(gameRenderer, model);

        if (stencilMap == null && equipment != null)
        {
            this.equipmentPass.render(target, program, stack, model, color, light, ui, transition, glintTable, equipment);
        }
    }

    private void endGeometry(GameRenderer gameRenderer, ModelInstance model)
    {
        gameRenderer.getLightmapTextureManager().disable();
        gameRenderer.getOverlayTexture().teardownOverlayColor();
        RenderSystem.disableBlend();

        this.captureMatrices(model);
    }

    /** Leaves only the depth of the draw, pulled toward the camera so the surface it is over does not show through it. */
    private static void cutHole(Runnable draw)
    {
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.polygonOffset(-1F, -1F);
        RenderSystem.enablePolygonOffset();

        try
        {
            draw.run();
        }
        finally
        {
            RenderSystem.disablePolygonOffset();
            RenderSystem.polygonOffset(0F, 0F);
            RenderSystem.colorMask(true, true, true, true);
        }
    }
}
