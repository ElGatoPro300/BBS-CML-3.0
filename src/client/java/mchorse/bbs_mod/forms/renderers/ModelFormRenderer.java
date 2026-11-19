package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.AnimationConfigResolver;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.cubic.animation.VanillaPlayerAnimator;
import mchorse.bbs_mod.cubic.ik.ModelIKDebug;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.cubic.physics.ModelPhysicsDebug;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.model.ArmBoneVisibilityScope;
import mchorse.bbs_mod.forms.renderers.model.ModelFormDrawPipeline;
import mchorse.bbs_mod.forms.renderers.model.ModelFormUiPreview;
import mchorse.bbs_mod.forms.renderers.model.ModelFormWorldDraw;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Model form orchestrator: animation / pose / bone matrices; UI and world draws live in collaborators.
 */
public class ModelFormRenderer extends FormRenderer<ModelForm> implements ITickable
{
    private static Matrix4f uiMatrix = new Matrix4f();

    private final MatrixCache bones = new MatrixCache();
    private final ModelFormDrawPipeline drawPipeline;
    private final ModelFormUiPreview uiPreview;
    private final ModelFormWorldDraw worldDraw;

    private final AnimationConfigResolver actionConfigs = new AnimationConfigResolver();
    private ActionsConfig lastConfigs;
    private IAnimator animator;
    private ModelInstance lastModel;

    private IEntity entity = new StubEntity();

    public ModelFormRenderer(ModelForm form)
    {
        super(form);

        this.drawPipeline = new ModelFormDrawPipeline(form, this.bones, this::getPose, this::getAnimator);
        this.uiPreview = new ModelFormUiPreview(new UiPreviewHost());
        this.worldDraw = new ModelFormWorldDraw(new WorldDrawHost());
    }

    @Override
    protected void applyTransforms(MatrixStack stack, boolean origin, float transition)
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

    public static Matrix4f getUIMatrix(UIContext context, int x1, int y1, int x2, int y2)
    {
        float scale = (y2 - y1) / 2.5F;
        int x = x1 + (x2 - x1) / 2;
        float y = y1 + (y2 - y1) * 0.85F;
        float angle = MathUtils.toRad(context.mouseX - (x1 + x2) / 2) + MathUtils.PI;

        if (BBSSettings.modelPreviewMode.get() != BBSSettings.MODEL_PREVIEW_CLASSIC)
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
        ModelInstance instance = BBSModClient.getModels().getModel(form.model.get());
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
        Pose pose = this.form.pose.get().copy();
        Pose overlay = this.form.poseOverlay.get();

        this.applyPose(pose, overlay);

        for (ValuePose newPose : this.form.additionalOverlays)
        {
            this.applyPose(pose, newPose.get());
        }

        return pose;
    }

    private void applyPose(Pose targetPose, Pose pose)
    {
        for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
        {
            PoseTransform poseTransform = targetPose.get(entry.getKey());
            PoseTransform value = entry.getValue();
            if (value.texture != null) poseTransform.copyTexture(value);

            if (value.fix != 0)
            {
                poseTransform.translate.lerp(value.translate, value.fix);
                poseTransform.scale.lerp(value.scale, value.fix);
                poseTransform.lerpRotation(value, value.fix);
            }
            else
            {
                poseTransform.translate.add(value.translate);
                poseTransform.scale.add(value.scale).sub(1, 1, 1);
                poseTransform.addRotation(value);
            }
        }
    }

    public void resetAnimator()
    {
        this.animator = null;
        this.lastModel = null;
    }

    public void ensureAnimator(float transition)
    {
        ModelInstance model = this.getModel();
        ActionsConfig actionsConfig = model == null ? this.form.actions.get() : this.actionConfigs.resolve(model.actions, this.form.actions.get());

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
    public boolean renderArm(MatrixStack matrices, int light, AbstractClientPlayerEntity player, Hand hand)
    {
        if (this.worldDraw.renderArm(matrices, light, player, hand))
        {
            return true;
        }

        return super.renderArm(matrices, light, player, hand);
    }

    public boolean renderArm(FormRenderingContext context, Hand hand)
    {
        return this.worldDraw.renderArm(context, hand);
    }

    @Override
    public void render3D(FormRenderingContext context)
    {
        this.worldDraw.render3D(context);
    }

    public boolean renderArmPreview(MatrixStack matrices, int light, AbstractClientPlayerEntity player, Hand hand)
    {
        return this.worldDraw.renderArm(matrices, light, player, hand, true);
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
        ModelIKDebug.renderPicking(context.stack, context.stencilMap, model.model, this.form, this.form);
        ModelPhysicsDebug.renderPicking(context.stack, context.stencilMap, model.model, this.form, this.form);
    }

    @Override
    public void renderBodyParts(FormRenderingContext context)
    {
        context.stack.push();

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            Matrix4f matrix = this.bones.get(part.bone.get()).matrix();

            context.stack.push();

            if (matrix != null)
            {
                MatrixStackUtils.multiply(context.stack, matrix);
            }
            else
            {
                context.stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
            }

            this.renderBodyPart(part, context);

            context.stack.pop();
        }

        this.bones.clear();
        context.stack.pop();
    }

