package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.ModifierTargetFilter;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Multiply-then-interpolate for {@code amount × scope} strengths.
 *
 * <p>Independent channel interpolation then multiply
 * ({@code interp(amount) × interp(wScope)}) creates a mid-segment bump when
 * e.g. Form+amount0 → Limb+amount1. MTI evaluates {@code amount×w} at each
 * amount-segment endpoint and interpolates those products with the amount
 * key's interpolation, so endpoint zeros stay zero through the fade.</p>
 */
public final class ModifierAmountScopeMti
{
    private ModifierAmountScopeMti()
    {
    }

    public static float formStrength(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        float amountFallback,
        ModifierTargetFilter filter
    )
    {
        return strength(context, maps, instanceId, tick, amountFallback, filter, true);
    }

    public static float limbStrength(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        float amountFallback,
        ModifierTargetFilter filter
    )
    {
        return strength(context, maps, instanceId, tick, amountFallback, filter, false);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static float strength(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        float amountFallback,
        ModifierTargetFilter filter,
        boolean form
    )
    {
        if (context == ModifierKeyframeContext.FORM_DEFAULTS || maps == null
            || instanceId == null || instanceId.isEmpty())
        {
            return classicProduct(context, maps, instanceId, tick, amountFallback, filter, form);
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        String amountPath = ModifierKeyframePaths.path(instanceId, bank, "amount");
        KeyframeChannel raw = maps.get(amountPath);

        if (raw == null || raw.isEmpty())
        {
            return classicProduct(context, maps, instanceId, tick, amountFallback, filter, form);
        }

        KeyframeChannel<Float> amountChannel = (KeyframeChannel<Float>) raw;
        Keyframe<Float> first = amountChannel.getKeyframes().get(0);

        if (tick < first.getTick())
        {
            /* Match amount hold + scope pre-first fallback (not product-at-first). */
            return classicProduct(context, maps, instanceId, tick, amountFallback, filter, form);
        }

        KeyframeSegment<Float> segment = amountChannel.findSegment(tick);

        if (segment == null)
        {
            return classicProduct(context, maps, instanceId, tick, amountFallback, filter, form);
        }

        float amountA = floatValue(segment.a.getValue(), amountFallback);
        float scopeA = scopeAt(context, maps, instanceId, bank, segment.a.getTick(), filter, form);
        float productA = amountA * scopeA;

        if (segment.isSame())
        {
            return productA;
        }

        float amountB = floatValue(segment.b.getValue(), amountFallback);
        float scopeB = scopeAt(context, maps, instanceId, bank, segment.b.getTick(), filter, form);
        float productB = amountB * scopeB;

        segment.setup(tick);

        Float blended = KeyframeFactories.FLOAT.interpolate(
            productA,
            productA,
            productB,
            productB,
            segment.a.getInterpolation(),
            segment.x
        );

        return blended != null ? blended : productA;
    }

    private static float classicProduct(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        float amountFallback,
        ModifierTargetFilter filter,
        boolean form
    )
    {
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);
        float amount = ModifierKeyframeResolver.resolveFloat(
            context,
            maps,
            ModifierKeyframePaths.path(instanceId, bank, "amount"),
            tick,
            amountFallback
        );
        float scope = form
            ? ModifierScopeWeights.resolveForm(context, maps, instanceId, bank, tick, filter)
            : ModifierScopeWeights.resolveLimb(context, maps, instanceId, bank, tick, filter);

        return amount * scope;
    }

    private static float scopeAt(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        float tick,
        ModifierTargetFilter filter,
        boolean form
    )
    {
        return form
            ? ModifierScopeWeights.resolveForm(context, maps, instanceId, bank, tick, filter)
            : ModifierScopeWeights.resolveLimb(context, maps, instanceId, bank, tick, filter);
    }

    private static float floatValue(Float value, float fallback)
    {
        return value != null ? value : fallback;
    }
}
