package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.cubic.constraints.ModelConstraintsRuntime;
import mchorse.bbs_mod.cubic.ik.ModelIKRuntime;
import mchorse.bbs_mod.cubic.physics.ModelPhysicsRuntime;
import mchorse.bbs_mod.effects.material.render.MaterialModifierPlans;
import mchorse.bbs_mod.effects.pbr.render.FormPbrBinder;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.platform.GuiDraws;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;
import mchorse.bbs_mod.utils.pose.Pose;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL11;

import java.util.function.Supplier;

/**
 * Model form draw path for dashboard / form-list UI previews.
 */
public final class ModelFormUiPreview
{
    public interface Host
    {
        void ensureAnimator(float transition);

        ModelInstance getModel();

        IAnimator getAnimator();

        ModelForm getForm();

        IEntity getPreviewEntity();

        Pose getPose();

        void applyUiTransforms(Matrix4f matrix, float transition);

        ModelFormDrawPipeline getDrawPipeline();

        /** Works out what the constraints of the form need; it poses the model, so it goes first. */
        void preparePreview(float transition);

        /** See {@link ModelFormWorldDraw.Host#getPlaced}. */
        Matrix4f getPlaced();

        void renderBodyParts(FormRenderingContext context);

        /** Runs the draw of the body parts now when some of them open a hole in the model. */
        void renderPartsFirst(Runnable draw);
    }

    private final Host host;

    public ModelFormUiPreview(Host host)
    {
        this.host = host;
    }

    public void render(UIContext context, int x1, int y1, int x2, int y2)
    {
        context.batcher.flush();

        this.host.ensureAnimator(context.getTransition());

        ModelInstance model = this.host.getModel();
        IAnimator animator = this.host.getAnimator();

        if (animator != null && model != null)
        {
            PoseStack stack = GuiMatrices.space(context.batcher.getContext());

            stack.pushPose();

            Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

            this.host.applyUiTransforms(uiMatrix, context.getTransition());

            ModelForm form = this.host.getForm();
            Link link = form.texture.get();
            Link texture = link == null ? model.texture : link;
            Color color = form.color.get();
            float scale = form.uiScale.get() * model.uiScale;

            this.host.preparePreview(context.getTransition());
            model.model.resetPose();

            if (animator instanceof Animator)
            {
                ((Animator) animator).applyActionsInUI(this.host.getPreviewEntity(), model, context.getTransition());
            }
            else animator.applyActions(null, model, context.getTransition());
            model.model.applyPose(this.host.getPose());
            ModelIKRuntime.apply(model, form, form.ikTargetOverrides, form.poleTargetOverrides, this.host.getPlaced());
            ModelPhysicsRuntime.apply(this.host.getPreviewEntity(), model, form, context.getTransition(), uiMatrix);
            ModelConstraintsRuntime.apply(model.model, form, this.host.getPlaced());

            MatrixStackUtils.multiply(stack, uiMatrix);
            stack.scale(scale, scale, scale);

            GuiDraws.depth();
            DepthConvention.depthCloserOrEqual();
            this.host.renderPartsFirst(() -> this.renderBodyParts(stack, context.getTransition()));
            FormPbrBinder.bindTexture(texture, MaterialModifierPlans.tableOf(form), System.identityHashCode(form), "", null);

            Supplier<GpuProgram> mainShader = BBSRendering.useIrisWorldEntityShader(model.isVAORendered())
                ? Programs::packModel
                : BBSPrograms::getModel;

            try (ModelOutlineRenderer.Scope outline = ModelOutlineRenderer.get().begin(form, true, false))
            {
                this.host.getDrawPipeline().renderModel(this.host.getPreviewEntity(), mainShader, stack, model, LightTexture.pack(15, 15), OverlayTexture.NO_OVERLAY, color, true, null, context.getTransition());

                this.renderBodyParts(stack, context.getTransition());
            }
            stack.popPose();

            GlState.depthFunc(GL11.GL_ALWAYS);
        }
    }

    private void renderBodyParts(PoseStack stack, float transition)
    {
        stack.pushPose();
        stack.last().normal().getScale(Vectors.EMPTY_3F);
        stack.last().normal().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

        this.host.renderBodyParts(new FormRenderingContext()
            .set(FormRenderType.ENTITY, this.host.getPreviewEntity(), stack, LightTexture.pack(15, 15), OverlayTexture.NO_OVERLAY, transition)
            .inUI());

        stack.popPose();
    }
}
