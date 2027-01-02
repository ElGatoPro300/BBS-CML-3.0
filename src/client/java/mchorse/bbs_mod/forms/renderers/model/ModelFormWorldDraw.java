package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.BakedPose;
import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.cubic.HeadYawCompensation;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.cubic.constraints.ModelConstraintsRuntime;
import mchorse.bbs_mod.cubic.ik.ModelIKRuntime;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.cubic.physics.ModelPhysicsRuntime;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorLimbAlpha;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.effects.material.render.MaterialModifierPlans;
import mchorse.bbs_mod.effects.pbr.render.FormPbrBinder;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.WorldRenderScope;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.motion.MotionBake;
import mchorse.bbs_mod.modifiers.trail.CopyLimbDeltas;
import mchorse.bbs_mod.modifiers.trail.CopyReach;
import mchorse.bbs_mod.modifiers.trail.TrailPoseBake;
import mchorse.bbs_mod.platform.FormStage;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Model form draw path for world / first-person arm rendering.
 */
public final class ModelFormWorldDraw
{
    public interface Host
    {
        void ensureAnimator(float transition);

        ModelInstance getModel();

        IAnimator getAnimator();

        ModelForm getForm();

        IEntity getPreviewEntity();

        Pose getPose();

        /** Where the form is, from what the root of its tree hangs from, for the constraints of its bones; {@code null} when the tree has none. */
        default Matrix4f getPlaced()
        {
            return null;
        }

        /** Where Trail copies read and write baked poses; {@code null} when the host has none. */
        default TrailPoseBake getPoseBake()
        {
            return null;
        }

        /** Where the bones that are drawn are kept for the modifiers that follow the motion; {@code null} when the host has none. */
        default MotionBake getMotionBake()
        {
            return null;
        }

        /**
         * Whether the draw in progress is a copy that has an animator of its own (see {@link CopyAnimatorVariants}): {@link #getAnimator}
         * is then that animator, and the copy solves its pose instead of reading the baked one.
         */
        default boolean usesCopyVariant()
        {
            return false;
        }

        /** The pose to solve: without the modifiers after a Trail, which go on top as {@link #getResultPoseDeltas}. */
        default Pose getSolvePose()
        {
            return this.getPose();
        }

        /** What the modifiers after a Trail add to the final pose, at the current tick; the same for the original and every copy. */
        default CopyLimbDeltas getResultPoseDeltas()
        {
            return CopyLimbDeltas.NONE;
        }

        /** Adds what hangs from a bone, as it is posed, for the geometry modifiers. */
        default void measureBodyParts(String bone, List<GeometryPiece.Part> out)
        {}

        /** Draws the body parts now when some of them open a hole in the model. */
        default void renderPartsFirst(FormRenderingContext context)
        {}

        ModelFormDrawPipeline getDrawPipeline();

        void renderArmParts(FormRenderingContext context, String root);

        /** Keeps where the bones have just been drawn, for what is attached to them. */
        void collectDrawnMatrices(FormRenderingContext context, MatrixCache matrices);

        Supplier<GpuProgram> resolveWorldShader(FormRenderingContext context, Supplier<GpuProgram> mainShader);
    }

    private final Host host;

    public ModelFormWorldDraw(Host host)
    {
        this.host = host;
    }

    /** What the film modifiers added to the angles of the entity of this draw; none without one. */
    public static EntityAngleOffsets angleOffsets(FormRenderingContext context)
    {
        return context.entity == null || context.entity.getForm() == null ? EntityAngleOffsets.NONE : context.entity.getForm().modifierPlayback.getReplayAngleOffsets();
    }

    /** @return the bones whose armor and items are drawn, or {@code null} for no equipment: a copy that shows some limbs has only what is on them */
    private static Predicate<String> equipmentOf(FormRenderingContext context, ModelForm form, ModelInstance model)
    {
        if (!context.renderEquipment)
        {
            return null;
        }

        CopyReach.Shown shown = context.shown(form);
        Map<String, Float> weights = shown == null ? null : shown.weights();

        return weights == null ? (bone) -> true : (bone) -> Math.max(weights.getOrDefault(bone, 0F), weights.getOrDefault(LimbGeometrySource.limbOf(model, bone), 0F)) > CopyReach.HIDDEN;
    }

    private static MatrixCache capture(ModelInstance model)
    {
        MatrixCache bones = new MatrixCache();

        model.captureMatrices(bones);

        return bones;
    }