    @Override
    public void collectMatrices(IEntity entity, MatrixStack stack, MatrixCache matrices, String prefix, float transition)
    {
        ModelInstance model = this.getModel();
        Matrix4f mm = new Matrix4f();
        Matrix4f oo = new Matrix4f();

        stack.push();
        this.applyTransforms(stack, true, transition);
        oo.set(stack.peek().getPositionMatrix());
        stack.pop();

        stack.push();
        this.applyTransforms(stack, false, transition);
        mm.set(stack.peek().getPositionMatrix());

        matrices.put(prefix, mm, oo);

        if (this.animator != null && model != null)
        {
            model.model.resetPose();

            this.animator.applyActions(entity, model, transition);
            model.model.applyPose(this.getPose());

            stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
            this.drawPipeline.captureMatrices(model);
        }

        this.collectRenderedMatrices(entity, stack, matrices, prefix, transition, null);
        stack.pop();
    }

    public void collectArmMatrices(IEntity entity, MatrixStack stack, MatrixCache matrices, Hand hand, float transition)
    {
        stack.push();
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
            stack.pop();
        }
    }

    private void collectRenderedMatrices(IEntity entity, MatrixStack stack, MatrixCache matrices, String prefix, float transition, String armRoot)
    {
        ModelInstance model = this.getModel();
        for (Map.Entry<String, MatrixCacheEntry> entry : this.bones.entrySet())
        {
            if (armRoot != null && !ArmBoneVisibilityScope.belongs(model.getModel().getBone(entry.getKey()), armRoot)) continue;
            Matrix4f matrix = new Matrix4f();
            Matrix4f o = new Matrix4f();

            stack.push();
            MatrixStackUtils.multiply(stack, entry.getValue().matrix());
            matrix.set(stack.peek().getPositionMatrix());
            stack.pop();

            stack.push();
            MatrixStackUtils.multiply(stack, entry.getValue().origin());
            o.set(stack.peek().getPositionMatrix());
            stack.pop();

            matrices.put(StringUtils.combinePaths(prefix, entry.getKey()), matrix, o, entry.getValue().evaluatedRotation());
        }

        int i = 0;

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            Form form = part.getForm();

            if (form != null && (armRoot == null || ArmBoneVisibilityScope.belongs(model.getModel().getBone(part.bone.get()), armRoot)))
            {
                Matrix4f matrix = this.bones.get(part.bone.get()).matrix();

                stack.push();

                if (matrix != null)
                {
                    MatrixStackUtils.multiply(stack, matrix);
                }
                else
                {
                    stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
                }

                MatrixStackUtils.applyTransform(stack, part.transform.get());

                FormUtilsClient.getRenderer(form).collectMatrices(part.useTarget.get() ? entity : part.getEntity(), stack, matrices, StringUtils.combinePaths(prefix, String.valueOf(i)), transition);

                stack.pop();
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
            Matrix4f matrix = this.bones.get(part.bone.get()).matrix();
            if (matrix == null || !ArmBoneVisibilityScope.belongs(model.getModel().getBone(part.bone.get()), root))
            {
                continue;
            }
            context.stack.push();
            try
            {
                MatrixStackUtils.multiply(context.stack, matrix);
                this.renderBodyPart(part, context);
            }
            finally
            {
                context.stack.pop();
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
            ModelFormRenderer.this.renderBodyParts(context);
        }
    }

    private final class WorldDrawHost implements ModelFormWorldDraw.Host
    {
        @Override
        public void renderArmParts(FormRenderingContext context, String root)
        {
            ModelFormRenderer.this.renderArmParts(context, root);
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
        public ModelFormDrawPipeline getDrawPipeline()
        {
            return ModelFormRenderer.this.drawPipeline;
        }

        @Override
        public Supplier<ShaderProgram> resolveWorldShader(FormRenderingContext context, Supplier<ShaderProgram> mainShader)
        {
            if (context.isPicking())
            {
                ShaderProgram pickerProgram = BBSShaders.getPickerModelsProgram();

                ModelFormRenderer.this.setupTarget(context, pickerProgram);

                return () -> pickerProgram;
            }

            return mainShader;
        }
    }
}
