package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.pov.compat.PovIrisHandPass;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

/** Unbound root accessories use camera space independently of visible arms or held items. */
public final class PovBodyPartPlayback
{
    public static void render(PovPlaybackFrame frame, MatrixStack parent, int light)
    {
        if (BBSRendering.isIrisShadersEnabled() && !PovIrisHandPass.accepts(ItemStack.EMPTY))
        {
            return;
        }
        Form form = frame.replay().pov.hand.baseForm.get();
        form = form == null ? frame.replay().form.get() : form;
        if (form == null || form.parts.getAllTyped().stream().noneMatch(part -> part.bone.get().isBlank() && part.getForm() != null))
        {
            return;
        }
        try (PovArmFormScope scope = new PovArmFormScope(); RenderPassState state = new RenderPassState())
        {
            scope.apply(form, frame.replay().pov.hand, frame.tick());
            FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);

            if (renderer == null)
            {
                return;
            }

            GlStateManager._enableDepthTest();
            GlStateManager._depthMask(true);
            GlStateManager._depthFunc(GL11.GL_LEQUAL);
            for (BodyPart part : form.parts.getAllTyped())
            {
                if (!part.bone.get().isBlank() || part.getForm() == null)
                {
                    continue;
                }
                MatrixStack stack = new MatrixStack();
                MatrixStackUtils.multiply(stack, parent.peek().getPositionMatrix());
                stack.translate(0F, -0.75F, -1.2F);
                stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));
                FormRenderingContext context = new FormRenderingContext().set(FormRenderType.ITEM_FP, frame.entity(),
                    stack, light, OverlayTexture.DEFAULT_UV, frame.tick() - (float) Math.floor(frame.tick()));
                context.animationTick = frame.tick();
                renderer.renderBodyPart(part, context);
            }
        }
    }

    private PovBodyPartPlayback()
    {}
}