    /**
     * The bones as {@link #render3D} would leave them at another moment, without the physics, which only go on from what was drawn.
     *
     * @param transition the partial tick for the animations, from the tick they are at now
     * @param placed     where the form is then, as {@link Host#getPlaced}
     * @return {@code null} for a form with no model
     */
    public MatrixCache motionBones(IEntity entity, float transition, Matrix4f placed)
    {
        ModelInstance model = this.host.getModel();

        if (model == null || model.model == null)
        {
            return null;
        }

        /* Only for a model that was not drawn yet: the actions of an animator that goes on are the ones of the present, and are not to be changed from here */
        if (this.host.getAnimator() == null)
        {
            this.host.ensureAnimator(transition);
        }

        IAnimator animator = this.host.getAnimator();

        if (animator == null)
        {
            return null;
        }

        ModelForm form = this.host.getForm();

        model.model.resetPose();
        animator.applyActions(entity, model, transition);
        model.model.applyPose(this.host.getPose());
        ModelIKRuntime.apply(model, form, form.ikTargetOverrides, form.poleTargetOverrides, placed);
        ModelConstraintsRuntime.apply(model.model, form, placed);

        return capture(model);
    }

    /** Leaves the model as it is drawn: posed, with what the geometry modifiers do to it worked out. */
    private void pose(FormRenderingContext context, ModelInstance model, IAnimator animator)
    {
        ModelForm form = this.host.getForm();

        model.model.resetPose();

        /* A copy with a variant of its own solves its pose: no physics (its simulation belongs to the form) and no bake */
        boolean variant = this.host.usesCopyVariant();
        BakedPose baked = variant || context.bakedPoses == null ? null : context.bakedPoses.get(form);

        if (baked != null)
        {
            /* A Trail copy: the solved pose of that time, read back (no new animation, IK or physics step). */
            baked.apply(model.model.getAllGroups(), model.model.getAllBOBJBones());

            if (animator.drivesHeadFromYaw())
            {
                /* The head holds the angle offsets of the original at that time: turn it by what this copy has more or less */
                HeadYawCompensation.apply(model.model.getBone(model.getHeadBone()), model.model.isFacingFlipped(), angleOffsets(context).minus(baked.offsets()));
            }
        }
        else
        {
            animator.applyActions(context.entity, model, context.getTransition());
            model.model.applyPose(this.host.getSolvePose());
            ModelIKRuntime.apply(model, form, form.ikTargetOverrides, form.poleTargetOverrides, this.host.getPlaced());

            if (!variant)
            {
                ModelPhysicsRuntime.apply(context.entity, model, form, context.getTransition(), context.posedMatrix());
            }

            ModelConstraintsRuntime.apply(model.model, form, this.host.getPlaced());

            TrailPoseBake bake = variant ? null : this.host.getPoseBake();

            if (bake != null)
            {
                bake.record(model.model.getAllGroups(), model.model.getAllBOBJBones(), angleOffsets(context));
            }
        }

        CopyLimbDeltas limbs = context.limbDeltas == null ? null : context.limbDeltas.get(form);

        if (limbs != null)
        {
            /* A Trail copy: per-bone changes on top of the final pose, solved or baked alike. */
            limbs.applyTo(model.model.getAllGroups());
            limbs.applyToBones(model.model.getAllBOBJBones());
        }

        /* The modifiers after a Trail: on top of the final pose (solved or baked), identical in the original and the copies. */
        CopyLimbDeltas result = this.host.getResultPoseDeltas();

        result.applyTo(model.model.getAllGroups());
        result.applyToBones(model.model.getAllBOBJBones());

        MotionBake motion = this.host.getMotionBake();

        if (motion != null && motion.isArmed())
        {
            motion.drawBones(capture(model));
        }

        this.host.getDrawPipeline().prepareGeometry(context, model, this.host::measureBodyParts);
    }

    /** Poses a model that a copy does not show, for what hangs from it: nothing of it is drawn, not even what it wears and holds. */
    public void renderHidden(FormRenderingContext context)
    {
        this.host.ensureAnimator(context.getTransition());

        ModelInstance model = this.host.getModel();
        IAnimator animator = this.host.getAnimator();

        if (animator != null && model != null)
        {
            this.pose(context, model, animator);
            context.stack.mulPose(Axis.YP.rotation(MathUtils.PI));
            this.host.getDrawPipeline().captureMatrices(model);
        }
    }

