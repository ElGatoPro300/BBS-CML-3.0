package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.cubic.ik.ModelIKDebug;
import mchorse.bbs_mod.cubic.physics.ModelPhysicsDebug;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.effects.color.render.ModelColorBounds;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryModifiers;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGradientAnchor;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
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
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.Map;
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
    private final ModelFormEquipmentPass equipmentPass;

    public ModelFormDrawPipeline(ModelForm form, MatrixCache bones, Supplier<Pose> pose, Supplier<IAnimator> animator)
    {
        this.form = form;
        this.bones = bones;
        this.pose = pose;
        this.equipmentPass = new ModelFormEquipmentPass(form, bones, animator, this.softDraw);
    }

    public void renderModel(IEntity target, Supplier<ShaderProgram> program, MatrixStack stack, ModelInstance model, int light, int overlay, Color color, boolean ui, StencilMap stencilMap, float transition)
    {
        this.renderModel(target, program, stack, model, light, overlay, color, color.a, null, ui, stencilMap, transition);
    }

    /**
     * @param formOpacity the opacity of the form before the Color Alpha modifiers: the shells of the outline take their own alphas from it (render layers)
     * @param poseAlphas  the opacity the pose gave each limb before the limb alphas that reach the body were written into it, or {@code null}
     */
    public void renderModel(IEntity target, Supplier<ShaderProgram> program, MatrixStack stack, ModelInstance model, int light, int overlay, Color color, float formOpacity, Map<String, Float> poseAlphas, boolean ui, StencilMap stencilMap, float transition)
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

            OutlineGradientAnchor.with(anchor, () -> this.renderGeometry(target, program, stack, model, light, overlay, color, formOpacity, poseAlphas, ui, stencilMap, transition));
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

    /** The body drawn with the program of the model in its emission mode: no blending (the alpha is the emission, data and not coverage), and the depth of the buffer hides what is behind. */
    private void renderEmission(ModelInstance model, MatrixStack newStack, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, MaterialDrawSettings materials, int overlay, ColorPassPlan formPlan, ColorBounds colorBounds)
    {
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);

        model.render(newStack, BBSShaders::getModel, new Color().set(1F, 1F, 1F, 1F), LightmapTextureManager.MAX_LIGHT_COORDINATE, overlay, null, shapeKeys, textures, originalMaterials, materials);

        try
        {
            this.renderEffectEmission(model, newStack, shapeKeys, textures, originalMaterials, materials, overlay, formPlan, colorBounds);
        }
        finally
        {
            FramebufferEmission.mode(1);
        }
    }

    /**
     * What the luminous paints, the glows and the luminous outline of the form emit: each is drawn over the body in the buffer, the paint and the outline as a flat color and the glow as the albedo
     * times its tint, with the intensity as the alpha (the bloom of the pack makes the rest). Only what no mask and no limb restricts, and only a positive glow.
     */
    private void renderEffectEmission(ModelInstance model, MatrixStack newStack, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, MaterialDrawSettings materials, int overlay, ColorPassPlan formPlan, ColorBounds colorBounds)
    {
        int light = LightmapTextureManager.MAX_LIGHT_COORDINATE;

        if (colorBounds != null && !formPlan.isEmpty())
        {
            ColorPassPlan whole = formPlan.forLimb(null).visibleIn(colorBounds);

            for (ColorPassPlan.Step step : whole.passes(ColorPassPlan.Kind.LUMINOUS))
            {
                this.drawEmissionStep(2, step, step.a(), step.b(), step.c(), model, newStack, shapeKeys, textures, originalMaterials, materials, overlay);
            }

            for (ColorPassPlan.Step step : whole.passes(ColorPassPlan.Kind.GLOW))
            {
                this.drawEmissionStep(3, step, step.a(), step.b(), step.c(), model, newStack, shapeKeys, textures, originalMaterials, materials, overlay);
            }
        }

        OutlineGeometryTable shells = OutlineGeometryModifiers.tableOf(this.form);

        if (shells != null && shells.hasLuminous() && OutlineGeometryRenderer.supports(model))
        {
            Link shellTexture = this.form.texture.get() != null ? this.form.texture.get() : model.texture;

            FramebufferEmission.markFound();
            FramebufferEmission.mode(2);
            OutlineGeometryRenderer.redraw(model, newStack, shells, BBSShaders::getModel, new Color().set(1F, 1F, 1F, 1F), light, shellTexture, OutlineGeometryRenderer.Redraw.PAINT, (style) -> style.luminous() || style.glow() > 0F, 0);
        }
    }

    private void drawEmissionStep(int mode, ColorPassPlan.Step step, float r, float g, float b, ModelInstance model, MatrixStack newStack, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, MaterialDrawSettings materials, int overlay)
    {
        if (step.d() <= 0F || !step.masks().isEmpty())
        {
            return;
        }

        FramebufferEmission.markFound();
        FramebufferEmission.mode(mode);
        model.render(newStack, BBSShaders::getModel, new Color().set(r, g, b, Math.min(1F, step.d())), LightmapTextureManager.MAX_LIGHT_COORDINATE, overlay, null, shapeKeys, textures, originalMaterials, materials);
    }

    public void captureMatrices(ModelInstance model)
    {
        model.captureMatrices(this.bones);
    }

    private void renderGeometry(IEntity target, Supplier<ShaderProgram> program, MatrixStack stack, ModelInstance model, int light, int overlay, Color color, float formOpacity, Map<String, Float> poseAlphas, boolean ui, StencilMap stencilMap, float transition)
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
        MaterialDrawSettings materials = MaterialDrawSettings.capture(this.form);
        boolean originalMaterials = this.form.texture.get() == null || this.form.texture.get().equals(model.texture);
        ColorPassPlan formPlan = ColorModifierPlans.planOf(this.form);
        ColorBounds colorBounds = formPlan.isEmpty() ? null : ModelColorBounds.of(model.model);
        GlintTable glintTable = GlintModifierPlans.tableOf(this.form);
        ShapeKeys shapeKeys = this.form.shapeKeys.get();

        /* The emission pass of a framebuffer form: the body alone, written as emission, with nothing of the color effects, the outline, the glint or the equipment */
        if (FramebufferEmission.active() && stencilMap == null && !ui)
        {
            this.renderEmission(model, newStack, shapeKeys, textures, originalMaterials, materials, overlay, formPlan, colorBounds);

            gameRenderer.getLightmapTextureManager().disable();
            gameRenderer.getOverlayTexture().teardownOverlayColor();
            RenderSystem.disableBlend();

            this.captureMatrices(model);

            return;
        }

        OutlineGeometryTable shells = stencilMap == null ? OutlineGeometryModifiers.tableOf(this.form) : null;
        boolean shelled = shells != null && OutlineGeometryRenderer.supports(model);
        Link shellTexture = this.form.texture.get() != null ? this.form.texture.get() : model.texture;
        ColorElementPlans elements = ColorElementPlans.of(formPlan, colorBounds, shelled ? shells : null, formOpacity, color.a, poseAlphas);
        ColorPassPlan colorPlan = elements.body();

        float shellAlpha = 0F;

        for (ColorElementPlans.Group group : elements.groups())
        {
            shellAlpha = Math.max(shellAlpha, group.opacity());
        }

        boolean hidden = stencilMap == null && !ui && shelled && !BBSRendering.isIrisShadowPass() && SoftOpacityPolicy.classify(shellAlpha) != SoftClass.HIDDEN
            && (SoftOpacityPolicy.classify(color.a) == SoftClass.HIDDEN || ModelFormShellPass.everyLimbHidden(model, color.a));
        boolean shellsSoft = stencilMap == null && !ui && shelled && !hidden && !BBSRendering.isIrisShadowPass() && SoftOpacityPolicy.classify(color.a) == SoftClass.OPAQUE
            && SoftOpacityPolicy.classify(elements.lowestShellOpacity(color.a)) == SoftClass.SOFT;
        OutlineGeometryTable bodyShells = shelled && !shellsSoft ? shells : null;

        ModelFormSoftDraw.Request request = new ModelFormSoftDraw.Request(model, newStack, color.a, ui, stencilMap != null,
            this.form.noshadingOpacity.get(), colorPlan.isEmpty() && glintTable == null, !colorPlan.passes(ColorPassPlan.Kind.GLOW).isEmpty(), glintTable != null, program, BBSShaders::getModel,
            (shader) -> this.meshPass.meshDraw(model, newStack, shader, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys.copy(), textures, originalMaterials, bodyShells, shellTexture, elements, materials),
            (shader) -> this.meshPass.stampDraw(model, newStack, shader, color, light, overlay, shapeKeys.copy(), textures, originalMaterials, materials),
            bodyShells != null ? this.shellPass.shellPieces(model, newStack, shells, elements, color, colorBounds, program, light, shellTexture, overlay, shapeKeys, textures, originalMaterials, glintTable) : null,
            hidden, shellAlpha);

        this.shellPass.bodyHidden = hidden;

        boolean queued = this.softDraw.submit(request);

        if (!queued)
        {
            ModelFormSoftDraw.MeshDraw live = this.meshPass.meshDraw(model, newStack, program, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys, textures, originalMaterials, bodyShells, shellTexture, elements, materials);

            if (!model.culling && !ui && stencilMap == null && SoftOpacityPolicy.isSoft(color.a) && !BBSRendering.isIrisShadowPass())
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
            ModelFormSoftDraw.Request shellRequest = new ModelFormSoftDraw.Request(model, newStack, shellAlpha, ui, false,
                this.form.noshadingOpacity.get(), colorPlan.isEmpty() && glintTable == null, !colorPlan.passes(ColorPassPlan.Kind.GLOW).isEmpty(), glintTable != null, program, BBSShaders::getModel,
                (shader) -> this.meshPass.meshDraw(model, newStack, shader, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys.copy(), textures, originalMaterials, shells, shellTexture, elements, materials),
                (shader) -> this.meshPass.stampDraw(model, newStack, shader, color, light, overlay, shapeKeys.copy(), textures, originalMaterials, materials),
                null, true, shellAlpha);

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
            ModelOutlineRenderer.get().captureShells(model, newStack, shelled ? shells : null, shellTexture, light, () -> ModelFormShellPass.bodySilhouette(model, newStack, overlay, this.form.shapeKeys.get(), textures, originalMaterials));
        }

        if (stencilMap == null && this.form != null && model.model != null)
        {
            ModelIKDebug.render(newStack, model.model, this.form, "");
            ModelPhysicsDebug.render(newStack, model.model, this.form, target == null ? 0 : target.getAge(), "");
        }

        gameRenderer.getLightmapTextureManager().disable();
        gameRenderer.getOverlayTexture().teardownOverlayColor();
        RenderSystem.disableBlend();

        this.captureMatrices(model);

        if (stencilMap == null)
        {
            this.equipmentPass.render(target, program, stack, model, color, light, ui, transition, glintTable);
        }
    }
}
