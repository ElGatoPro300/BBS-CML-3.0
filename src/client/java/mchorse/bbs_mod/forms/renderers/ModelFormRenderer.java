package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.SoftOwnerStamp;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.AnimationConfigResolver;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.cubic.animation.VanillaPlayerAnimator;
import mchorse.bbs_mod.cubic.constraints.ModelConstraintsRuntime;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.ik.ModelIKDebug;
import mchorse.bbs_mod.cubic.ik.ModelIKRuntime;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.physics.ModelPhysicsDebug;
import mchorse.bbs_mod.effects.color.render.ModelColorBounds;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.model.ArmBoneVisibilityScope;
import mchorse.bbs_mod.forms.renderers.model.BobjPoseSnapshot;
import mchorse.bbs_mod.forms.renderers.model.CopyAnimatorVariants;
import mchorse.bbs_mod.forms.renderers.model.ModelFormDrawPipeline;
import mchorse.bbs_mod.forms.renderers.model.ModelFormFirstPerson;
import mchorse.bbs_mod.forms.renderers.model.ModelFormGeometry;
import mchorse.bbs_mod.forms.renderers.model.ModelFormUiPreview;
import mchorse.bbs_mod.forms.renderers.model.ModelFormWorldDraw;
import mchorse.bbs_mod.forms.renderers.model.ModelPoseSnapshot;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.bevel.BevelGrounds;
import mchorse.bbs_mod.modifiers.bevel.FormBevels;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.motion.MotionBake;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsApplier;
import mchorse.bbs_mod.modifiers.overlay.OverlayMath;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.modifiers.trail.CopyLimbDeltas;
import mchorse.bbs_mod.modifiers.trail.CopyPhases;
import mchorse.bbs_mod.modifiers.trail.TrailPoseBake;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.pose.Pose;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.InteractionHand;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Model form orchestrator: animation / pose / bone matrices; UI and world draws live in collaborators.
 */
public class ModelFormRenderer extends FormRenderer<ModelForm> implements ITickable
{
    private static Matrix4f uiMatrix = new Matrix4f();

    private final MatrixCache bones = new MatrixCache();
    private final ModelFormDrawPipeline drawPipeline;
    /** Whether the body parts of the draw in progress went before the model. */
    private boolean partsDrawn;
    private final ModelFormUiPreview uiPreview;
    private final ModelFormWorldDraw worldDraw;
    private final ModelFormFirstPerson firstPerson;
    /** Baked poses for Trail copies (memory only, see TrailPoseBake). */
    public final TrailPoseBake poseBake = new TrailPoseBake();

    private final AnimationConfigResolver actionConfigs = new AnimationConfigResolver();
    private ModelInstance sortedFor;
    private final CopyAnimatorVariants copyVariants = new CopyAnimatorVariants();
    /* The animator of the copy being drawn when it has one of its own; null for the form itself and for the copies that replay the baked pose */
    private IAnimator drawVariant;
    private List<String> sortedNames;
    private ActionsConfig lastConfigs;
    private IAnimator animator;
    private ModelInstance lastModel;

    private IEntity entity = new StubEntity();

    public ModelFormRenderer(ModelForm form)
    {
        super(form);

        this.drawPipeline = new ModelFormDrawPipeline(form, this.bones, this::getPose, this::getAnimator);
        this.uiPreview = new ModelFormUiPreview(new UiPreviewHost());
        WorldDrawHost worldHost = new WorldDrawHost();

        this.worldDraw = new ModelFormWorldDraw(worldHost);
        this.firstPerson = new ModelFormFirstPerson(worldHost);
    }

    @Override
    protected void applyTransforms(PoseStack stack, boolean origin, float transition)
    {
        super.applyTransforms(stack, origin, transition);

        ModelInstance model = this.getModel();

        if (model != null)
        {
            stack.scale(model.scale.x, model.scale.y, model.scale.z);
        }
    }

