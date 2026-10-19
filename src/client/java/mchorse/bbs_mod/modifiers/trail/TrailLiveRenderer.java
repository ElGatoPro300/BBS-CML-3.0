package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleEvaluator;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.RotationAxis;

import java.util.List;
import java.util.Map;

/**
 * Trail copies on live entities (a morphed player, selector entities). There is
 * nothing to re-evaluate, so the entity's position and body yaw are recorded
 * every game tick ({@link TrailLiveState}) and a copy is drawn where the entity
 * was {@code delay} ticks ago; copies that reach back before the recording
 * began stay hidden and fade in. The form's modifiers are evaluated at the
 * copy's time (a Shake before the Trail trails behind itself). The form's own
 * properties and animation are not delayed: a copy has the present pose at the
 * past place. Freeze snapshots work the same way (the place where the snapshot
 * was taken). Copies are drawn oldest first, before the original.
 */
public final class TrailLiveRenderer
{
    private TrailLiveRenderer()
    {
    }

    /**
     * Records the entity's pose and draws the copies. Call it with the matrix
     * stack at the entity's origin (before the body rotation of the original).
     *
     * @param base context of the original draw (copied for each copy)
     */
    public static void renderCopies(Form form, FormRenderingContext base, LivingEntity living, MatrixStack stack, float partial)
    {
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);

        if (form == null || renderer == null || base.isPicking() || !ModifiersFeatures.isEnabled())
        {
            return;
        }

        TrailLiveState state = renderer.trailLive;
        List<Modifier> ordered = ModifierEvaluationOrder.merge(form.modifiers, null);
        float clock = living.age + partial;
        TrailModifier trail = TrailCopies.find(ordered, ModifierKeyframeContext.FORM_DEFAULTS, null, clock);

        if (trail == null)
        {
            state.reset();
            TrailCopies.clearBake(form);

            return;
        }

        /* The position the original is drawn at is the interpolation up to tick age - 1 + partial. */
        float now = living.age - 1F + partial;
        TrailSettings settings = trail.settings(ModifierKeyframeContext.FORM_DEFAULTS, null, now);

        state.record(living.age, living.getX(), living.getY(), living.getZ(), living.bodyYaw, (int) Math.ceil(settings.window()));

        if (settings.copies() <= 0)
        {
            TrailCopies.clearBake(form);

            return;
        }

        TrailCopies.disarmBake(form);

        TrailHost host = trail.host(
            state.firstAge(),
            ModifierKeyframeContext.FORM_DEFAULTS,
            null,
            (instance, tick) -> ModifierRuleEvaluator.evaluate(
                ordered, instance, ModifierKeyframeContext.FORM_DEFAULTS, null, tick.floatValue()
            )
        );
        TrailSampler<double[]> sampler = new TrailSampler<>(state.history(), TrailLiveState.BLEND, null);
        List<TrailInstance> plan = TrailPlanner.plan(settings, host, now);
        double curX = Lerps.lerp(living.prevX, living.getX(), partial);
        double curY = Lerps.lerp(living.prevY, living.getY(), partial);
        double curZ = Lerps.lerp(living.prevZ, living.getZ(), partial);
        double curYaw = Lerps.lerp(living.prevBodyYaw, living.bodyYaw, partial);
        Map<String, Float> weights = TrailLimbFilter.weights(trail, form, ModifierKeyframeContext.FORM_DEFAULTS, null, clock);

        for (int i = plan.size() - 1; i >= 1; i--)
        {
            TrailInstance instance = plan.get(i);

            if (!instance.visible() || instance.alpha() <= 0.001D)
            {
                continue;
            }

            TrailSampler.Sample<double[]> sample = sampler.sample(instance.time(), state.firstAge());

            if (sample.kind() == TrailSampler.Kind.HIDDEN)
            {
                continue;
            }

            double[] pose = sample.state();
            boolean frozen = instance.frozen();
            TrailAnchor anchor = instance.getAnchor();
            double x = frozen && anchor != TrailAnchor.WORLD ? curX : pose[0];
            double y = frozen && anchor != TrailAnchor.WORLD ? curY : pose[1];
            double z = frozen && anchor != TrailAnchor.WORLD ? curZ : pose[2];
            double yaw = frozen && anchor == TrailAnchor.FOLLOW_ALL ? curYaw : pose[3];

            draw(form, base, trail, instance, weights, stack, clock, x - curX, y - curY, z - curZ, yaw);
        }

        TrailCopies.armBake(form, clock, settings.window());
    }

    private static void draw(
        Form form,
        FormRenderingContext base,
        TrailModifier trail,
        TrailInstance instance,
        Map<String, Float> weights,
        MatrixStack stack,
        float clock,
        double dx,
        double dy,
        double dz,
        double yaw
    )
    {
        TrailCopies.ShiftedFrames frames = TrailCopies.ShiftedFrames.shift(form, instance.context().getTimeOffset(), clock);
        TrailLimbFilter limbs = TrailLimbFilter.apply(trail, form, ModifierKeyframeContext.FORM_DEFAULTS, null, clock);
        FormRenderingContext copy = TrailCopies.copyOf(base);

        copy.color = Colors.mulA(base.color, (float) instance.alpha());
        copy.bakedPoses = TrailCopies.bakedAt(form, clock - instance.context().getTimeOffset(), weights);

        stack.push();
        stack.translate(dx + instance.offsetX(), dy + instance.offsetY(), dz + instance.offsetZ());
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) -yaw));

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
