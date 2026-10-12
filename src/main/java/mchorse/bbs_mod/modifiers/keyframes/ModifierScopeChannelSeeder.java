package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.ModifierTargetFilter;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Prevents left-hold from painting the whole clip on the <em>first</em> scope
 * write, without inserting intermediate dope-tick pins that split a fade.
 *
 * <p>When scope channels are empty, pins only the earliest dope tick before
 * {@code activeTick} with instance defaults. When scope is already keyed,
 * siblings are left alone so changing one key does not rewrite the others.</p>
 */
public final class ModifierScopeChannelSeeder
{
    private static final float TICK_EPSILON = 1.0E-4F;

    private ModifierScopeChannelSeeder()
    {
    }

    public static void ensureSiblingTicksPinned(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierTargetFilter filter,
        IModifierType type,
        float activeTick
    )
    {
        if (!supportsScope(type) || maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        if (ModifierScopeWeights.hasAnyScopeKeys(maps, instanceId))
        {
            return;
        }

        Float anchor = earliestDopeTickBefore(maps, instanceId, type, activeTick);

        if (anchor == null)
        {
            return;
        }

        KeyframeChannel<Float> formChannel = formChannel(maps, instanceId);
        KeyframeChannel<Float> limbChannel = limbChannel(maps, instanceId);

        if (formChannel == null || limbChannel == null)
        {
            return;
        }

        pinTick(
            formChannel,
            limbChannel,
            anchor,
            ModifierScopeWeights.defaultFormWeight(filter),
            ModifierScopeWeights.defaultLimbWeight(filter)
        );
    }

    /**
     * When a dope key is created at {@code tick} (e.g. ctrl+click) and scope is
     * already keyed elsewhere, write an exclusive Form/Limb pair at that tick
     * from the resolved dominant weight so the inspector does not show mixed
     * mid-fade chrome on a brand-new amount/speed key.
     */
    public static void pinExclusiveScopeAtTick(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierTargetFilter filter,
        IModifierType type,
        ModifierKeyframeContext context,
        float tick
    )
    {
        if (!supportsScope(type) || !ModifierScopeWeights.hasAnyScopeKeys(maps, instanceId))
        {
            return;
        }

        KeyframeChannel<Float> formChannel = formChannel(maps, instanceId);
        KeyframeChannel<Float> limbChannel = limbChannel(maps, instanceId);

        if (formChannel == null || limbChannel == null)
        {
            return;
        }

        if (hasKeyAt(formChannel, tick) && hasKeyAt(limbChannel, tick))
        {
            return;
        }

        float wForm = ModifierScopeWeights.resolveForm(context, maps, instanceId, tick, filter);
        float wLimb = ModifierScopeWeights.resolveLimb(context, maps, instanceId, tick, filter);
        float[] exclusive = ModifierScopeWeights.exclusivePair(wForm, wLimb);

        formChannel.insert(tick, exclusive[0], false);
        limbChannel.insert(tick, exclusive[1], false);
    }

    /**
     * After writing one scope weight, ensure the sibling has an explicit
     * complementary key at the same tick (avoids Form default + Limb key mix).
     */
    public static void ensureComplementaryKeyAtTick(
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        float activeTick,
        String writtenScopeId,
        float writtenValue
    )
    {
        if (!supportsScope(type) || maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        if (writtenScopeId == null || writtenScopeId.isEmpty())
        {
            return;
        }

        float complement = writtenValue >= 0.5F ? 0F : 1F;
        KeyframeChannel<Float> formChannel = formChannel(maps, instanceId);
        KeyframeChannel<Float> limbChannel = limbChannel(maps, instanceId);

        if (formChannel == null || limbChannel == null)
        {
            return;
        }

        if (ModifierKeyframePaths.SCOPE_FORM.equals(writtenScopeId))
        {
            if (!hasKeyAt(limbChannel, activeTick))
            {
                limbChannel.insert(activeTick, complement, false);
            }
        }
        else if (ModifierKeyframePaths.SCOPE_LIMB.equals(writtenScopeId))
        {
            if (!hasKeyAt(formChannel, activeTick))
            {
                formChannel.insert(activeTick, complement, false);
            }
        }
    }

    private static boolean supportsScope(IModifierType type)
    {
        return type != null && type.supportsKeyedScopeWeights();
    }

    @SuppressWarnings("unchecked")
    private static KeyframeChannel<Float> formChannel(ModifierKeyframeMaps maps, String instanceId)
    {
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        return (KeyframeChannel<Float>) maps.getOrCreate(
            ModifierKeyframePaths.scopeFormPath(instanceId, bank),
            KeyframeFactories.FLOAT
        );
    }

    @SuppressWarnings("unchecked")
    private static KeyframeChannel<Float> limbChannel(ModifierKeyframeMaps maps, String instanceId)
    {
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        return (KeyframeChannel<Float>) maps.getOrCreate(
            ModifierKeyframePaths.scopeLimbPath(instanceId, bank),
            KeyframeFactories.FLOAT
        );
    }

    private static void pinTick(
        KeyframeChannel<Float> formChannel,
        KeyframeChannel<Float> limbChannel,
        float tick,
        float formDefault,
        float limbDefault
    )
    {
        if (!hasKeyAt(formChannel, tick))
        {
            formChannel.insert(tick, formDefault, false);
        }

        if (!hasKeyAt(limbChannel, tick))
        {
            limbChannel.insert(tick, limbDefault, false);
        }
    }

    private static boolean hasKeyAt(KeyframeChannel<?> channel, float tick)
    {
        if (channel == null || channel.isEmpty())
        {
            return false;
        }

        for (Keyframe<?> keyframe : channel.getKeyframes())
        {
            if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= TICK_EPSILON)
            {
                return true;
            }
        }

        return false;
    }

    private static Float earliestDopeTickBefore(
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        float activeTick
    )
    {
        Float earliest = null;

        for (Float tick : collectDopeTicks(maps, instanceId, type))
        {
            if (tick == null || tick >= activeTick - TICK_EPSILON)
            {
                continue;
            }

            if (earliest == null || tick < earliest)
            {
                earliest = tick;
            }
        }

        return earliest;
    }

    private static Set<Float> collectDopeTicks(
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type
    )
    {
        Set<Float> ticks = new HashSet<>();

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        for (String paramId : dopeParams(type))
        {
            KeyframeChannel<?> channel = maps.get(ModifierKeyframePaths.path(instanceId, bank, paramId));

            if (channel == null || channel.isEmpty())
            {
                continue;
            }

            for (Keyframe<?> keyframe : channel.getKeyframes())
            {
                if (keyframe != null)
                {
                    ticks.add(keyframe.getTick());
                }
            }
        }

        return ticks;
    }

    private static List<String> dopeParams(IModifierType type)
    {
        if (type == null)
        {
            return List.of("amount", "speed");
        }

        List<String> dope = type.getDopeTrackParams();

        if (dope != null && !dope.isEmpty())
        {
            return dope;
        }

        List<String> animatable = type.getAnimatableParams();

        if (animatable != null && (animatable.contains("amount") || animatable.contains("speed")))
        {
            return List.of("amount", "speed");
        }

        return animatable == null || animatable.isEmpty() ? List.of("amount", "speed") : animatable;
    }
}
