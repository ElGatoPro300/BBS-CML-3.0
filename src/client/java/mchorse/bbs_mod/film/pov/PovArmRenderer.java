package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.InteractionHand;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;

/** Reuses configured model first-person arm slots instead of duplicating model rendering. */
public final class PovArmRenderer
{
    public static Form form(PovPlaybackFrame frame)
    {
        Form form = frame.replay().pov.hand.baseForm.get();
        return form == null ? frame.replay().form.get() : form;
    }

    public static boolean visible(PovPlaybackFrame frame, boolean right)
    {
        return (right ? frame.replay().pov.hand.rightHandVisible : frame.replay().pov.hand.leftHandVisible).interpolate(frame.tick(), true);
    }

    public static void applyArmPose(PovPlaybackFrame frame, PoseStack matrices, boolean right)
    {
        PoseTransform pose = (right ? frame.replay().pov.hand.rightPose : frame.replay().pov.hand.leftPose).interpolate(frame.tick());

        if (pose != null)
        {
            MatrixStackUtils.applyTransform(matrices, pose);
        }
    }

    public static boolean render(PovPlaybackFrame frame, FormRenderingContext context, boolean right, Form morph)
    {
        Form form = morph == null ? form(frame) : morph;
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);
        if (!(renderer instanceof ModelFormRenderer model))
        {
            return false;
        }
        try (PovArmFormScope scope = new PovArmFormScope())
        {
            if (morph == null)
            {
                scope.apply(form, frame.replay().pov.hand, frame.tick());
            }
            return model.renderArm(context, right ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        }
    }

    public static boolean renderPlayback(PovPlaybackFrame frame, AbstractClientPlayer player, PoseStack stack, int light, boolean right)
    {
        Form form = form(frame);
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);
        if (renderer == null)
        {
            return false;
        }
        try (PovArmFormScope scope = new PovArmFormScope())
        {
            scope.apply(form, frame.replay().pov.hand, frame.tick());
            return renderer.renderArm(stack, light, player, right ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        }
    }

    public static boolean supportsModelPicking(PovPlaybackFrame frame)
    {
        return FormUtilsClient.getRenderer(form(frame)) instanceof ModelFormRenderer;
    }

    public static String collectMatrices(PovPlaybackFrame frame, PoseStack stack, boolean right, MatrixCache result,
        Form morph, KeyframeChannel<?> edited, Transform preview)
    {
        Form form = morph == null ? form(frame) : morph;
        if (!(FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer))
        {
            return null;
        }
        try (PovArmFormScope scope = new PovArmFormScope())
        {
            if (morph == null)
            {
                scope.apply(form, frame.replay().pov.hand, frame.tick(), edited, preview);
            }
            InteractionHand hand = right ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            renderer.collectArmMatrices(frame.entity(), stack, result, hand, 0F);
            if (renderer.getModel() == null)
            {
                return null;
            }
            ArmorSlot slot = right ? renderer.getModel().fpMain : renderer.getModel().fpOffhand;
            return slot == null ? null : slot.group;
        }
    }

    public static Vector3f additiveRotation(PovPlaybackFrame frame, KeyframeChannel<?> channel, Transform value)
    {
        PerLimbService.PoseBonePath path = channel == null ? null : PerLimbService.parsePoseBonePath(channel.getId());
        Form form = form(frame);
        if (path == null || form == null || !value.isModeEuler()
            || !(FormUtils.getProperty(form, path.propertyKey()) instanceof ValuePose pose))
        {
            return null;
        }
        try (PovArmFormScope scope = new PovArmFormScope())
        {
            scope.apply(form, frame.replay().pov.hand, frame.tick(), channel, value);
            Vector3f overlays = FormUtils.additivePoseRotationBase(pose, path.bone());
            PoseTransform combined = pose.get().transforms.get(path.bone());
            return overlays == null || combined == null ? null : overlays.add(combined.rotate).sub(value.rotate);
        }
    }

    private PovArmRenderer()
    {}
}