    @Override
    protected void applyTransforms(Matrix4f matrix, float transition)
    {
        super.applyTransforms(matrix, transition);

        ModelInstance model = this.getModel();

        if (model != null)
        {
            matrix.scale(model.scale.x, model.scale.y, model.scale.z);
        }
    }

    /** A model is drawn turned around, and what hangs from no bone is turned back. */
    @Override
    protected Matrix4f motionRoot(Matrix4f hanging)
    {
        Matrix4f root = super.motionRoot(hanging);

        return this.getModel() == null ? root : root.rotateY(MathUtils.PI);
    }

    @Override
    protected Matrix4f motionRest()
    {
        Matrix4f rest = super.motionRest();

        return this.getModel() == null ? rest : rest.rotateY(MathUtils.PI);
    }

    @Override
    protected MatrixCache motionBones(IEntity entity, float transition, Matrix4f placed)
    {
        return this.worldDraw.motionBones(entity, transition, placed);
    }

    /** Where the bones of the model of an actor are now, with its IK and its constraints. */
    public MatrixCache getSolvedBones(IEntity entity, float transition)
    {
        return this.motionBones(entity, transition, this.prepareConstraints(entity, transition) ? this.formMatrix(transition) : null);
    }

    public static Matrix4f getUIMatrix(UIContext context, int x1, int y1, int x2, int y2)
    {
        float scale = (y2 - y1) / 2.5F;
        int x = x1 + (x2 - x1) / 2;
        float y = y1 + (y2 - y1) * 0.85F;
        float angle = MathUtils.toRad(context.mouseX - (x1 + x2) / 2) + MathUtils.PI;

        if (BBSSettings.modelPreviewMode.get() != BBSSettings.MODEL_PREVIEW_CLASSIC
            || BBSModClient.getTextures().getModelPreviews().isBaking())
        {
            angle = -MathUtils.PI + MathUtils.PI / 8;
        }

        uiMatrix.identity();
        uiMatrix.translate(x, y, 40);
        uiMatrix.scale(scale, -scale, scale);
        uiMatrix.rotateX(MathUtils.PI / 8);
        uiMatrix.rotateY(angle);

        return uiMatrix;
    }

    public static ModelInstance getModel(ModelForm form)
    {
        ModelInstance instance = BBSModClient.getModels().getModel(form);
        if (instance != null)
        {
            for (String name : instance.getMaterialNames()) form.materials.ensure(name);
        }
        return instance;
    }

    public IAnimator getAnimator()
    {
        return this.animator;
    }

    public ModelInstance getModel()
    {
        return getModel(this.form);
    }

    public Pose getPose()
    {
        return this.buildPose(null);
    }

    /**
     * The pose to solve while a Trail is armed: the modifiers after it are left out (see {@link #getResultPoseDeltas}).
     */
    public Pose getSolvePose()
    {
        Set<Modifier> resultSide = this.form.modifierPlayback.getPoseResultSide();

        return this.buildPose(resultSide == null ? null : CopyPhases.sourceOnly(resultSide));
    }

    /**
     * What the modifiers after a Trail add to the final pose: walked onto an empty pose at the current tick.
     */
    public CopyLimbDeltas getResultPoseDeltas()
    {
        Set<Modifier> resultSide = this.form.modifierPlayback.getPoseResultSide();

        if (resultSide == null)
        {
            return CopyLimbDeltas.NONE;
        }

        Pose pose = new Pose();

        this.applyModifiersToPose(pose, CopyPhases.resultOnly(resultSide));

        return CopyLimbDeltas.fromPose(pose);
    }

    private Pose buildPose(Predicate<Modifier> accept)
    {
        Pose pose = this.form.pose.get().copy();
        Pose overlay = this.form.poseOverlay.get();

        this.applyPose(pose, overlay);

        for (ValuePose newPose : this.form.additionalOverlays)
        {
            this.applyPose(pose, newPose.get());
        }

        this.applyModifiersToPose(pose, accept);

        return pose;
    }

