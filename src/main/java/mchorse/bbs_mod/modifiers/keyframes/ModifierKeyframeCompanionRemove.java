package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

/**
 * Removes explicit inspector-only companion keys ({@code scope/*},
 * {@code mask/*}, {@code targets/*}, {@code replay/*}) when a visible dope key
 * is deleted, so orphan weights cannot keep contaminating earlier ticks.
 */
public final class ModifierKeyframeCompanionRemove
{
    private static final float TICK_EPSILON = 1.0E-4F;

    private ModifierKeyframeCompanionRemove()
    {
    }

    public static void removeAt(
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        String prefix = ModifierKeyframePaths.bankPrefix(instanceId, maps.getActiveBank(instanceId));

        maps.forEachPath(path ->
        {
            if (path == null || !path.startsWith(prefix))
            {
                return;
            }

            if (!ModifierKeyframePaths.isScopePath(path)
                && !ModifierKeyframePaths.isMaskPath(path)
                && !ModifierKeyframePaths.isTargetPath(path)
                && !ModifierKeyframePaths.isReplayPath(path)
                && !ModifierKeyframePaths.isFloatCompanionPath(path))
            {
                return;
            }

            removeKeyAt(maps.get(path), tick);
        });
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

        return List.of("amount", "speed");
    }

    private static void removeKeyAt(KeyframeChannel<?> channel, float tick)
    {
        if (channel == null || channel.isEmpty())
        {
            return;
        }

        for (int i = channel.getKeyframes().size() - 1; i >= 0; i--)
        {
            Keyframe<?> keyframe = channel.getKeyframes().get(i);

            if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= TICK_EPSILON)
            {
                /* Silent: paired with dope-sheet delete cache/submit. */
                channel.remove(i, false);
            }
        }
    }
}
