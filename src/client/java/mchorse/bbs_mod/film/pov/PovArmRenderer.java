package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Hand;

/** Reuses configured model first-person arm slots instead of duplicating model rendering. */
public final class PovArmRenderer
{
    public static boolean render(PovPlaybackFrame frame, AbstractClientPlayerEntity player,
        MatrixStack matrices, int light, boolean right)
    {
        if (!(right ? frame.replay().pov.hand.rightHandVisible : frame.replay().pov.hand.leftHandVisible)
            .interpolate(frame.tick(), true))
        {
            return true;
        }

        Form form = frame.replay().pov.hand.baseForm.get();
        form = form == null ? frame.replay().form.get() : form;

        if (form == null)
        {
            return false;
        }

        matrices.push();

        try (PovArmFormScope scope = new PovArmFormScope())
        {
            scope.apply(form, frame.replay().pov.hand, frame.tick());
            PoseTransform pose = (right ? frame.replay().pov.hand.rightPose : frame.replay().pov.hand.leftPose).interpolate(frame.tick());

            if (pose != null)
            {
                MatrixStackUtils.applyTransform(matrices, pose);
            }

            FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);
            return renderer != null && renderer.renderArm(matrices, light, player, right ? Hand.MAIN_HAND : Hand.OFF_HAND);
        }
        finally
        {
            matrices.pop();
        }
    }

    private PovArmRenderer()
    {}
}
