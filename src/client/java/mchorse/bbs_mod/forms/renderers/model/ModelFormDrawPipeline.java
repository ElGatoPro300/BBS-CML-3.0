package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparencyBrightness;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.ik.ModelIKDebug;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.physics.ModelPhysicsDebug;
import mchorse.bbs_mod.cubic.render.vanilla.ElytraRenderer;
import mchorse.bbs_mod.cubic.render.vanilla.SoftArmorDebug;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorLimbDraw;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.effects.color.render.ModelColorBounds;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackBodyMask;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintContext;
import mchorse.bbs_mod.effects.glint.render.GlintElementViews;
import mchorse.bbs_mod.effects.glint.render.GlintEquipmentPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatShellRoutes;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBoneTextures;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryModifiers;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGradientAnchor;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellOpacity;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisArmorHooks;
import mchorse.bbs_mod.utils.joml.Vectors;
import mchorse.bbs_mod.utils.pose.BoneTextures;
import mchorse.bbs_mod.utils.pose.Pose;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Shared model mesh / item / armor draw used by UI preview and world paths.
 */
public final class ModelFormDrawPipeline
{
    private final ModelForm form;
    private final MatrixCache bones;
    private final Supplier<Pose> pose;
    private final ElytraRenderer elytra = new ElytraRenderer();
    private final HeadSlotRenderer headSlot;
    private final ModelFormSoftDraw softDraw = new ModelFormSoftDraw();
    /** Whether the draw in progress leaves the body out because it has no opacity while its shells show (see {@link #renderGeometry}). */
    private boolean bodyHidden;
    /** The opacity under which the program of a shader pack discards what it draws (measured in game with Complementary: a form is gone under about #28, 0.157; with a margin). */
    private static final float PACK_ALPHA_TEST = 0.17F;
    /** Whether the silhouette of the body is made with every limb opaque (the body is hidden: the alphas of its limbs are not what the shells are hidden by). Render thread only. */
    private static boolean solidLimbs;
    private PlayerAnimationEntity itemEntity;
    private final ControllerItemRuntime controllerItems = new ControllerItemRuntime();
    private final Supplier<IAnimator> animator;