    /**
     * Ensure model limbs exist on the render pose (stored form pose is often
     * empty at rest) then apply the armed {@link Form#modifierPlayback} frame,
     * or form defaults when nothing explicit was set.
     */
    private void applyModifiersToPose(Pose pose, Predicate<Modifier> accept)
    {
        if (!ModifiersFeatures.isEnabled())
        {
            return;
        }

        ModifierPlaybackFrame frame = this.form.modifierPlayback;

        if (!frame.shouldApply(this.form))
        {
            return;
        }

        for (String bone : this.getBones())
        {
            pose.get(bone);
        }

        if (pose.transforms.isEmpty())
        {
            return;
        }

        if (frame.isExplicit())
        {
            ModifierPosePlayback.applyToPose(
                pose,
                this.form,
                frame.getContext(),
                frame.getMaps(),
                frame.getTick(),
                frame.getContextModifiers(),
                accept
            );
        }
        else
        {
            ModifierPosePlayback.applyToPose(
                pose,
                this.form,
                ModifierKeyframeContext.FORM_DEFAULTS,
                null,
                this.clientTick(),
                null,
                accept
            );
        }
    }

    private void applyPose(Pose targetPose, Pose pose)
    {
        OverlayMath.addPose(targetPose, pose);
    }

    /**
     * The actions of the form with the Action Overlays of the film replay or the animation state over them. The stack belongs to
     * the form that owns it (the root of the tree for a replay, the form the state is on for a state), so a form nested in a replay
     * gets nothing; a frame that is not armed with keys (the form editor, a live entity) gets nothing either.
     */
    private ActionsConfig withActionOverlays(ActionsConfig actions, ModelInstance model)
    {
        ModifierPlaybackFrame frame = this.form.modifierPlayback;

        if (!ModifiersFeatures.isEnabled() || !frame.isExplicit() || !OverlayActionsApplier.ownsStack(frame.getContext(), this.form.getParent() instanceof BodyPart))
        {
            return actions;
        }

        return OverlayActionsApplier.apply(
            actions, this.form, frame.getContextModifiers(), frame.getContext(), frame.getMaps(), frame.getTick(), frame.getInstance(),
            () -> this.sortedAnimations(model)
        );
    }

    /** The animations of the model sorted by name, the list a rule indexes (kept while the model is the same). */
    private List<String> sortedAnimations(ModelInstance model)
    {
        if (this.sortedFor != model || this.sortedNames == null)
        {
            List<String> names = new ArrayList<>(model.animations.animations.keySet());

            Collections.sort(names);

            this.sortedNames = names;
            this.sortedFor = model;
        }

        return this.sortedNames;
    }

    /** Whether the frame is the one of a copy of a generator (held, or armed with the instance of the copy) and not the one of the form itself. */
    private boolean isCopyFrame(ModifierPlaybackFrame frame)
    {
        return frame.isHeld() || frame.getInstance() != InstanceContext.ROOT;
    }

    /**
     * The animator of the copy being drawn when it needs a config of actions of its own: the Action Overlays read at the instance of the
     * copy differ from the ones read at the root instance at the same time (a difference that comes from time alone is already in the
     * baked pose the copy replays). {@code null} when the copy keeps the baked pose: it does not differ, the cap is reached, the model has
     * the procedural animator, or the form is nested.
     */
    private IAnimator selectCopyVariant(ModelInstance model)
    {
        ModifierPlaybackFrame frame = this.form.modifierPlayback;

        if (!(this.animator instanceof Animator) || !ModifiersFeatures.isEnabled() || !frame.isExplicit()
            || !OverlayActionsApplier.ownsStack(frame.getContext(), this.form.getParent() instanceof BodyPart)
            || !OverlayActionsApplier.hasOverlay(frame.getContextModifiers()))
        {
            return null;
        }

        List<Integer> key = frame.getInstance().getPath();
        ActionsConfig base = this.actionConfigs.resolve(model.actions, this.form.actions.get());
        Supplier<List<String>> names = () -> this.sortedAnimations(model);
        /* The config the original would have at this time first, then the one of the copy: its rules are the ones left prepared for the draw */
        ActionsConfig root = OverlayActionsApplier.apply(
            base, this.form, frame.getContextModifiers(), frame.getContext(), frame.getMaps(), frame.getTick(), InstanceContext.ROOT, names
        );
        ActionsConfig own = OverlayActionsApplier.apply(
            base, this.form, frame.getContextModifiers(), frame.getContext(), frame.getMaps(), frame.getTick(), frame.getInstance(), names
        );

        if (own.equals(root))
        {
            this.copyVariants.release(key);

            return null;
        }

        return this.copyVariants.select(key, model, own);
    }