    public void render3D(FormRenderingContext context)
    {
        this.host.ensureAnimator(context.getTransition());

        ModelInstance model = this.host.getModel();
        IAnimator animator = this.host.getAnimator();

        if (animator != null && model != null)
        {
            ModelForm form = this.host.getForm();
            Link link = form.texture.get();
            Link texture = link == null ? model.texture : link;
            Color color = form.color.get().copy();

            color.mul(context.color);

            /* The silhouette of a group of forms is made of the whole bodies: the opacity of the form must not thin it out (a body that has under the alpha test of the draw would leave the mask) */
            if (context.maskPass)
            {
                color.a = 1F;
            }

            this.pose(context, model, animator);

            /* The Color Alpha modifiers: the opacity of the whole form goes to the draw colour, the one of some limbs to their pose */
            ColorPassPlan colorPlan = ColorModifierPlans.planOf(form);
            /* The opacity before the alphas: the shells of the outline take the alphas that reach them from it (render layers) */
            float formOpacity = color.a;
            Map<String, Float> poseAlphas = null;

            if (!colorPlan.isEmpty() && !context.maskPass)
            {
                /* The body takes the alphas that reach the render layer 0 */
                ColorPassPlan bodyPlan = ColorElementPlans.bodyOf(colorPlan);

                color.a = bodyPlan.alphaOfForm(color.a);
                poseAlphas = ColorLimbAlpha.apply(model, bodyPlan);
            }

            context.stack.mulPose(Axis.YP.rotation(MathUtils.PI));
            this.host.renderPartsFirst(context);

            if (context.isPicking())
            {
                BBSModClient.getTextures().bindTexture(texture);
            }
            else
            {
                FormPbrBinder.bindTexture(texture, MaterialModifierPlans.tableOf(form), System.identityHashCode(form), "", null);
            }

            Supplier<GpuProgram> mainShader = BBSRendering.useIrisWorldEntityShader(model.isVAORendered())
                ? Programs::packModel
                : BBSPrograms::getModel;
            Supplier<GpuProgram> shader = this.host.resolveWorldShader(context, mainShader);

            this.host.getDrawPipeline().renderModel(context.entity, shader, context.stack, model, context.light, context.overlay, color, formOpacity, poseAlphas, context.ui, context.stencilMap, context.getTransition(), equipmentOf(context, form, model));
        }
    }

    public boolean renderArmPreview(PoseStack matrices, int light, InteractionHand hand)
    {
        FormRenderingContext context = new FormRenderingContext().set(FormRenderType.ITEM_FP, this.host.getPreviewEntity(),
            matrices, light, OverlayTexture.NO_OVERLAY, 0F);

        return FormStage.arm(context, () -> this.renderArm(context, hand));
    }

    public boolean renderArm(PoseStack matrices, int light, AbstractClientPlayer player, InteractionHand hand)
    {
        FormRenderingContext context = new FormRenderingContext().set(FormRenderType.ITEM_FP, this.host.getPreviewEntity(),
            matrices, light, OverlayTexture.NO_OVERLAY, 0F);

        try (WorldRenderScope scope = new WorldRenderScope())
        {
            return this.renderArm(context, hand);
        }
    }

    public ArmorSlot prepareArm(PoseStack matrices, InteractionHand hand)
    {
        this.host.ensureAnimator(0F);
        ModelInstance model = this.host.getModel();
        ArmorSlot slot = model == null ? null : hand == InteractionHand.MAIN_HAND ? model.fpMain : model.fpOffhand;
        if (this.host.getAnimator() == null || slot == null) return null;
        model.model.resetPose();
        model.model.applyPose(this.host.getPose());
        matrices.mulPose(Axis.YP.rotation(MathUtils.PI));
        MatrixStackUtils.applyTransform(matrices, slot.transform);
        return slot;
    }

    public boolean renderArm(FormRenderingContext context, InteractionHand hand)
    {
        this.host.ensureAnimator(context.getTransition());
        ModelInstance model = this.host.getModel();
        if (this.host.getAnimator() != null && model != null)
        {
            ArmorSlot slot = hand == InteractionHand.MAIN_HAND ? model.fpMain : model.fpOffhand;

            if (slot == null)
            {
                return false;
            }

            ModelForm form = this.host.getForm();
            Link link = form.texture.get();
            Link texture = link == null ? model.texture : link;
            Color color = form.color.get().copy();

            context.stack.pushPose();
            /* The arm of the first person has no smear: it would go through the camera */
            this.host.getDrawPipeline().getGeometry().clear();

            try
            {
                try (ArmBoneVisibilityScope visibility = new ArmBoneVisibilityScope(model.getModel(), slot.group))
                {
                    this.prepareArm(context.stack, hand);
                    visibility.mask();
                    if (context.isPicking())
                    {
                        BBSModClient.getTextures().bindTexture(texture);
                    }
                    else
                    {
                        FormPbrBinder.bindTexture(texture, MaterialModifierPlans.tableOf(form), System.identityHashCode(form), "", slot.group);
                    }
                    Supplier<GpuProgram> mainShader = BBSRendering.useIrisWorldEntityShader(model.isVAORendered())
                        ? Programs::entityTranslucentCull : BBSPrograms::getModel;
                    Supplier<GpuProgram> shader = this.host.resolveWorldShader(context, mainShader);
                    GlState.enableDepthTest();
                    GlState.enableBlend();
                    this.host.getDrawPipeline().renderModel(context.entity, shader, context.stack, model, context.light,
                        context.overlay, color, color.a, null, context.ui, context.stencilMap, context.getTransition(), equipmentOf(context, form, model));
                    if (context.isPicking()) model.fillStencilMap(context.stencilMap, form);
                }
                this.host.renderArmParts(context, slot.group);
            }
            finally
            {
                context.stack.popPose();
            }

            return true;
        }

        return false;
    }
}