    public ModelFormDrawPipeline(ModelForm form, MatrixCache bones, Supplier<Pose> pose, Supplier<IAnimator> animator)
    {
        this.animator = animator;
        this.form = form;
        this.bones = bones;
        this.pose = pose;
        this.headSlot = new HeadSlotRenderer(bones);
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
        boolean originalMaterials = this.form.texture.get() == null || this.form.texture.get().equals(model.texture);
        ColorPassPlan formPlan = ColorModifierPlans.planOf(this.form);
        ColorBounds colorBounds = formPlan.isEmpty() ? null : ModelColorBounds.of(model.model);
        GlintTable glintTable = GlintModifierPlans.tableOf(this.form);
        ShapeKeys shapeKeys = this.form.shapeKeys.get();

        /* The Outline (Geometry): what it draws, with the texture of the form for its transparency */
        OutlineGeometryTable shells = stencilMap == null ? OutlineGeometryModifiers.tableOf(this.form) : null;
        boolean shelled = shells != null && OutlineGeometryRenderer.supports(model);
        Link shellTexture = this.form.texture.get() != null ? this.form.texture.get() : model.texture;

        /* The effects of the colour modifiers on the body and on the shells (render layers). An effect whose masks cannot reach the element costs nothing */
        ColorElementPlans elements = ColorElementPlans.of(formPlan, colorBounds, shelled ? shells : null, formOpacity, color.a, poseAlphas);

        ColorPassPlan colorPlan = elements.body();

        /* The body has no opacity but a group of shells does (a Color Alpha in another render layer): the form is not discarded, the body is not drawn, and the shells are hidden where the silhouette of the
         * body is, since nothing paints over their inner faces. A preview, picking and the shadow pass keep what they always did */
        float shellAlpha = 0F;

        for (ColorElementPlans.Group group : elements.groups())
        {
            shellAlpha = Math.max(shellAlpha, group.opacity());
        }

        /* The body goes into the silhouette of its group when the form has shells (see OutlineGroupShells): the shells of the group are hidden inside any of the bodies */
        if (shelled && stencilMap == null && !ui && (model.model instanceof Model || model.model instanceof BOBJModel) && !BBSRendering.isIrisShadowPass()
            && SoftOpacityPolicy.classify(color.a) != SoftClass.HIDDEN && !everyLimbHidden(model, color.a) && OutlineGroupShells.isOpen() && !OutlineGroupShells.usesPremask())
        {
            OutlineGroupShells.addBody(groupBody(model, newStack, overlay, shapeKeys, textures, originalMaterials));
        }

        /* A body is hidden when the form has no opacity, or when every limb that has geometry has none (the alphas of the limbs): there is nothing of it to draw either way */
        boolean hidden = stencilMap == null && !ui && shelled && !BBSRendering.isIrisShadowPass() && SoftOpacityPolicy.classify(shellAlpha) != SoftClass.HIDDEN
            && (SoftOpacityPolicy.classify(color.a) == SoftClass.HIDDEN || everyLimbHidden(model, color.a));

        /* An opaque body with shells that are translucent (a Color Alpha in their render layer only): the body is drawn now, writing its depth, and the shells go to the soft queue as an entry of their
         * own, sorted with the other soft forms and tested against the depth of the scene, so the entities that are in front of the outline cover it and the ones behind it are seen through it.. With a
         * pack the entry draws them in its pass too (see shellColor: the shells that have no glint stay there, where the pack blooms them) */
        boolean shellsSoft = stencilMap == null && !ui && shelled && !hidden && !BBSRendering.isIrisShadowPass() && SoftOpacityPolicy.classify(color.a) == SoftClass.OPAQUE
            && SoftOpacityPolicy.classify(elements.lowestShellOpacity(color.a)) == SoftClass.SOFT;
        OutlineGeometryTable bodyShells = shelled && !shellsSoft ? shells : null;

        /* A soft form (or soft bone) is drawn later, back to front, instead of writing depth over what is drawn
         * after it; a form or limb with No shading is drawn after the shader pack composed the frame. The shape
         * keys are copied then, since the form states are undone before the queues are flushed. */
        ModelFormSoftDraw.Request request = new ModelFormSoftDraw.Request(model, newStack, color.a, ui, stencilMap != null,
            this.form.noshadingOpacity.get(), colorPlan.isEmpty() && glintTable == null, !colorPlan.passes(ColorPassPlan.Kind.GLOW).isEmpty(), glintTable != null, program, BBSShaders::getModel,
            (shader) -> this.meshDraw(model, newStack, shader, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys.copy(), textures, originalMaterials, bodyShells, shellTexture, elements),
            (shader) -> this.stampDraw(model, newStack, shader, color, light, overlay, shapeKeys.copy(), textures, originalMaterials),
            /* The outline of a form drawn in pieces goes after the depth stamp: its color, and its glow (the halo), which the pieces cannot have in their own draw; the silhouette of the body hides both */
            bodyShells != null ? this.shellPieces(model, newStack, shells, elements, color, colorBounds, program, light, shellTexture, overlay, shapeKeys, textures, originalMaterials, glintTable) : null,
            hidden, shellAlpha);

        this.bodyHidden = hidden;

        boolean queued = this.softDraw.submit(request);

        if (!queued)
        {
            this.meshDraw(model, newStack, program, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys, textures, originalMaterials, bodyShells, shellTexture, elements).wrap(UnaryOperator.identity()).run();
        }

        this.bodyHidden = false;

        if (shellsSoft)
        {
            ModelFormSoftDraw.Request shellRequest = new ModelFormSoftDraw.Request(model, newStack, shellAlpha, ui, false,
                this.form.noshadingOpacity.get(), colorPlan.isEmpty() && glintTable == null, !colorPlan.passes(ColorPassPlan.Kind.GLOW).isEmpty(), glintTable != null, program, BBSShaders::getModel,
                (shader) -> this.meshDraw(model, newStack, shader, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys.copy(), textures, originalMaterials, shells, shellTexture, elements),
                (shader) -> this.stampDraw(model, newStack, shader, color, light, overlay, shapeKeys.copy(), textures, originalMaterials),
                null, true, shellAlpha);

            /* The draw of the shells alone leaves the body out, as the one of a hidden body does; when it cannot be queued it is drawn now */
            this.bodyHidden = true;

            if (!this.softDraw.submit(shellRequest))
            {
                this.meshDraw(model, newStack, program, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys, textures, originalMaterials, shells, shellTexture, elements).wrap(UnaryOperator.identity()).run();
            }

            this.bodyHidden = false;
        }

        if (stencilMap == null)
        {
            ModelOutlineRenderer.get().captureModel(model, newStack, color, light, overlay, this.form.shapeKeys.get(), textures, originalMaterials);
            /* The shells of the outline (Geometry) in other render layers, in the silhouette of the Visual outlines that reach them */
            ModelOutlineRenderer.get().captureShells(model, newStack, shelled ? shells : null, shellTexture, light, () -> bodySilhouette(model, newStack, overlay, this.form.shapeKeys.get(), textures, originalMaterials));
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

        /* Like in vanilla, only the body turns red when hurt: what it holds, wears or carries
         * on the head is drawn with the plain overlay */
        if (stencilMap == null)
        {
            boolean left = target.getPlayerAnimationState().has(PlayerAnimationState.LEFT_HANDED);
            Runnable held = () ->
            {
                this.renderItems(target, model, stack, EquipmentSlot.MAINHAND, left ? ModelTransformationMode.THIRD_PERSON_LEFT_HAND : ModelTransformationMode.THIRD_PERSON_RIGHT_HAND, left ? model.itemsOff : model.itemsMain, color, ui, OverlayTexture.DEFAULT_UV, light, transition);
                this.renderItems(target, model, stack, EquipmentSlot.OFFHAND, left ? ModelTransformationMode.THIRD_PERSON_RIGHT_HAND : ModelTransformationMode.THIRD_PERSON_LEFT_HAND, left ? model.itemsMain : model.itemsOff, color, ui, OverlayTexture.DEFAULT_UV, light, transition);
            };
            Runnable worn = () ->
            {
                for (Map.Entry<ArmorType, ArmorSlot> entry : model.armorSlots.entrySet())
                {
                    this.renderArmor(target, model, stack, entry.getKey(), entry.getValue(), color, OverlayTexture.DEFAULT_UV, light, transition, ui);
                }
            };
            Runnable head = () ->
            {
                if (GlintContext.acceptsHost(model.getHeadBone()))
                {
                    this.headSlot.render(target, model, stack, color, ui, OverlayTexture.DEFAULT_UV, light);
                }
            };

            held.run();

            if (SoftArmorDebug.ON)
            {
                this.logAnchors(model);
            }

            worn.run();
            head.run();

            /* The glint over what the limbs without geometry carry, when a Glint modifier asks for it */
            GlintEquipmentPass.render(GlintElementViews.baseOf(glintTable), color.a, (bone) -> !this.hasGeometry(model, bone), held, worn, head);
        }
    }

    /** The average color of the glows (each weighted by its intensity, summed in {@code weighted}), packed RGB. */
    private static int packTint(float[] weighted, float intensity)
    {
        int r = Math.round(Math.max(0F, Math.min(1F, weighted[0] / intensity)) * 255F);
        int g = Math.round(Math.max(0F, Math.min(1F, weighted[1] / intensity)) * 255F);
        int b = Math.round(Math.max(0F, Math.min(1F, weighted[2] / intensity)) * 255F);

        return r << 16 | g << 8 | b;
    }

    /** Whether a step is a glow that lights the whole form (no mask, no limbs) with a positive intensity: the outline makes it with its own glow. */
    private static boolean isWholeGlow(ColorPassPlan.Step step)
    {
        return step.kind() == ColorPassPlan.Kind.GLOW && step.d() > 0F && step.masks().isEmpty() && step.limbs().isEmpty();
    }

    /**
     * The outline of a form drawn in pieces: its color, and its glow. When the render layers give the groups of shells other effects or
     * opacities than the body's, each group is drawn with its own.
     */
    private Runnable shellPieces(ModelInstance model, MatrixStack stack, OutlineGeometryTable shells, ColorElementPlans elements, Color color, ColorBounds bounds, Supplier<ShaderProgram> program, int light, Link texture, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, GlintTable glint)
    {
        Runnable draw = () ->
        {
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

    /** The glow of the color modifiers that reach the whole form, which a group of shells makes with the glow of its own layers (see the draw of the mesh): added to each group whose plan has no effect of the shader. */
    private static OutlineGeometryTable groupGlows(OutlineGeometryTable table, List<ColorElementPlans.Group> groups)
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

        ColorLimbDraw.run(model.model, SoftTransparencyBrightness.plan(plan, color.a), (limbs) -> ModelSurfaceColorPass.render(limbs, bounds, false, stack, program, color, light, first, added));

        return mask;
    }

    /**
     * The silhouette of the body (flat white, the matrices of the draw) for the outline of a translucent form, or 0 when it cannot be made. With a pack the body goes through the native programs, with
     * the lightmap and the overlay that their programs multiply by bound for the draw (the slots are put back), as in {@link #shellColor}.
     */
    /**
     * Whether a BOBJ model has a bone that is translucent while the form is not (the alpha of a bone of the pose): the form is then drawn in the soft queue (see BobjSoftDraw, whose gate multiplies
     * the alpha of the form by the lowest one of the bones), and its body does not paint over the faces of the outline that must stay hidden, as a translucent form does not.
     */
    private static boolean translucentBones(ModelInstance model)
    {
        return model.model instanceof BOBJModel bobj && bobj.getVao() != null && bobj.getVao().updateVertexAlpha() < 1F;
    }

    private static int bodySilhouette(ModelInstance model, MatrixStack stack, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials)
    {
        /* A form of a group hides its shells where any body of the group is, not only its own */
        int union = OutlineGroupShells.usesPremask() ? OutlineGroupShells.premask() : OutlineGroupShells.unionMask();

        if (union != 0)
        {
            return union;
        }

        int[] silhouette = {0};
        Runnable draw = () -> silhouette[0] = OutlineBodyMask.render(() -> withCulling(model, () ->
            model.render(stack, BBSShaders::getModel, new Color().set(1F, 1F, 1F, 1F), LightmapTextureManager.MAX_LIGHT_COORDINATE, overlay, null, keys, textures, originalMaterials)));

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
    private static void withBodyMask(Supplier<ShaderProgram> selected, int mask, Runnable draw)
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

    /** The draw of the mesh, with the textures of the bones known to the outline (Geometry) while it runs (see OutlineBoneTextures). */
    private ModelFormSoftDraw.MeshDraw meshDraw(ModelInstance model, MatrixStack newStack, Supplier<ShaderProgram> program, Color color, int light, int overlay, StencilMap stencilMap, ColorPassPlan colorPlan, ColorBounds colorBounds, GlintTable glintTable, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, OutlineGeometryTable outlineTable, Link shellTexture, ColorElementPlans elements)
    {
        /* A replay of a queue runs after the group closed: the draw enters it again, so what hides its shells is the silhouette of the whole */
        OutlineGroupShells.Frame group = outlineTable == null ? null : OutlineGroupShells.current();
        ModelFormSoftDraw.MeshDraw body = this.meshDrawBody(model, newStack, program, color, light, overlay, stencilMap, colorPlan, colorBounds, glintTable, shapeKeys, textures, originalMaterials, outlineTable, shellTexture, elements);
        ModelFormSoftDraw.MeshDraw inner = outlineTable == null || textures.isEmpty() ? body : (geometry) ->
        {
            Runnable draw = body.wrap(geometry);

            return () -> OutlineBoneTextures.with(textures, shellTexture, draw);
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

    private ModelFormSoftDraw.MeshDraw meshDrawBody(ModelInstance model, MatrixStack newStack, Supplier<ShaderProgram> program, Color color, int light, int overlay, StencilMap stencilMap, ColorPassPlan colorPlan, ColorBounds colorBounds, GlintTable glintTable, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials, OutlineGeometryTable outlineTable, Link shellTexture, ColorElementPlans elements)
    {
        /* What the shells are drawn with when it is not what the body is (render layers): each group of shells has its own plan and opacity */
        List<ColorElementPlans.Group> groups = elements.groups();
        /* An invisible body is not drawn: every draw of it below is left out, and what the shells need of it (its silhouette) is its own draw */
        boolean bodyOff = this.bodyHidden;
        boolean splitColor = outlineTable != null && !elements.isWhole();
        float shellAlpha = elements.lowestShellOpacity(color.a);
        boolean anyColoured = groups.stream().anyMatch((group) -> !group.plan().shaderSteps().isEmpty());
        boolean anyPlain = groups.stream().anyMatch((group) -> group.plan().shaderSteps().isEmpty());

        /* Whether no shell has an effect that needs the program of the model (every group, when they differ) */
        boolean shellPlain = splitColor ? !anyColoured : colorPlan.shaderSteps().isEmpty();

        ModelFormSoftDraw.MeshDraw whole = (geometry) -> () ->
        {
            /* The texture the form was bound with: the glint is limited to its opaque texels */
            int modelTexture = RenderSystem.getShaderTexture(0);

            ModelSurfaceColorPass.Draw draw = (selected, tint, illumination) -> geometry.apply(() ->
            {
                if (!bodyOff)
                {
                    model.render(newStack, selected, tint, illumination, overlay, stencilMap, shapeKeys, textures, originalMaterials);
                }
            }).run();

            /* Picking and the shadow pass run no effect, so they need no split of the limbs either */
            if (stencilMap != null || BBSRendering.isIrisShadowPass())
            {
                ModelSurfaceColorPass.render(colorPlan, colorBounds, stencilMap != null, newStack, program, color, light, draw);

                return;
            }

            /* The entry that only adds the brightness of a form drawn in pieces: its surfaces were drawn by the pieces */
            /* The second pass (the near faces) of a soft BOBJ model: the surfaces and their glint only. The first pass (the far faces) did the rest (the outline, its glow and its depth), once */
            if (SoftReplay.isSurfacesOnly())
            {
                ColorLimbDraw.run(model.model, SoftTransparencyBrightness.plan(colorPlan, color.a), (plan) ->
                    ModelSurfaceColorPass.render(SoftReplay.isLuminousDeferred() ? plan.withoutLuminous() : plan, colorBounds, false, newStack, program, color, light, draw, draw));

                if (glintTable != null)
                {
                    Runnable nearGlint = () -> GlintModelPass.render(GlintElementViews.baseOf(glintTable), color.a, GlintFamily.ENTITY, model.model, newStack, modelTexture, light, (selected, tint, illumination) ->
                        geometry.apply(() -> model.render(newStack, selected, tint, illumination, overlay, null, shapeKeys, Map.of(), false)).run());

                    if (model.model instanceof BOBJModel)
                    {
                        GlintModelPass.supportingFormUv(nearGlint);
                    }
                    else
                    {
                        GlintModelPass.mirroringFormUv(nearGlint);
                    }
                }

                return;
            }

            if (SoftTransparencyBrightness.isOnly())
            {
                ColorPassPlan glows = SoftTransparencyBrightness.isOnlyGlow() ? colorPlan.glowOnly() : ColorPassPlan.EMPTY;

                ColorLimbDraw.run(model.model, SoftTransparencyBrightness.plan(glows, color.a), (plan) -> ModelSurfaceColorPass.renderAddedPasses(plan, colorBounds, newStack, program, color, draw));

                return;
            }

            /* The entry that draws only the glint over the outline of a form drawn in pieces, after their depth is stamped: with the front surfaces in the depth buffer only the rim of the shell passes */
            if (SoftGlintDefer.isOnly())
            {
                /* The shells are inverted boxes drawn with the culling of the draw, not of the passes of the faces */
                if (outlineTable != null)
                {
                    /* The body is translucent: the faces of the outline that must stay hidden (the ones in front of another part) pass the depth of the stamp, and their color is hidden by the
                     * silhouette of the body (see shellColor): so is their glint. The own program of the glint discards where it is set, and so does the glint program of a pack that was patched (the
                     * draw of the outline sets it through the mask it is given) */
                    int hidden = bodySilhouette(model, newStack, overlay, shapeKeys, textures, originalMaterials);
                    /* Each group of shells that the same glints reach is drawn with those glints (render layers) */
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

                return;
            }

            /* The luminous paints and the glows redraw the outline (Geometry) too, as part of the form. A replay of the soft queue does not
             * (the outline of a soft form is drawn at once, not sorted). */
            /* The outline that is drawn before the body also takes these redraws before the body (see below): after it, the body cannot paint over
             * the faces of the outline that sit in front of another part (under the head), and the glow showed them */
            boolean shellFirst = outlineTable != null && shellPlain && SoftReplay.drawsShell() && SoftReplay.drawsLive();

            /* A glow of a color modifier that reaches the whole form is made by the outline with its own glow (the same halo, the same bloom of
             * a shader pack, the same hidden faces) and not by a redraw: the intensity and the radius are added to the glow of every layer */
            float glowIntensity = 0F;
            float glowRadius = 0F;
            float[] glowColor = new float[3];

            for (ColorPassPlan.Step step : shellFirst && !splitColor ? colorPlan.passes(ColorPassPlan.Kind.GLOW) : List.<ColorPassPlan.Step>of())
            {
                if (isWholeGlow(step))
                {
                    glowIntensity += step.d();
                    glowRadius = Math.max(glowRadius, step.e());
                    glowColor[0] += step.a() * step.d();
                    glowColor[1] += step.b() * step.d();
                    glowColor[2] += step.c() * step.d();
                }
            }

            OutlineGeometryTable shells = splitColor && SoftReplay.drawsShell() && SoftReplay.drawsLive() ? groupGlows(outlineTable, groups)
                : glowIntensity > 0F ? outlineTable.withExtraGlow(glowIntensity, glowRadius, packTint(glowColor, glowIntensity)) : outlineTable;
            /* The shells of a form with body parts are left for the end of its group, to be drawn with the silhouette of every body of it (see OutlineGroupShells) */
            boolean grouped = outlineTable != null && this.canGroupShells(model, shells, colorPlan, glintTable, color, shellAlpha, stencilMap, splitColor, bodyOff);

            if (grouped)
            {
                this.deferGroupShells(model, newStack, shells, shellAlpha, light, shellTexture, overlay, shapeKeys, textures, originalMaterials, program, glintTable, elements, modelTexture, colorPlan, colorBounds, color);
            }

            ModelSurfaceColorPass.Draw added = shells == null || !SoftReplay.drawsLive() ? draw : shellFirst || splitColor || grouped ? draw
                : (selected, tint, illumination) ->
                geometry.apply(() ->
                {
                    if (!bodyOff)
                    {
                        model.render(newStack, selected, tint, illumination, overlay, stencilMap, shapeKeys, textures, originalMaterials);
                    }

                    OutlineGeometryRenderer.redraw(model, newStack, shells, selected, tint, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PAINT);
                }).run();
            ModelSurfaceColorPass.Draw shellOnly = (selected, tint, illumination) ->
                geometry.apply(() -> OutlineGeometryRenderer.redraw(model, newStack, shells, selected, tint, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PAINT)).run();

            /* The color effects that run in the first draw (tint, paint, grade, with their masks) work in the program of the model, which the
             * own program of the outline does not have: while one is on, the outline is part of that draw instead of having its own pass.
             * It is the route of a shader pack: one color per layer, the image or a white one. */
            /* The glint over the outline in the first draw of a color effect: it goes right after the color of the outline and before the body, once (see below) */
            AtomicReference<Runnable> glintFirst = new AtomicReference<>();
            /* The silhouette of a translucent body (see below), which hides the outline of this draw where the body is */
            int[] firstMask = {0};
            ModelSurfaceColorPass.Draw first = shells == null || shellPlain || !SoftReplay.drawsShell() || splitColor || grouped ? draw : (selected, tint, illumination) ->
                geometry.apply(() ->
                {
                    /* The outline goes before the body, as its own pass does: it writes no depth and the body paints over it wherever the body is, so only the rim around the silhouette
                     * is left. After the body the depth test left the faces that stand in front of it (the ones between the limbs) */
                    withBodyMask(selected, firstMask[0], () ->
                        OutlineGeometryRenderer.redraw(model, newStack, shells, selected, new Color().set(1F, 1F, 1F, tint.a), illumination, shellTexture, OutlineGeometryRenderer.Redraw.FIRST, null, firstMask[0]));

                    /* The glint over it goes the same way: drawn after the body, tested against the depth of the outline, it showed on the faces that stand in front of another part
                     * (their color is painted over by the body, but their depth is not). Every time the outline is drawn, not once: a soft form runs this draw twice (the far faces and then
                     * the near ones) and the outline of the second pass is drawn over the glint of the first */
                    Runnable overOutline = glintFirst.get();

                    if (overOutline != null)
                    {
                        overOutline.run();
                    }

                    if (!bodyOff)
                    {
                        model.render(newStack, selected, tint, illumination, overlay, stencilMap, shapeKeys, textures, originalMaterials);
                    }
                }).run();

            /* The shell of the first draw with nothing of the body, for the colour pass a group of shells has of its own when the render layers give it another plan or opacity */
            Function<ColorElementPlans.Group, ModelSurfaceColorPass.Draw> shellFirstDraw = (group) -> (selected, tint, illumination) ->
                geometry.apply(() -> withBodyMask(selected, firstMask[0], () ->
                    OutlineGeometryRenderer.redraw(model, newStack, shells, selected, new Color().set(1F, 1F, 1F, tint.a), illumination, shellTexture, OutlineGeometryRenderer.Redraw.FIRST, shells.stylesOf(group.membership()), firstMask[0]))).run();
            /* The glows and luminous paints of a group of shells: only its layers */
            Function<ColorElementPlans.Group, ModelSurfaceColorPass.Draw> shellOnlyDraw = (group) -> (selected, tint, illumination) ->
                geometry.apply(() -> OutlineGeometryRenderer.redraw(model, newStack, shells, selected, tint, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PAINT, shells.stylesOf(group.membership()))).run();

            /* The color of the outline goes before the body, which covers what is not the rim (its depth goes after the body, before the
             * redraws). A queue that is drawn after the shader pack composed the frame has no pack to follow. A body that leaves depth alone
             * has the outline drawn after the depth stamp instead (see ModelFormSoftDraw). */
            AtomicReference<Predicate<OutlineGeometryStyle>> liveLayers = new AtomicReference<>();
            /* The silhouette of a translucent body, which hides the outline where the body is: the glint over the outline is hidden by it too */
            int[] shellMask = {0};
            /* The glint over the shells goes after the frame once, not for every pass of the colour effects (see deferShellGlint) */
            boolean[] shellGlintDeferred = {false};

            if (shells != null && !grouped && SoftReplay.drawsShell() && (splitColor ? anyPlain : shellPlain))
            {
                Runnable pass = () ->
                {
                    if (!splitColor)
                    {
                        liveLayers.set(this.shellColor(model, newStack, shells, shellAlpha, color.a, light, shellTexture, overlay, shapeKeys, textures, originalMaterials, glintTable, shellMask));

                        return;
                    }

                    /* Each group of shells without an effect of the shader has its own pass, with its opacity */
                    List<Predicate<OutlineGeometryStyle>> limits = new ArrayList<>();
                    List<Predicate<OutlineGeometryStyle>> lives = new ArrayList<>();

                    for (ColorElementPlans.Group group : groups)
                    {
                        if (group.plan().shaderSteps().isEmpty())
                        {
                            Predicate<OutlineGeometryStyle> only = shells.stylesOf(group.membership());
                            int[] mask = {0};

                            limits.add(only);
                            lives.add(this.shellColor(model, newStack, shells, group.opacity(), color.a, light, shellTexture, overlay, shapeKeys, textures, originalMaterials, glintTable, mask, only));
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

            /* With a shader pack the luminous paints do not go through the program of the pack, which would light them again: they are drawn
             * after the pack composed the frame, with the program of ours, as 2.2 does with its frame-end overlay */
            boolean afterPack = VanillaFormColorPass.usesPack() && !SoftReplay.isPostComposite() && stencilMap == null;

            /* The glint over the outline is drawn here too, before the body, which paints over what it covers as it does over the color of the
             * outline: drawn after the body, tested by depth, it showed the faces of the outline that sit in front of another part (under the head) */
            /* The glow of the outline goes here too, before the body, which paints over what it covers: after the body it showed the faces of the
             * outline that sit in front of another part (under the head), as the glint did */
            if (shellFirst && !grouped)
            {
                OutlineGeometryRenderer.glow(model, newStack, shells, shellAlpha, shellTexture, program, shellMask[0] != 0 ? shellMask[0] : firstMask[0]);
            }

            /* The glint over the outline is drawn before the body: in its own pass when the outline has one, and in the first draw of a color effect, after the color of the outline, when
             * the outline is part of that draw */
            boolean shellGlint = shells != null && glintTable != null && SoftReplay.drawsShell();

            if (shellGlint && !grouped)
            {
                /* Each group of shells that the same glints reach is drawn with those glints (render layers) */
                GlintElementViews overShells = GlintElementViews.of(glintTable, shells);
                Runnable glintOver = () -> GlintModelPass.beforeBody(() -> overShells.eachShellGroup((view, layers, membership) -> GlintModelPass.render(view, FlatShellRoutes.shellGlint(elements.opacityOf(membership, shellAlpha)), GlintFamily.ENTITY, model.model, newStack, modelTexture, light, (selected, tint, illumination) ->
                    OutlineGeometryRenderer.redraw(model, newStack, shells, selected, tint, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PLAIN, GlintElementViews.both(liveLayers.get(), layers), shellMask[0] != 0 ? shellMask[0] : firstMask[0]))));
                Runnable glintShell = () ->
                {
                    /* Its own program discards where the mask is set, as the color of the outline does; the program of a pack has no mask (its outline is cut by the pack) */
                    int hidden = shellMask[0] != 0 ? shellMask[0] : firstMask[0];


                    if (hidden != 0 && (!VanillaFormColorPass.usesPack() || packGlintMasks()))
                    {
                        GlintModelPass.withBodyMask(hidden, glintOver);
                    }
                    else if (hidden != 0 && (shellGlintDeferred[0] || this.deferShellGlint(model, newStack, overlay, shapeKeys, textures, originalMaterials, firstMask, shellMask, glintOver)))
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
                    /* The hull of a BOBJ mesh is the whole mesh pushed out: with a pack the glint is cut by the texture of the model where its program has the mask */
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

            /* A translucent body cannot paint over the faces of the outline that must stay hidden (the ones inside it, or in front of another part): they showed through it by what it lets
             * through, more as the form got more transparent. The silhouette of the body hides them, as it does for the outline of a form with no color effect (see shellColor) */
            if (shells != null && !shellPlain && SoftReplay.drawsShell() && (bodyOff || shellAlpha < 1F || color.a < 1F || translucentBones(model) || OutlineGroupShells.usesPremask()))
            {
                firstMask[0] = bodySilhouette(model, newStack, overlay, shapeKeys, textures, originalMaterials);
            }

            /* The render layers gave the shells other plans or opacities than the body's: each group of shells has its own colour pass, before the body as the first draw puts them */
            if (splitColor)
            {
                for (ColorElementPlans.Group group : groups)
                {
                    Color groupTint = color.copy();

                    groupTint.a = group.opacity();

                    boolean coloured = !group.plan().shaderSteps().isEmpty();

                    ColorLimbDraw.run(model.model, SoftTransparencyBrightness.plan(group.plan(), group.opacity()), (plan) ->
                    {
                        if (coloured && SoftReplay.drawsShell())
                        {
                            ModelSurfaceColorPass.render(plan.shaderSteps(), colorBounds, false, newStack, program, groupTint, light, shellFirstDraw.apply(group), shellFirstDraw.apply(group));
                        }

                        /* The glows and luminous paints of a group with no effect of the shader go before the body, as the outline of the own pass does */
                        if (!coloured && SoftReplay.drawsShell() && SoftReplay.drawsLive())
                        {
                            ModelSurfaceColorPass.renderAddedPasses(new ColorPassPlan(plan.steps().stream().filter((step) -> !isWholeGlow(step)).toList()), colorBounds, newStack, program, groupTint, shellOnlyDraw.apply(group));
                        }
                    });
                }

                Runnable overShell = glintFirst.get();

                if (overShell != null)
                {
                    overShell.run();
                }
            }

            ColorLimbDraw.run(model.model, SoftTransparencyBrightness.plan(colorPlan, color.a), (plan) ->
            {
                ColorPassPlan luminous = afterPack && !bodyOff ? plan.luminousOnly() : ColorPassPlan.EMPTY;
                boolean deferred = !luminous.isEmpty() && this.deferLuminous(model, newStack, program, color, overlay, colorBounds, luminous, shapeKeys, textures, originalMaterials, splitColor ? null : shells, shellTexture);

                if (deferred)
                {
                    SoftReplay.markLuminousDeferred();
                }

                /* The glows and luminous paints of the color modifiers on the outline, before the body */
                if (shellFirst && !splitColor)
                {
                    ColorPassPlan rest = deferred ? plan.withoutLuminous() : plan;

                    ModelSurfaceColorPass.renderAddedPasses(new ColorPassPlan(rest.steps().stream().filter((step) -> !isWholeGlow(step)).toList()), colorBounds, newStack, program, color, shellOnly);
                }

                ModelSurfaceColorPass.render(deferred ? plan.withoutLuminous() : plan, colorBounds, false, newStack, program, color, light, first, added);
            });

            /* The glows and luminous paints of the groups of shells that have an effect of the shader, over the body as the added draw does when one plan has both */
            if (splitColor && shells != null && SoftReplay.drawsLive())
            {
                for (ColorElementPlans.Group group : groups)
                {
                    if (!group.plan().shaderSteps().isEmpty())
                    {
                        Color groupTint = color.copy();

                        groupTint.a = group.opacity();

                        ColorLimbDraw.run(model.model, SoftTransparencyBrightness.plan(group.plan(), group.opacity()), (plan) ->
                            ModelSurfaceColorPass.renderAddedPasses(plan, colorBounds, newStack, program, groupTint, shellOnlyDraw.apply(group)));
                    }
                }
            }

            /* The depth of the outline (Geometry) goes right after the body, before the glint when the glint of the outline is drawn after
             * the body and tests against it. When the glint of the outline was drawn before the body, the depth goes after the glint of the
             * body: the faces of the outline that sit in front of another part (under the head) are painted over by the body, but their depth
             * would hide the glint of the part behind them. A replay of the soft queue writes none: the depth of a soft form waits for the
             * order of the queue. */
            Runnable shellDepth = () ->
            {
                if (shells != null && !grouped && SoftReplay.drawsLive())
                {
                    /* A replay of the soft queue writes no depth of the outline: the depth of a translucent form waits for the order of the queue, and the depth of the hull written between the passes
                     * of a form of one entry changed which faces the glint of the near pass is seen on (the author found it with the switch of the experiment) */
                    /* Shells that are not opaque (a Color Alpha in their render layer) write no depth: the queue of the soft forms draws them sorted, and the depth would hide what is drawn after them
                     * behind the outline, which is seen through it */
                    if (!SoftReplay.isReplaying() && SoftOpacityPolicy.classify(shellAlpha) == SoftClass.OPAQUE)
                    {
                        int rim = shellMask[0] != 0 ? shellMask[0] : firstMask[0];

                        if (!bodyOff)
                        {
                            /* The depth of the shells goes only outside the silhouette of the whole group when there is one: what stands inside it belongs to the bodies */
                            OutlineGeometryRenderer.drawDepth(model, newStack, shells, shellTexture, OutlineGroupShells.usesPremask() && !VanillaFormColorPass.usesPack() ? OutlineGroupShells.premask() : 0);
                        }
                        else if (rim != 0 && !VanillaFormColorPass.usesPack())
                        {
                            /* An invisible body hides nothing behind it, so the hull does not write its depth; but then nothing of this form wrote any, and what is drawn after it (other entities)
                             * painted over its outline. Only the rim writes it: the silhouette of the body discards the rest */
                            OutlineGeometryRenderer.drawDepth(model, newStack, shells, shellTexture, rim);
                        }
                    }

                    if (!shellFirst)
                    {
                        OutlineGeometryRenderer.glow(model, newStack, shells, shellAlpha, shellTexture, program, shellMask[0] != 0 ? shellMask[0] : firstMask[0]);
                    }
                }
            };

            if (!shellGlint)
            {
                shellDepth.run();
            }

            /* The glint binds its own texture, so the textures of the form stay out of its draw */
            boolean shellInGlint = shells != null && SoftReplay.drawsLive() && !shellGlint;
            GlintElementViews views = GlintElementViews.of(glintTable, shellInGlint ? shells : null);
            Runnable glint = views.isWhole() ? () -> GlintModelPass.render(glintTable, color.a, GlintFamily.ENTITY, model.model, newStack, modelTexture, light, (selected, tint, illumination) ->
                geometry.apply(() ->
                {
                    model.render(newStack, selected, tint, illumination, overlay, null, shapeKeys, Map.of(), false);

                    /* Every glint covers the outline (Geometry) too, as part of the form; the one drawn before the body already did, unless the
                     * outline is drawn in the first draw with color effects. A replay of the soft queue does not */
                    if (shellInGlint)
                    {
                        OutlineGeometryRenderer.redraw(model, newStack, shells, selected, tint, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PLAIN);
                    }
                }).run())
                /* The glints do not all reach the base and the shells (render layers): the base takes the ones that reach it, and each group of shells the ones that reach it */
                : () ->
                {
                    GlintModelPass.render(views.base(), color.a, GlintFamily.ENTITY, model.model, newStack, modelTexture, light, (selected, tint, illumination) ->
                        geometry.apply(() -> model.render(newStack, selected, tint, illumination, overlay, null, shapeKeys, Map.of(), false)).run());

                    /* The shells only when this draw is the one that makes their glint (not when it was made before the body): with none, the views have no groups and would give the whole table */
                    if (shellInGlint)
                    {
                        views.eachShellGroup((view, layers, membership) -> GlintModelPass.render(view, FlatShellRoutes.shellGlint(elements.opacityOf(membership, shellAlpha)), GlintFamily.ENTITY, model.model, newStack, modelTexture, light, (selected, tint, illumination) ->
                            geometry.apply(() -> OutlineGeometryRenderer.redraw(model, newStack, shells, selected, tint, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PLAIN, layers)).run()));
                    }
                };

            /* The glint over the body: an invisible body has none (the glint of the shells was drawn before it, with its own passes) */
            if (bodyOff)
            {
                /* Nothing to draw */
            }
            else if (model.model instanceof BOBJModel)
            {
                GlintModelPass.supportingFormUv(glint);
            }
            else
            {
                GlintModelPass.mirroringFormUv(glint);
            }

            if (shellGlint)
            {
                shellDepth.run();
            }
        };

        ModelFormSoftDraw.MeshDraw result = !splitColor ? whole : (geometry) ->
        {
            /* The shells are drawn with the opacity each group has (the alphas that reach its render layers) */
            Runnable draw = whole.wrap(geometry);

            return () -> ShellOpacity.with(elements.shellOpacities(), draw);
        };

        /* The draw may be replayed from a queue, when the flags of the form are not set any more: they are put back for its duration */
        return (geometry) ->
        {
            Runnable draw = result.wrap(geometry);

            return () ->
            {
                boolean previous = this.bodyHidden;
                boolean previousSolid = solidLimbs;

                this.bodyHidden = bodyOff;
                solidLimbs = bodyOff;

                try
                {
                    draw.run();
                }
                finally
                {
                    this.bodyHidden = previous;
                    solidLimbs = previousSolid;
                }
            };
        };
    }

    /**
     * Whether the shells of this draw can be left for the end of the group of the form (see {@link OutlineGroupShells}): the plain case only, an opaque cubic or BOBJ form with no shader pack and no color effect (luminous, glow and the glint over
     * the shells are fine without a pack: they go in the group too), drawn live in a group that is open. Everything else keeps drawing its shells before its body.
     */
    private boolean canGroupShells(ModelInstance model, OutlineGeometryTable shells, ColorPassPlan colorPlan, GlintTable glintTable, Color color, float shellAlpha, StencilMap stencilMap, boolean splitColor, boolean bodyOff)
    {
        return OutlineGroupShells.isOpen() && !OutlineGroupShells.usesPremask() && shells != null && !shells.isEmpty() && (model.model instanceof Model || model.model instanceof BOBJModel)
            && stencilMap == null && !BBSRendering.isIrisShadowPass() && (!VanillaFormColorPass.usesPack() || plainUnderPack(shells, colorPlan, glintTable))
            && SoftReplay.drawsLive() && SoftReplay.drawsShell() && !SoftReplay.isPostComposite() && !SoftReplay.isReplaying()
            && !splitColor && (colorPlan.isEmpty() || !colorPlan.shaderSteps().isEmpty())
            && color.a >= 1F && shellAlpha >= 1F && !translucentBones(model) && !bodyOff;
    }

    /**
     * Under a shader pack only the plainest shells join the group: the color of an opaque outline, with no glow, no luminous layer (the pack blooms them, and they are drawn after its frame), no glint and no color
     * effect, whose pass and programs the pack owns. The program of the pack hides them by the silhouette of the group where it was patched to read it (see PackBodyMask) and by the depth where it was not.
     */
    private static boolean plainUnderPack(OutlineGeometryTable shells, ColorPassPlan colorPlan, GlintTable glintTable)
    {
        return colorPlan.isEmpty() && glintTable == null && !shells.hasLuminous() && !shells.hasGlow();
    }

    /** Runs a draw of the group later, with the pose the model has now and the light state of the draw put back. */
    private static Consumer<Runnable> groupLater(ModelInstance model)
    {
        Consumer<Runnable> pose = poseOf(model);
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

        return (draw) -> pose.accept(() ->
        {
            gameRenderer.getLightmapTextureManager().enable();
            gameRenderer.getOverlayTexture().setupOverlayColor();

            try
            {
                draw.run();
            }
            finally
            {
                gameRenderer.getOverlayTexture().teardownOverlayColor();
                gameRenderer.getLightmapTextureManager().disable();
            }
        });
    }

    /** The body of this draw in flat white, for the silhouette of its group: the matrices, the pose and the shape keys of now are kept for when the group asks for it. */
    private static Runnable groupBody(ModelInstance model, MatrixStack stack, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials)
    {
        MatrixStack copy = SoftFlatDraw.copyOf(stack);
        ShapeKeys frozen = keys.copy();
        Consumer<Runnable> later = groupLater(model);

        /* With a shader pack the body goes through the native programs of the game, as the silhouette of a translucent body does */
        return () -> later.accept(() -> VanillaFormColorPass.forcingNativePrograms(() -> withCulling(model, () ->
            model.render(copy, BBSShaders::getModel, new Color().set(1F, 1F, 1F, 1F), LightmapTextureManager.MAX_LIGHT_COORDINATE, overlay, null, frozen, textures, originalMaterials))));
    }

    /** Leaves the shells of this draw for the end of the group: the pose, the matrices and the shape keys of now are kept, and the light state of the draw is put back for them. */
    private void deferGroupShells(ModelInstance model, MatrixStack stack, OutlineGeometryTable shells, float opacity, int light, Link texture, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, Supplier<ShaderProgram> program, GlintTable glintTable, ColorElementPlans elements, int modelTexture, ColorPassPlan colorPlan, ColorBounds colorBounds, Color color)
    {
        MatrixStack copy = SoftFlatDraw.copyOf(stack);
        Consumer<Runnable> later = groupLater(model);

        OutlineGradientAnchor anchor = OutlineGradientAnchor.current();

        OutlineGroupShells.defer((mask) -> OutlineGradientAnchor.with(anchor, () -> later.accept(() ->
            {
                try
                {
                    /* The order of a form that draws its outline after its body: the color, the halo, the depth the glint is tested against, and the glint (it discards what the silhouette covers) */
                    if (colorPlan.isEmpty())
                    {
                        OutlineGeometryRenderer.drawColor(model, copy, shells, opacity, light, texture, null, mask);
                    }
                    else
                    {
                        /* A color effect that reaches the shells draws them in its own passes, with the program of the model, as the first draw of the form does before its body */
                        ModelSurfaceColorPass.Draw first = (selected, tint, illumination) -> withBodyMask(selected, mask, () ->
                            OutlineGeometryRenderer.redraw(model, copy, shells, selected, new Color().set(1F, 1F, 1F, tint.a), illumination, texture, OutlineGeometryRenderer.Redraw.FIRST, null, mask));
                        ModelSurfaceColorPass.Draw added = (selected, tint, illumination) ->
                            OutlineGeometryRenderer.redraw(model, copy, shells, selected, tint, illumination, texture, OutlineGeometryRenderer.Redraw.PAINT);

                        ColorLimbDraw.run(model.model, SoftTransparencyBrightness.plan(colorPlan, color.a), (plan) -> ModelSurfaceColorPass.render(plan, colorBounds, false, copy, program, color, light, first, added));
                    }

                    if (shells.hasGlow() && colorPlan.isEmpty())
                    {
                        OutlineGeometryRenderer.glow(model, copy, shells, opacity, texture, program, mask);
                    }

                    OutlineGeometryRenderer.drawDepth(model, copy, shells, texture, mask);

                    if (glintTable != null)
                    {
                        GlintElementViews overShells = GlintElementViews.of(glintTable, shells);

                        Runnable glintShell = () -> GlintModelPass.withBodyMask(mask, () -> overShells.eachShellGroup((view, layers, membership) -> GlintModelPass.render(view, FlatShellRoutes.shellGlint(elements.opacityOf(membership, opacity)), GlintFamily.ENTITY, model.model, copy, modelTexture, light, (selected, tint, illumination) ->
                            OutlineGeometryRenderer.redraw(model, copy, shells, selected, tint, illumination, texture, OutlineGeometryRenderer.Redraw.PLAIN, layers, mask))));

                        /* The hull of a BOBJ mesh makes its own Form mapping, as the glint over its outline does before the body */
                        if (model.model instanceof BOBJModel)
                        {
                            GlintModelPass.supportingFormUv(() -> GlintModelPass.withModelMask(glintShell));
                        }
                        else
                        {
                            GlintModelPass.mirroringFormUv(glintShell);
                        }
                    }
                }
                finally
                {
                    if (mask != 0)
                    {
                        RenderSystem.setShaderTexture(3, 0);
                    }
                }
            })));
    }

    /** @return whether the model has geometry and every limb that has it has no opacity (the form alpha times the one of the limb) */
    private static boolean everyLimbHidden(ModelInstance model, float formAlpha)
    {
        if (model.model instanceof BOBJModel bobj)
        {
            BOBJModelVAO vao = bobj.getVao();

            if (vao == null)
            {
                return false;
            }

            /* The alphas of the bones are in the vertices: the update reads the pose of now */
            vao.updateVertexAlpha();

            return vao.isEveryVertexHidden();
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

    /**
     * Queues the luminous paints of the form (and of its outline) to the queue that is drawn after the shader pack composed the frame, with
     * the pose the form has now, and draws them there with the programs of BBS: flat, with no light or shadow of the pack to touch them.
     *
     * @return whether they were queued; otherwise the caller draws them now, with the program of the pack
     */
    /**
     * The pose a draw made later (the queue after the shader pack) has to put back before it draws, as a function that runs the draw with it: the groups of a cubic model, the bones of a
     * BOBJ one (the armature is shared by every form that uses the model); {@code null} for another kind of model.
     */
    private static Consumer<Runnable> poseOf(ModelInstance model)
    {
        if (model.model instanceof Model cubic)
        {
            ModelPoseSnapshot pose = ModelPoseSnapshot.capture(cubic.getAllGroups());

            return pose::during;
        }

        if (model.model instanceof BOBJModel bobj)
        {
            BobjPoseSnapshot pose = BobjPoseSnapshot.capture(bobj.getArmature());

            return pose::during;
        }

        return null;
    }

    /**
     * The glint over the shells of a form with colour effects, behind the silhouette of the body (a translucent or invisible body), under a shader pack whose program cannot hide it: it goes after
     * the frame with the own program of the glint, which reads the mask, with the pose of now and the mask made again there (the masks the draw uses are put in the arrays it reads and put back).
     *
     * @return whether it was queued; otherwise the caller draws it now, as it did
     */
    /** @return whether the glint program of the pack reads the silhouette of the body (it was patched): the glint over the shells then stays in the pass of the pack, behind the mask */
    private static boolean packGlintMasks()
    {
        return VanillaFormColorPass.usesPack() && PackBodyMask.supports(GameRenderer.getRenderTypeArmorEntityGlintProgram());
    }

    private boolean deferShellGlint(ModelInstance model, MatrixStack stack, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, int[] firstMask, int[] shellMask, Runnable glintOver)
    {
        Consumer<Runnable> pose = poseOf(model);

        if (pose == null || !canDrawAfterPack() || SoftReplay.isPostComposite() || packGlintMasks() || PackBodyMask.supports(GameRenderer.getRenderTypeEntityTranslucentCullProgram()))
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

    private boolean deferLuminous(ModelInstance model, MatrixStack stack, Supplier<ShaderProgram> program, Color color, int overlay, ColorBounds bounds, ColorPassPlan luminous, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, OutlineGeometryTable shells, Link shellTexture)
    {
        Consumer<Runnable> pose = poseOf(model);

        if (pose == null || !canDrawAfterPack())
        {
            return false;
        }

        MatrixStack copy = SoftFlatDraw.copyOf(stack);
        Color tint = color.copy();
        ShapeKeys frozen = keys.copy();

        return SoftFlatDraw.deferPostComposite(false, false, true, () -> SoftFlatDraw.eyeDistanceSq(copy), () -> pose.accept(() -> VanillaFormColorPass.forcingNativePrograms(() ->
        {
            GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;
            ModelSurfaceColorPass.Draw draw = (selected, shade, illumination) ->
            {
                model.render(copy, selected, shade, illumination, overlay, null, frozen, textures, originalMaterials);

                if (shells != null)
                {
                    OutlineGeometryRenderer.redraw(model, copy, shells, selected, shade, illumination, shellTexture, OutlineGeometryRenderer.Redraw.PAINT);
                }
            };

            gameRenderer.getLightmapTextureManager().enable();
            gameRenderer.getOverlayTexture().setupOverlayColor();

            try
            {
                ModelSurfaceColorPass.renderAddedPasses(luminous, bounds, copy, program, tint, draw);
            }
            finally
            {
                gameRenderer.getOverlayTexture().teardownOverlayColor();
                gameRenderer.getLightmapTextureManager().disable();
            }
        })));
    }

    /**
     * Whether a draw queued after the shader pack composed the frame can be hidden by what is in front of it: it needs the depth of the
     * scene, which the setting {@code postCompositeDepth} puts back. Without it the queue draws with no depth test, and the inside of the
     * outline and the paint would show through everything, so they stay on the route of the pack.
     */
    private static boolean canDrawAfterPack()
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
            bobj.getVao().setSolidAlpha(true);

            try
            {
                draw.run();
            }
            finally
            {
                bobj.getVao().setSolidAlpha(false);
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
     * The color pass of the outline (Geometry). With a shader pack its luminous layers are drawn after the pack composed the frame, with the
     * own program (flat, every mode of color and texture), and the rest of the layers go through the pack now. After the pack the body
     * cannot paint over the outline, as it does in the normal order, so the outline is discarded where a mask of the silhouette of the
     * body is set (the faces in front of another part, under the head, are hidden). Only cubic models: the hull of a BOBJ mesh is made
     * from the pose it has at the moment of the draw.
     */
    private Predicate<OutlineGeometryStyle> shellColor(ModelInstance model, MatrixStack stack, OutlineGeometryTable shells, float opacity, float bodyAlpha, int light, Link texture, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, GlintTable glint)
    {
        return this.shellColor(model, stack, shells, opacity, bodyAlpha, light, texture, overlay, keys, textures, originalMaterials, glint, new int[1]);
    }

    /** @param maskOut receives the texture of the silhouette of the body that hides the outline (0 for none), for the glint over it */
    private Predicate<OutlineGeometryStyle> shellColor(ModelInstance model, MatrixStack stack, OutlineGeometryTable shells, float opacity, float bodyAlpha, int light, Link texture, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, GlintTable glint, int[] maskOut)
    {
        return this.shellColor(model, stack, shells, opacity, bodyAlpha, light, texture, overlay, keys, textures, originalMaterials, glint, maskOut, null);
    }

    /** @param limit the layers this call draws (the ones of a group of shells), or {@code null} for all */
    private Predicate<OutlineGeometryStyle> shellColor(ModelInstance model, MatrixStack stack, OutlineGeometryTable shells, float opacity, float bodyAlpha, int light, Link texture, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, GlintTable glint, int[] maskOut, Predicate<OutlineGeometryStyle> limit)
    {
        Predicate<OutlineGeometryStyle> now = null;
        /* A form that is not opaque does not cover what is behind it, so the body cannot paint over the faces of the outline that must stay
         * hidden: every layer goes through the mask of the silhouette of the body, which only the own program reads */
        /* The body decides too: a translucent body does not paint over the inner faces of shells that are opaque (a Color Alpha in another render layer), and they would show through it */
        boolean translucent = opacity < 1F || bodyAlpha < 1F || translucentBones(model) || this.bodyHidden;
        /* A program of the pack that reads the silhouette of the body keeps the outline in the pass of the pack (its light, its bloom), hidden by it */
        /* An invisible body leaves the glint over the shells with no mask in the pass of the pack (its program is not asked to hide it there): when there is a glint, and the shells can be drawn after the
         * frame, with the own program of the glint that reads the mask, they go there, the glint with them. Without a glint they stay in the pass, where the pack blooms them */
        boolean afterFrame = this.bodyHidden && glint != null && !glint.isEmpty() && VanillaFormColorPass.usesPack() && !packGlintMasks() && !SoftReplay.isPostComposite() && poseOf(model) != null && canDrawAfterPack();
        /* The program of the pack discards what has less than about a tenth of opacity (its alpha test), so an outline of a form that fades below that vanished at once, where the glint fades down to 0:
         * when it can be drawn after the frame, with the own program (no alpha test), it goes there. It loses the bloom of the pack only in that last stretch of the fade */
        boolean faint = opacity > 0F && opacity < PACK_ALPHA_TEST && FlatShellRoutes.faintAfterFrame() && VanillaFormColorPass.usesPack() && !SoftReplay.isPostComposite() && poseOf(model) != null && canDrawAfterPack();
        boolean inPassMask = translucent && !afterFrame && !faint && VanillaFormColorPass.usesPack() && PackBodyMask.supports(GameRenderer.getRenderTypeEntityTranslucentCullProgram());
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
                        model.render(copy, BBSShaders::getModel, new Color().set(1F, 1F, 1F, 1F), LightmapTextureManager.MAX_LIGHT_COORDINATE, overlay, null, frozen, textures, originalMaterials)));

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

        /* The silhouette of the body hides the outline where the body (translucent as it is) is: the own program reads it with no shader pack, and the
         * patched program of the pack with one */
        int mask = 0;
        /* A form of a group with the silhouette of the whole made before draws its shells hidden by it, opaque or not (and with a pack, where the program reads it) */
        int union = OutlineGroupShells.usesPremask() ? OutlineGroupShells.premask() : translucent && !VanillaFormColorPass.usesPack() ? OutlineGroupShells.unionMask() : 0;

        if (union != 0)
        {
            /* A form of a group hides its shells where any body of the group is */
            mask = union;
            maskOut[0] = mask;
        }
        else if (translucent && (!VanillaFormColorPass.usesPack() || inPassMask))
        {
            int[] silhouette = {0};
            Runnable draw = () -> silhouette[0] = OutlineBodyMask.render(() -> withCulling(model, () ->
                model.render(stack, BBSShaders::getModel, new Color().set(1F, 1F, 1F, 1F), LightmapTextureManager.MAX_LIGHT_COORDINATE, overlay, null, keys, textures, originalMaterials)));

            if (VanillaFormColorPass.usesPack())
            {
                /* Inside the pass of a shader pack the body would go through the programs of the pack: the native ones draw it, with the lightmap and the
                 * overlay that its program multiplies the alpha and the color by bound for the draw (the slots are put back) */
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
            }
            else
            {
                draw.run();
            }

            mask = silhouette[0];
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

    /** The mesh without colour effects, used as the depth-only stamp of several soft bones. */
    private Runnable stampDraw(ModelInstance model, MatrixStack newStack, Supplier<ShaderProgram> program, Color color, int light, int overlay, ShapeKeys shapeKeys, Map<String, Link> textures, boolean originalMaterials)
    {
        return () -> model.render(newStack, program, color, light, overlay, null, shapeKeys, textures, originalMaterials);
    }

    public void captureMatrices(ModelInstance model)
    {
        model.captureMatrices(this.bones);
    }

    /** The bone each armor slot is attached to, its ancestors and the nearest one with geometry: the limb the armor dresses. */
    private void logAnchors(ModelInstance model)
    {
        if (!(model.model instanceof Model cubic))
        {
            return;
        }

        for (Map.Entry<ArmorType, ArmorSlot> entry : model.armorSlots.entrySet())
        {
            ModelGroup anchor = null;

            for (ModelGroup group : cubic.getAllGroups())
            {
                if (group.id.equals(entry.getValue().group))
                {
                    anchor = group;
                }
            }

            StringBuilder chain = new StringBuilder();
            String limb = "none";

            for (ModelGroup group = anchor; group != null; group = group.parent)
            {
                boolean geometry = !group.cubes.isEmpty() || !group.meshes.isEmpty();

                chain.append(group.id).append(geometry ? "(geometry)" : "").append(" < ");

                if (geometry && limb.equals("none"))
                {
                    limb = group.id;
                }
            }

            SoftArmorDebug.log("anchor type={} group={} found={} chain={} nearest limb with geometry={}", entry.getKey(), entry.getValue().group, anchor != null, chain, limb);
        }
    }

    /**
     * The opacity of the armor of a slot: it follows the opacity of the form only when the form, the anchor of the slot or
     * a group between it and the limb it is anchored to (its nearest ancestor with geometry, the limb included) asks for it,
     * and it takes the color alpha of that limb.
     */
    private float armorAlpha(ModelInstance model, ArmorSlot slot, float formAlpha)
    {
        boolean limbApplies = false;
        float limbAlpha = 1F;

        if (model.model instanceof Model cubic)
        {
            ModelGroup limb = null;

            for (ModelGroup group : cubic.getAllGroups())
            {
                if (group.id.equals(slot.group))
                {
                    limb = group;
                }
            }

            /* The flag counts on the anchor of the slot itself and on every group up to the limb with geometry, so two
             * slots that hang from the same limb (the chest and the leggings) can also be told apart by their anchors. */
            ModelGroup geometry = null;

            for (ModelGroup group = limb; group != null && geometry == null; group = group.parent)
            {
                limbApplies |= group.armorOpacity;

                if (!group.cubes.isEmpty() || !group.meshes.isEmpty())
                {
                    geometry = group;
                }
            }

            if (geometry != null)
            {
                limb = geometry;
            }

            if (limb != null)
            {
                limbAlpha = limb.color.a;
            }
        }
        else if (model.model instanceof BOBJModel bobj)
        {
            for (BOBJBone bone : bobj.getAllBOBJBones())
            {
                if (bone.name.equals(slot.group))
                {
                    BOBJBone geometry = null;

                    for (BOBJBone parent = bone; parent != null; parent = parent.parentBone)
                    {
                        limbApplies |= parent.armorOpacity;

                        if (geometry == null && bobj.boneDeformsMesh(parent.index))
                        {
                            geometry = parent;
                        }
                    }

                    /* The limb is the nearest bone that deforms the mesh, as the nearest group with geometry is for a cubic model. */
                    if (geometry != null)
                    {
                        limbAlpha = geometry.alpha;
                    }
                }
            }
        }

        return SoftArmorPolicy.armorAlpha(this.form.armorOpacity.get(), limbApplies, formAlpha, limbAlpha);
    }

    /** Whether a bone of the model has geometry of its own: cubes or meshes, or for a BOBJ model, weights on the mesh. */
    private boolean hasGeometry(ModelInstance model, String bone)
    {
        if (model.model instanceof Model cubic)
        {
            for (ModelGroup group : cubic.getAllGroups())
            {
                if (group.id.equals(bone))
                {
                    return !group.cubes.isEmpty() || !group.meshes.isEmpty();
                }
            }
        }
        else if (model.model instanceof BOBJModel bobj)
        {
            for (BOBJBone candidate : bobj.getAllBOBJBones())
            {
                if (candidate.name.equals(bone))
                {
                    return bobj.boneDeformsMesh(candidate.index);
                }
            }
        }

        return false;
    }

    private void renderArmor(IEntity target, ModelInstance model, MatrixStack stack, ArmorType type, ArmorSlot armorSlot, Color color, int overlay, int light, float transition, boolean ui)
    {
        /* A glint redraw for some bones only: the armor anchored elsewhere is not part of it */
        if (!GlintContext.acceptsHost(armorSlot.group))
        {
            return;
        }

        List<SoftArmorPolicy.LimbPoint> limbs = this.softDraw.limbsOf(armorSlot.group);

        float armorAlpha = this.armorAlpha(model, armorSlot, color.a);

        /* A soft armor is drawn by the soft queues, which a glint-only redraw does not reach */
        if (GlintContext.isActive() && SoftArmorPolicy.isSoft(armorAlpha))
        {
            return;
        }

        Matrix4f matrix = this.bones.get(armorSlot.group).matrix();

        if (matrix != null)
        {
            CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

            stack.push();
            MatrixStackUtils.multiply(stack, matrix);
            MatrixStackUtils.applyTransform(stack, armorSlot.transform);
            stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(180F));

            CustomVertexConsumerProvider.hijackVertexFormat((l) -> RenderSystem.enableBlend());

            try (IrisArmorHooks.Scope ignored = IrisArmorHooks.beginEquippedItem(target, target.getEquipmentStack(type.slot)))
            {
                if (!ui && type == ArmorType.CHEST && target.getEquipmentStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA))
                {
                    this.elytra.render(stack, consumers, target, light, transition, armorAlpha, ui, limbs);
                }
                else
                {
                    ActorEntityRenderer.armorRenderer.renderArmorSlot(stack, consumers, target, type.slot, type, light, armorAlpha, ui, limbs);
                }
                consumers.draw();
            }
            finally
            {
                /* The armor tints its vertices with a RecolorVertexConsumer, which leaves its color as the active one. */
                RecolorVertexConsumer.clearActiveColor();
                CustomVertexConsumerProvider.clearRunnables();
            }

            stack.pop();

            RenderSystem.enableBlend();
            RenderSystem.enableDepthTest();
        }
    }

    private void renderItems(IEntity target, ModelInstance model, MatrixStack stack, EquipmentSlot slot, ModelTransformationMode mode, List<ArmorSlot> items, Color color, boolean ui, int overlay, int light, float partial)
    {
        ItemStack itemStack = target.getEquipmentStack(slot);

        if (itemStack != null && itemStack.isEmpty())
        {
            return;
        }

        if (GlintContext.acceptsHost(model.getHeadBone()) && this.headSlot.renderSpyglass(target, model, stack, slot, itemStack, color, ui, overlay, light))
        {
            return;
        }

        if (target.getWorld() != null)
        {
            if (this.itemEntity == null || this.itemEntity.getWorld() != target.getWorld())
            {
                this.itemEntity = new PlayerAnimationEntity(target);
            }

            this.itemEntity.prepare(target);
        }

        for (ArmorSlot armorSlot : items)
        {
            if (!GlintContext.acceptsHost(armorSlot.group))
            {
                continue;
            }

            Matrix4f matrix = this.bones.get(armorSlot.group).matrix();

            if (matrix != null)
            {
                CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

                stack.push();
                MatrixStackUtils.multiply(stack, matrix);
                stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90F));
                stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));
                stack.translate(0F, 0.125F, 0F);
                this.controllerItems.apply(stack, model, this.animator.get(), target, slot, itemStack, ui || target.isRenderingInUI(), partial);
                MatrixStackUtils.applyTransform(stack, armorSlot.transform);

                SoftItemDraw.run(target, itemStack, color.a, ui, stack, (placed) ->
                {
                    CustomVertexConsumerProvider.hijackVertexFormat((l) -> RenderSystem.enableBlend());

                    try
                    {
                        consumers.setSubstitute(BBSRendering.getColorConsumer(color));

                        /* Sodium + color consumer quirk: some items need a zero-size oak button first. */
                        if (model.model instanceof BOBJModel)
                        {
                            placed.push();
                            placed.scale(0F, 0F, 0F);
                            MinecraftClient.getInstance().getItemRenderer().renderItem(null, new ItemStack(Items.OAK_BUTTON), mode, mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND, placed, consumers, target.getWorld(), light, overlay, 0);
                            consumers.draw();
                            placed.pop();
                        }

                        MinecraftClient.getInstance().getItemRenderer().renderItem(this.itemEntity, itemStack, mode, mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND, placed, consumers, target.getWorld(), light, overlay, 0);
                        consumers.draw();
                        consumers.setSubstitute(null);
                    }
                    finally
                    {
                        CustomVertexConsumerProvider.clearRunnables();
                    }
                });

                stack.pop();

                RenderSystem.enableDepthTest();
            }
        }
    }
}
