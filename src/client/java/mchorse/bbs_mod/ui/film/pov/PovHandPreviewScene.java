package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.ui.forms.editors.utils.IFormPreviewScene;
import mchorse.bbs_mod.ui.forms.editors.utils.UIPickableFormRenderer;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.minecraft.world.InteractionHand;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

/** First-person resting placement; the same native arm/attachment paths feed mesh, stencil and matrices. */
public final class PovHandPreviewScene implements IFormPreviewScene
{
    public static Matrix4f armBase(InteractionHand hand)
    {
        float side = hand == InteractionHand.MAIN_HAND ? 1F : -1F;
        return new Matrix4f().translate(side * 0.64000005F, -0.6F, -0.71999997F)
            .rotateY((float) Math.toRadians(side * 45F)).translate(side * -1F, 3.6F, 3.5F)
            .rotateZ((float) Math.toRadians(side * 120F)).rotateX((float) Math.toRadians(200F))
            .rotateY((float) Math.toRadians(side * -135F)).translate(side * 5.6F, 0F, 0F);
    }

    private static Matrix4f cameraBase()
    {
        return new Matrix4f().translate(0F, -0.75F, -1.2F).rotateY((float) Math.PI);
    }

    @Override
    public boolean supports(Form form)
    {
        return form instanceof ModelForm;
    }

    @Override
    public void setupCamera(UIPickableFormRenderer renderer)
    {
        renderer.camera.position.set(0D);
        renderer.camera.rotation.set(0F);
        float expansion = Math.max(1F, 16F * renderer.area.h / (9F * Math.max(1, renderer.area.w)));
        renderer.camera.fov = 2F * (float) Math.atan(Math.tan(Math.toRadians(35D)) * expansion);
    }

    @Override
    public void render(Form form, FormRenderingContext context)
    {
        BBSRendering.renderOffscreen(() -> this.draw(form, context));
    }

    private void draw(Form form, FormRenderingContext context)
    {
        ModelFormRenderer renderer = (ModelFormRenderer) FormUtilsClient.getRenderer(form);
        for (InteractionHand hand : InteractionHand.values())
        {
            context.stack.pushPose();
            try
            {
                MatrixStackUtils.multiply(context.stack, armBase(hand));
                renderer.renderArm(context, hand);
            }
            finally
            {
                context.stack.popPose();
            }
        }
        context.stack.pushPose();
        try
        {
            MatrixStackUtils.multiply(context.stack, cameraBase());
            for (BodyPart part : form.parts.getAllTyped())
            {
                if (part.bone.get().isBlank()) renderer.renderBodyPart(part, context);
            }
        }
        finally
        {
            context.stack.popPose();
        }
    }

    @Override
    public MatrixCache collectMatrices(Form form, IEntity entity, float transition)
    {
        MatrixCache matrices = new MatrixCache();
        matrices.put("", new Matrix4f(), new Matrix4f());
        ModelFormRenderer renderer = (ModelFormRenderer) FormUtilsClient.getRenderer(form);
        for (InteractionHand hand : InteractionHand.values())
        {
            PoseStack stack = new PoseStack();
            MatrixStackUtils.multiply(stack, armBase(hand));
            renderer.collectArmMatrices(entity, stack, matrices, hand, transition);
        }
        int index = 0;
        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.bone.get().isBlank() && part.getForm() != null)
            {
                PoseStack stack = new PoseStack();
                MatrixStackUtils.multiply(stack, cameraBase());
                MatrixStackUtils.applyTransform(stack, part.transform.get());
                FormRenderer<?> child = FormUtilsClient.getRenderer(part.getForm());
                child.collectMatrices(part.useTarget.get() ? entity : part.getEntity(), stack, matrices, String.valueOf(index), transition);
            }
            index++;
        }
        return matrices;
    }
}
