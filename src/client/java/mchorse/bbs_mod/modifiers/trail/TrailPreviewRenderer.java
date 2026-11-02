package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.InstanceDrawState;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;

import net.minecraft.client.util.math.MatrixStack;

import java.util.List;
import java.util.Map;

/**
 * Trail copies in the form editor preview. The form has no entity to move, so a
 * copy is the same form with its modifiers evaluated further back on the
 * preview clock (a Shake before the Trail trails behind itself), tinted with
 * the copy's opacity and moved / scaled by the copy's instance variables. Only
 * the offline preview (form defaults) is covered; the animation-states editor is
 * not. Copies are drawn oldest first, before the form itself.
 */
public final class TrailPreviewRenderer
{
    private TrailPreviewRenderer()
    {
    }

    public static void renderCopies(Form form, FormRenderingContext context)
    {
        if (form == null || context.isPicking() || context.stack == null || !ModifiersFeatures.isEnabled())
        {
            return;
        }

        ModifierPlaybackFrame frame = form.modifierPlayback;

        if (!frame.isExplicit() || frame.getContext() != ModifierKeyframeContext.FORM_DEFAULTS)
        {
            return;
        }

        float now = frame.getTick();
        List<Modifier> ordered = ModifierEvaluationOrder.merge(form.modifiers, null);
        List<CopyGenerator> trails = TrailCopies.active(ordered, ModifierKeyframeContext.FORM_DEFAULTS, null, now);

        if (trails.isEmpty())
        {
            TrailCopies.clearBake(form);

            return;
        }

        TrailCopies.disarmBake(form);

        CopyGenerator generator = trails.get(0);
        List<TrailNesting.Level> levels = TrailCopies.levels(
            trails, ordered, ModifierKeyframeContext.FORM_DEFAULTS, null, 0D, now, false,
            new CopyEnvironment(
                (t, distance) -> t.timeDensity.get() == 1F ? null : TrailAxis.scaled(t.timeDensity.get()),
                TrailCopies.formSize(form),
                null
            )
        );
        List<TrailInstance> plan = TrailNesting.plan(levels, now);
        Map<String, Float> weights = TrailLimbFilter.weights(generator, form, ModifierKeyframeContext.FORM_DEFAULTS, null, now);

        for (int i = plan.size() - 1; i >= 1; i--)
        {
            TrailInstance instance = plan.get(i);

            if (instance.visible() && instance.alpha() > 0.001D)
            {
                draw(form, context, generator, instance, weights, ordered, trails, now);
            }
        }

        TrailCopies.armBake(form, now, TrailNesting.window(levels));
        TrailCopies.armPoseResultSide(form, generator, ordered);
    }

    private static void draw(
        Form form,
        FormRenderingContext context,
        CopyGenerator generator,
        TrailInstance instance,
        Map<String, Float> weights,
        List<Modifier> ordered,
        List<CopyGenerator> trails,
        float now
    )
    {
        double offset = now - instance.time();
        /* A copy that is the form as it is now with its pose behind (an Array) runs its frames and its clock that far behind; a stamp keeps its age */
        double lag = instance.livePose() && !instance.frozen() ? instance.poseLag() : offset;
        Map<Modifier, Float> ticks = TrailTiming.modifierTicks(ordered, trails, instance, now);
        TrailCopies.ShiftedFrames frames = TrailCopies.ShiftedFrames.shift(form, lag, now, ticks, instance.context());

        TrailCopies.setModifierTicks(form, ticks, instance.context());
        TrailCopies.setResultSide(form, generator, ordered);
        TrailLimbFilter limbs = TrailLimbFilter.apply(generator, form, ModifierKeyframeContext.FORM_DEFAULTS, null, now);
        InstanceDrawState state = CopyRenderer.stateOf(generator, instance, ordered, trails, ModifierKeyframeContext.FORM_DEFAULTS, null, now);
        FormRenderingContext copy = TrailCopies.copyOf(context);
        MatrixStack stack = context.stack;

        /* A copy that keeps only its position reads the pose and the clock of the preview as they are now */
        boolean live = instance.livePose();

        CopyRenderer.configure(copy, context.color, form, state, TrailCopies.bakedAt(form, instance.poseTime(now), weights, live), weights);
        copy.mobStates = TrailCopies.mobStatesAt(form, instance.poseTime(now), live);

        if (!Float.isNaN(context.previewTick))
        {
            copy.previewTick = (float) (live ? context.previewTick - (instance.frozen() ? 0D : instance.poseLag()) : context.previewTick - offset);
        }

        stack.push();
        stack.translate(state.translateX(), state.translateY(), state.translateZ());

        CopyRenderer.applyGroupPose(stack, form);
        CopyRenderer.applyLocalTransform(stack, state);

        try
        {
            FormUtilsClient.render(form, copy);
        }
        finally
        {
            stack.pop();
            limbs.restore();
            frames.restore();
        }
    }
}
