package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.Set;

/**
 * Relocates explicit inspector-only companion keys ({@code scope/*},
 * {@code mask/*}, {@code targets/*}, {@code replay/*}) when a visible dope key moves.
 *
 * <p>Approach A: only keys that already exist at {@code fromTick} are moved —
 * nothing is sampled or pinned from interpolation.</p>
 */
public final class ModifierKeyframeCompanionMove
{
    private static final float TICK_EPSILON = 1.0E-4F;

    private ModifierKeyframeCompanionMove()
    {
    }

    /**
     * Moves every companion key of {@code instanceId} at {@code fromTick} by
     * {@code diff} ticks. No-op when {@code diff} is ~0 or no keys exist there.
     */
    public static void moveBy(
        ModifierKeyframeMaps maps,
        String instanceId,
        float fromTick,
        float diff
    )
    {
        moveByExcept(maps, instanceId, fromTick, diff, Set.of());
    }

    /**
     * Like {@link #moveBy}, but skips channel paths already shifted by the
     * multi-selection {@code setTickBy} (avoids double-applying {@code diff}).
     */
    public static void moveByExcept(
        ModifierKeyframeMaps maps,
        String instanceId,
        float fromTick,
        float diff,
        Set<String> excludePaths
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        if (Math.abs(diff) <= TICK_EPSILON)
        {
            return;
        }

        String prefix = ModifierKeyframePaths.bankPrefix(instanceId, maps.getActiveBank(instanceId));
        Set<String> skip = excludePaths == null ? Set.of() : excludePaths;

        maps.forEachPath(path ->
        {
            if (path == null || !path.startsWith(prefix) || skip.contains(path))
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

            moveKeyAt(maps.get(path), fromTick, fromTick + diff);
        });
    }

    private static void moveKeyAt(KeyframeChannel<?> channel, float fromTick, float toTick)
    {
        if (channel == null || channel.isEmpty())
        {
            return;
        }

        Keyframe<?> key = findKeyAt(channel, fromTick);

        if (key == null)
        {
            return;
        }

        key.setTick(toTick, false);
        channel.sort();
        /* Coalesce deferred to drag submit / dirty commit (live drag safe). */
    }

    private static Keyframe<?> findKeyAt(KeyframeChannel<?> channel, float tick)
    {
        for (Keyframe<?> keyframe : channel.getKeyframes())
        {
            if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= TICK_EPSILON)
            {
                return keyframe;
            }
        }

        return null;
    }
}
