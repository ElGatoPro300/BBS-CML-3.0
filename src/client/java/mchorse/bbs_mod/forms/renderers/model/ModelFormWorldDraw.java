package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.ik.ModelIKRuntime;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.cubic.physics.ModelPhysicsRuntime;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.WorldRenderScope;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;

import com.mojang.blaze3d.opengl.GlStateManager;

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

        ModelFormDrawPipeline getDrawPipeline();

        Supplier<ShaderProgram> resolveWorldShader(FormRenderingContext context, Supplier<ShaderProgram> mainShader);
    }

    private final Host host;

    public ModelFormWorldDraw(Host host)
    {
        this.host = host;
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
            model.model.resetPose();

            animator.applyActions(context.entity, model, context.getTransition());
            model.model.applyPose(this.host.getPose());
            ModelIKRuntime.apply(model, form, form.ikTargetOverrides, form.poleTargetOverrides);
            ModelPhysicsRuntime.apply(context.entity, model, form, context.getTransition(), context.stack.peek().getPositionMatrix());

            context.stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));

            BBSModClient.getTextures().bindTexture(texture);

            Supplier<ShaderProgram> mainShader = BBSRendering.useIrisWorldEntityShader(model.isVAORendered())
                ? BBSRendering::getEntityTranslucentProgram
                : BBSShaders::getModel;
            if (context.captureAlbedo)
            {
                mainShader = BBSShaders::getModelCapture;
            }
            Supplier<ShaderProgram> shader = this.host.resolveWorldShader(context, mainShader);

            this.host.getDrawPipeline().renderModel(context.entity, shader, context.stack, model, context.light, context.overlay, color, context.ui, context.stencilMap, context.getTransition());
        }
    }

    public boolean renderArm(MatrixStack matrices, int light, AbstractClientPlayerEntity player, Hand hand)
    {
        return this.renderArm(matrices, light, player, hand, false);
    }

    public boolean renderArm(MatrixStack matrices, int light, AbstractClientPlayerEntity player, Hand hand, boolean preview)
    {
        this.host.ensureAnimator(0F);
        ModelInstance model = this.host.getModel();
        IAnimator animator = this.host.getAnimator();

        if (animator != null && model != null)
        {
            ArmorSlot slot = hand == Hand.MAIN_HAND ? model.fpMain : model.fpOffhand;

            if (slot == null)
            {
                return false;
            }

            ModelForm form = this.host.getForm();
            Link link = form.texture.get();
            Link texture = link == null ? model.texture : link;
            Color color = form.color.get().copy();

            for (ModelGroup group : model.getModel().getAllGroups())
            {
                ModelGroup g = group;
                boolean visible = false;

                while (g != null)
                {
                    if (g.id.equals(slot.group))
                    {
                        visible = true;

                        break;
                    }

                    g = g.parent;
                }

                group.visible = visible;
            }

            model.model.resetPose();

            matrices.push();
            matrices.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
            MatrixStackUtils.applyTransform(matrices, slot.transform);

            BBSModClient.getTextures().bindTexture(texture);

            Supplier<ShaderProgram> mainShader = !preview && BBSRendering.useIrisWorldEntityShader(model.isVAORendered())
                ? BBSRendering::getEntityTranslucentProgram
                : BBSShaders::getModel;

            GlStateManager._enableDepthTest();
            GlStateManager._enableBlend();

            Runnable draw = () -> this.host.getDrawPipeline().renderModel(this.host.getPreviewEntity(), mainShader, matrices, model, light, OverlayTexture.DEFAULT_UV, color, preview, null, 0F);

            if (preview)
            {
                /* Keep the editor's render target and viewport instead of binding the world output. */
                BBSRendering.renderOffscreen(draw);
            }
            else
            {
                try (WorldRenderScope scope = new WorldRenderScope())
                {
                    draw.run();
                }
            }

            for (ModelGroup group : model.getModel().getAllGroups())
            {
                group.visible = true;
            }

            matrices.pop();

            return true;
        }

        return false;
    }
}