    public void resetAnimator()
    {
        this.animator = null;
        this.lastModel = null;
        this.drawVariant = null;
        this.copyVariants.clear();
    }

    public void ensureAnimator(float transition)
    {
        ModelInstance model = this.getModel();

        /* Only its edges are others: the animations go on */
        if (this.lastModel != model && BBSModClient.getModels().areAlike(this.lastModel, model))
        {
            this.lastModel = model;
            /* The animator still has the other one */
            this.lastConfigs = null;
        }

        boolean copy = this.isCopyFrame(this.form.modifierPlayback);

        if (!copy)
        {
            this.drawVariant = null;
        }

        /* A Trail or Array copy is drawn with the frame shifted in time (the live and preview renderers hold it, the film renderer arms the
         * instance of the copy): the one animator of the form keeps the config of the original, and a copy that needs a config of its own
         * draws with an animator of its own */
        if (model != null && this.animator != null && this.lastModel == model && copy)
        {
            this.drawVariant = this.selectCopyVariant(model);

            return;
        }

        ActionsConfig actionsConfig = model == null ? this.form.actions.get() : this.actionConfigs.resolve(model.actions, this.form.actions.get());

        if (model != null)
        {
            actionsConfig = this.withActionOverlays(actionsConfig, model);
        }

        if (model == null || this.lastModel == model)
        {
            if (this.animator != null && !Objects.equals(actionsConfig, this.lastConfigs))
            {
                this.animator.setup(model, actionsConfig, true);

                this.lastConfigs = new ActionsConfig();
                this.lastConfigs.copy(actionsConfig);
            }

            return;
        }

        this.copyVariants.clear();
        this.drawVariant = null;
        this.animator = model.procedural ? new VanillaPlayerAnimator() : new Animator();
        this.animator.setup(model, actionsConfig, false);

        this.lastConfigs = new ActionsConfig();
        this.lastConfigs.copy(actionsConfig);
        this.lastModel = model;
    }

    @Override
    public List<String> getBones()
    {
        ModelInstance model = this.getModel();

        if (model == null)
        {
            return Collections.emptyList();
        }

        List<String> bones = new ArrayList<>(model.model.getGroupKeysInHierarchyOrder());
        bones.removeIf(model.getEffectiveDisabledBones()::contains);

        return bones;
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        this.uiPreview.render(context, x1, y1, x2, y2);
    }

    @Override
    public boolean renderArm(PoseStack matrices, int light, AbstractClientPlayer player, InteractionHand hand)
    {
        if (this.worldDraw.renderArm(matrices, light, player, hand))
        {
            return true;
        }

        return super.renderArm(matrices, light, player, hand);
    }

    /** Draws the arm alone, in an editor. */
    public boolean renderArmPreview(PoseStack matrices, int light, InteractionHand hand)
    {
        return this.worldDraw.renderArmPreview(matrices, light, hand);
    }

    public boolean renderArm(FormRenderingContext context, InteractionHand hand)
    {
        return this.worldDraw.renderArm(context, hand);
    }

    public boolean animatesFirstPerson()
    {
        ModelInstance model = this.getModel();

        return model != null && model.getAnimationController() != null && !model.getAnimationController().firstPerson.isEmpty();
    }

    /** Draws both hands with what they hold, when the model animates them itself (see {@link ModelFormFirstPerson}). */
    public boolean renderFirstPerson(FormRenderingContext context, Predicate<String> arms, boolean bobbing, MatrixCache matrices)
    {
        return this.firstPerson.render(context, arms, bobbing, matrices);
    }

