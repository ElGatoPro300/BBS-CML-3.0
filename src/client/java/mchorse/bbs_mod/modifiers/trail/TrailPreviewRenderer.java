package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleEvaluator;
import mchorse.bbs_mod.utils.colors.Colors;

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
        TrailModifier trail = TrailCopies.find(ordered, ModifierKeyframeContext.FORM_DEFAULTS, null, now);

        if (trail == null)
        {
            TrailCopies.clearBake(form);

            return;
        }

        TrailSettings settings = trail.settings(ModifierKeyframeContext.FORM_DEFAULTS, null, now);

        if (settings.copies() <= 0)
        {
            TrailCopies.clearBake(form);

            return;
        }

        TrailCopies.disarmBake(form);

        TrailHost host = trail.host(
            0D,
            ModifierKeyframeContext.FORM_DEFAULTS,
            null,
            (instance, tick) -> ModifierRuleEvaluator.evaluate(
                ordered, instance, ModifierKeyframeContext.FORM_DEFAULTS, null, tick.floatValue()
            )
        );
        List<TrailInstance> plan = TrailPlanner.plan(settings, host, now);

        Map<String, Float> weights = TrailLimbFilter.weights(trail, form, ModifierKeyframeContext.FORM_DEFAULTS, null, now);

        for (int i = plan.size() - 1; i >= 1; i--)
        {
            TrailInstance instance = plan.get(i);

            if (instance.visible() && instance.alpha() > 0.001D)
            {
                draw(form, context, trail, instance, weights, now);
            }
        }

        TrailCopies.armBake(form, now, settings.window());
    }

    private static void draw(
        Form form,
        FormRenderingContext context,
        TrailModifier trail,
        TrailInstance instance,
        Map<String, Float> weights,
        float now
    )
    {
        double offset = now - instance.time();
        TrailCopies.ShiftedFrames frames = TrailCopies.ShiftedFrames.shift(form, offset, now);
        TrailLimbFilter limbs = TrailLimbFilter.apply(trail, form, ModifierKeyframeContext.FORM_DEFAULTS, null, now);
        FormRenderingContext copy = TrailCopies.copyOf(context);
        MatrixStack stack = context.stack;

        copy.color = Colors.mulA(context.color, (float) instance.alpha());
        copy.bakedPoses = TrailCopies.bakedAt(form, instance.time(), weights);

        if (!Float.isNaN(context.previewTick))
        {
            copy.previewTick = (float) (context.previewTick - offset);
        }

        stack.push();
        stack.translate(instance.offsetX(), instance.offsetY(), instance.offsetZ());

        if (instance.scaleX() != 1D || instance.scaleY() != 1D || instance.scaleZ() != 1D)
        {
            stack.scale((float) instance.scaleX(), (float) instance.scaleY(), (float) instance.scaleZ());
        }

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