    @Override
    public void render3D(FormRenderingContext context)
    {
        this.worldDraw.render3D(context);
    }

    @Override
    protected void updateStencilMap(FormRenderingContext context)
    {
        ModelInstance model = this.getModel();

        if (model == null || model.model == null || context.stencilMap == null)
        {
            return;
        }

        model.fillStencilMap(context.stencilMap, this.form);
        ModelIKDebug.renderStencil(context.stack, model.model, this.form, context.stencilMap, this.form);
        ModelPhysicsDebug.renderStencil(context.stack, model.model, this.form, context.stencilMap, this.form);
    }

    /**
     * Draws the body parts before the model, which is posed already, when some of them open a hole in it (see {@link BodyPartHoles}).
     *
     * @param draw draws them, in the space they have after the model
     */
    private void renderPartsFirst(Runnable draw)
    {
        this.partsDrawn = false;

        if (!BodyPartHoles.drawsPartsFirst(this.form) || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        Runnable keep = this.keepDrawState();

        try
        {
            this.drawPipeline.captureMatrices(this.getModel());
            draw.run();
        }
        finally
        {
            keep.run();
        }

        this.partsDrawn = true;
    }

    @Override
    public void renderBodyParts(FormRenderingContext context)
    {
        if (this.partsDrawn)
        {
            this.partsDrawn = false;
            this.bones.clear();
            this.drawPipeline.getGeometry().clear();

            return;
        }

        double[][] floor = SoftOwnerStamp.enter();

        try
        {
            this.renderBodyPartsNow(context);
        }
        finally
        {
            this.drawPipeline.getGeometry().clear();
            SoftOwnerStamp.leave(floor);
        }
    }

    private void renderBodyPartsNow(FormRenderingContext context)
    {
        if (context.skipBodyParts)
        {
            return;
        }

        ModelFormGeometry geometry = this.drawPipeline.getGeometry();

        /* Before any of them poses the model in another way */
        this.eachBodyPart(context, (part) ->
        {
            if (this.isOver(part, context) && geometry.along(part.bone.get(), true) != null)
            {
                geometry.surfaceOf(part.bone.get());
            }
        });

        context.stack.pushPose();

        this.eachBodyPart(context, (part) ->
        {
            context.stack.pushPose();

            Matrix4f undeformed = context.deform(geometry.bodyParts(part.bone.get(), this.isOver(part, context)));

            BevelGrounds grounds = this.groundsOf(part, context.stack.last().pose());

            MatrixStackUtils.multiply(context.stack, this.holdOf(part));
            grounds.during(() -> this.renderBodyPart(part, context));
            context.undeform(undeformed);
            context.stack.popPose();
        });

        this.bones.clear();
        context.stack.popPose();
    }

    /** @param root where the root of the model is drawn */
    private BevelGrounds groundsOf(BodyPart part, Matrix4f root)
    {
        ModelInstance model = this.getModel();
        String bone = part.bone.get();

        if (model == null || !(model.model instanceof Model cubes))
        {
            return BevelGrounds.NONE;
        }

        return BevelGrounds.of(
            cubes, bone, (id) -> this.bones.get(id).attachment(), root, () -> FormBevels.carries(this.form, bone, cubes.getAllGroupKeys(), cubes::getParentGroupKey)
        );
    }

    /** From what hangs from the bone of a body part to the root of the model; one with no bone stands as the form does, which the model is turned from. */
    private Matrix4f holdOf(BodyPart part)
    {
        Matrix4f matrix = this.bones.get(part.bone.get()).attachment();

        return matrix == null ? new Matrix4f().rotateY(MathUtils.PI) : matrix;
    }

    /** Its limbs are hidden one by one, and what hangs from them needs the model to be posed. */
    @Override
    protected void renderHidden(FormRenderingContext context)
    {
        this.worldDraw.renderHidden(context);
    }

    /** A model does it limb by limb once it is posed, in the middle of its draw (see ModelFormDrawPipeline). */
    @Override
    protected void prepareGeometry(FormRenderingContext context)
    {}

    @Override
    protected FormGeometry partsGeometry()
    {
        return this.drawPipeline.getGeometry();
    }

    @Override
    protected Matrix4f holdOf(BodyPart part, FormRenderingContext context)
    {
        return new Matrix4f(this.holdOf(part));
    }

    @Override
    public int averageColor()
    {
        ModelInstance model = this.getModel();
        Link texture = this.form.texture.get() != null || model == null ? this.form.texture.get() : model.texture;

        return AverageColors.texture(texture, this.form.color.get());
    }

    @Override
    protected void measureShape(String bone, Matrix4f root, List<GeometryPiece.Part> out)
    {
        ModelInstance model = this.getModel();

        if (model != null && model.model != null)
        {
            /* The mesh of a skinned model is turned once more when it is drawn */
            DrawnParts.add(out, bone, ModelColorBounds.of(model.model), model.model instanceof Model ? root : new Matrix4f(root).rotateY(MathUtils.PI));
        }
    }

    /** Adds the body parts that hang from a limb of the model that is posed now. */
    private void measureHanging(String limb, List<GeometryPiece.Part> out)
    {
        for (BodyPart part : this.form.parts.getAllTyped())
        {
            if (this.drawPipeline.getGeometry().limbOf(part.bone.get()).equals(limb))
            {
                this.measureBodyPart(part, limb, new Matrix4f(), this.holdOf(part), out);
            }
        }
    }

    /** The pose of the model: the parts that use the same model pose it again when they are drawn, and the draw of this form goes on with what they left. */
    @Override
    protected Runnable keepDrawState()
    {
        ModelInstance model = this.getModel();

        if (model == null || model.model == null)
        {
            return super.keepDrawState();
        }

        BobjPoseSnapshot skeleton = model.model instanceof BOBJModel skinned ? BobjPoseSnapshot.capture(skinned.getArmature()) : null;
        ModelPoseSnapshot groups = ModelPoseSnapshot.capture(model.model.getAllGroups());
        Runnable bones = this.bones.keep();
        Runnable geometry = this.drawPipeline.getGeometry().keep();
        boolean partsDrawn = this.partsDrawn;

        return () ->
        {
            if (skeleton != null)
            {
                skeleton.apply();
            }

            groups.restore();
            bones.run();
            geometry.run();
            this.partsDrawn = partsDrawn;
        };
    }

    @Override
    public void collectMatrices(IEntity entity, PoseStack stack, MatrixCache matrices, String prefix, float transition)
    {
        ModelInstance model = this.getModel();
        Matrix4f mm = new Matrix4f();
        Matrix4f oo = new Matrix4f();

        stack.pushPose();
        this.applyTransforms(stack, true, transition);
        oo.set(stack.last().pose());
        stack.popPose();

        stack.pushPose();
        this.applyTransforms(stack, false, transition);
        mm.set(stack.last().pose());

        matrices.put(prefix, mm, oo);

        if (this.animator != null && model != null)
        {
            model.model.resetPose();

            this.animator.applyActions(entity, model, transition);
            model.model.applyPose(this.getPose());

            /* As it is drawn, but for the physics, which only go on from what was drawn */
            if (!matrices.isUnsolved())
            {
                ModelIKRuntime.apply(model, this.form, this.form.ikTargetOverrides, this.form.poleTargetOverrides, matrices.place(mm));
                ModelConstraintsRuntime.apply(model.model, this.form, matrices.place(mm));
            }

            stack.mulPose(Axis.YP.rotation(MathUtils.PI));
            this.drawPipeline.captureMatrices(model);
        }

        this.collectRenderedMatrices(entity, stack, matrices, prefix, transition, null);
        stack.popPose();
    }

    public void collectArmMatrices(IEntity entity, PoseStack stack, MatrixCache matrices, InteractionHand hand, float transition)
    {
        stack.pushPose();
        try
        {
            ArmorSlot slot = this.worldDraw.prepareArm(stack, hand);
            if (slot != null)
            {
                this.drawPipeline.captureMatrices(this.getModel());
                this.collectRenderedMatrices(entity, stack, matrices, "", transition, slot.group);
            }
        }
        finally
        {
            stack.popPose();
        }
    }

    private void collectRenderedMatrices(IEntity entity, PoseStack stack, MatrixCache matrices, String prefix, float transition, String armRoot)
    {
        ModelInstance model = this.getModel();
        for (Map.Entry<String, MatrixCacheEntry> entry : this.bones.entrySet())
        {
            if (armRoot != null && !ArmBoneVisibilityScope.belongs(model.getModel().getBone(entry.getKey()), armRoot)) continue;
            Matrix4f matrix = new Matrix4f();
            Matrix4f o = new Matrix4f();
            Matrix4f attachment = null;

            stack.pushPose();
            MatrixStackUtils.multiply(stack, entry.getValue().matrix());
            matrix.set(stack.last().pose());
            stack.popPose();

            stack.pushPose();
            MatrixStackUtils.multiply(stack, entry.getValue().origin());
            o.set(stack.last().pose());
            stack.popPose();

            if (entry.getValue().hasOwnAttachment())
            {
                stack.pushPose();
                MatrixStackUtils.multiply(stack, entry.getValue().attachment());
                attachment = new Matrix4f(stack.last().pose());
                stack.popPose();
            }

            matrices.put(StringUtils.combinePaths(prefix, entry.getKey()), new MatrixCacheEntry(matrix, o, entry.getValue().evaluatedRotation(), attachment, entry.getValue().move()));
        }

        int i = 0;

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            Form form = part.getForm();

            if (form != null && (armRoot == null || ArmBoneVisibilityScope.belongs(model.getModel().getBone(part.bone.get()), armRoot)))
            {
                Matrix4f matrix = this.bones.get(part.bone.get()).attachment();

                stack.pushPose();

                if (matrix != null)
                {
                    MatrixStackUtils.multiply(stack, matrix);
                }
                else
                {
                    stack.mulPose(Axis.YP.rotation(MathUtils.PI));
                }

                MatrixStackUtils.applyTransform(stack, this.bodyPartTransform(part, matrices.place(stack.last().pose())));

                FormUtilsClient.collectMatrices(form, part.useTarget.get() ? entity : part.getEntity(), stack, matrices, StringUtils.combinePaths(prefix, String.valueOf(i)), transition);

                stack.popPose();
            }

            i += 1;
        }

        this.bones.clear();
    }

    private void renderArmParts(FormRenderingContext context, String root)
    {
        ModelInstance model = this.getModel();
        for (BodyPart part : this.form.parts.getAllTyped())
        {
            Matrix4f matrix = this.bones.get(part.bone.get()).attachment();
            if (matrix == null || !ArmBoneVisibilityScope.belongs(model.getModel().getBone(part.bone.get()), root))
            {
                continue;
            }
            context.stack.pushPose();
            try
            {
                BevelGrounds grounds = this.groundsOf(part, context.stack.last().pose());

                MatrixStackUtils.multiply(context.stack, matrix);
                grounds.during(() -> this.renderBodyPart(part, context));
            }
            finally
            {
                context.stack.popPose();
            }
        }
    }

    @Override
    public void tick(IEntity entity)
    {
        this.ensureAnimator(0F);

        if (this.animator != null)
        {
            this.animator.update(entity);
            this.copyVariants.tick(entity);
        }
    }

    private final class UiPreviewHost implements ModelFormUiPreview.Host
    {
        @Override
        public void ensureAnimator(float transition)
        {
            ModelFormRenderer.this.ensureAnimator(transition);
        }

        @Override
        public ModelInstance getModel()
        {
            return ModelFormRenderer.this.getModel();
        }

        @Override
        public IAnimator getAnimator()
        {
            return ModelFormRenderer.this.animator;
        }

        @Override
        public ModelForm getForm()
        {
            return ModelFormRenderer.this.form;
        }

        @Override
        public IEntity getPreviewEntity()
        {
            return ModelFormRenderer.this.entity;
        }

        @Override
        public Pose getPose()
        {
            return ModelFormRenderer.this.getPose();
        }

        @Override
        public void preparePreview(float transition)
        {
            ModelFormRenderer.this.preparePreview(ModelFormRenderer.this.entity, transition);
        }

        @Override
        public Matrix4f getPlaced()
        {
            return ModelFormRenderer.this.getPlaced();
        }

        @Override
        public void applyUiTransforms(Matrix4f matrix, float transition)
        {
            ModelFormRenderer.this.applyTransforms(matrix, transition);
        }

        @Override
        public ModelFormDrawPipeline getDrawPipeline()
        {
            return ModelFormRenderer.this.drawPipeline;
        }

        @Override
        public void renderBodyParts(FormRenderingContext context)
        {
            ModelFormRenderer.this.renderBodyParts(ModelFormRenderer.this.ofPreview(context));
        }

        @Override
        public void renderPartsFirst(Runnable draw)
        {
            ModelFormRenderer.this.renderPartsFirst(draw);
        }
    }

    private final class WorldDrawHost implements ModelFormWorldDraw.Host
    {
        @Override
        public void renderPartsFirst(FormRenderingContext context)
        {
            int color = context.color;

            context.color = context.partsColor;

            try
            {
                ModelFormRenderer.this.renderPartsFirst(() -> ModelFormRenderer.this.renderBodyParts(context));
            }
            finally
            {
                context.color = color;
            }
        }

        @Override
        public Matrix4f getPlaced()
        {
            return ModelFormRenderer.this.getPlaced();
        }

        @Override
        public TrailPoseBake getPoseBake()
        {
            return ModelFormRenderer.this.poseBake;
        }

        @Override
        public void measureBodyParts(String bone, List<GeometryPiece.Part> out)
        {
            ModelFormRenderer.this.measureHanging(bone, out);
        }

        @Override
        public MotionBake getMotionBake()
        {
            return ModelFormRenderer.this.motion;
        }

        @Override
        public Pose getSolvePose()
        {
            return ModelFormRenderer.this.getSolvePose();
        }

        @Override
        public CopyLimbDeltas getResultPoseDeltas()
        {
            return ModelFormRenderer.this.getResultPoseDeltas();
        }

        @Override
        public void renderArmParts(FormRenderingContext context, String root)
        {
            ModelFormRenderer.this.renderArmParts(context, root);
        }

        @Override
        public void collectDrawnMatrices(FormRenderingContext context, MatrixCache matrices)
        {
            ModelFormRenderer.this.collectRenderedMatrices(context.entity, context.stack, matrices, "", context.getTransition(), null);
        }

        @Override
        public void ensureAnimator(float transition)
        {
            ModelFormRenderer.this.ensureAnimator(transition);
        }

        @Override
        public ModelInstance getModel()
        {
            return ModelFormRenderer.this.getModel();
        }

        @Override
        public IAnimator getAnimator()
        {
            return ModelFormRenderer.this.drawVariant != null ? ModelFormRenderer.this.drawVariant : ModelFormRenderer.this.animator;
        }

        @Override
        public boolean usesCopyVariant()
        {
            return ModelFormRenderer.this.drawVariant != null;
        }

        @Override
        public ModelForm getForm()
        {
            return ModelFormRenderer.this.form;
        }

        @Override
        public IEntity getPreviewEntity()
        {
            return ModelFormRenderer.this.entity;
        }

        @Override
        public Pose getPose()
        {
            return ModelFormRenderer.this.getPose();
        }

        @Override
        public ModelFormDrawPipeline getDrawPipeline()
        {
            return ModelFormRenderer.this.drawPipeline;
        }

        @Override
        public Supplier<GpuProgram> resolveWorldShader(FormRenderingContext context, Supplier<GpuProgram> mainShader)
        {
            return ModelFormRenderer.this.getShader(context, mainShader, BBSPrograms::getPickerModelsProgram);
        }
    }
}
