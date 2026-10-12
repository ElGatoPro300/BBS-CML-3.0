package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Keeps the dual {@code scope/form} + {@code scope/limb} pair aligned when the
 * visible unified Scope companion track (backed by {@code scope/form}) is
 * moved, deleted, or pasted.
 */
public final class ModifierScopePairSync
{
    private static final float TICK_EPSILON = 1.0E-4F;

    private ModifierScopePairSync()
    {
    }

    /**
     * After the visible form key moved {@code fromTick → fromTick+diff}, relocate
     * an existing limb key at the source tick by the same delta.
     */
    public static void moveSibling(
        ModifierKeyframeMaps maps,
        String instanceId,
        float fromTick,
        float diff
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

        KeyframeChannel<Float> limb = limbChannel(maps, instanceId);

        if (limb == null)
        {
            return;
        }

        Keyframe<Float> key = findKeyAt(limb, fromTick);

        if (key == null)
        {
            return;
        }

        key.setTick(fromTick + diff, false);
        limb.sort();
    }

    /**
     * After the visible form key was removed at {@code tick}, drop the limb key
     * at the same tick if present.
     */
    public static void removeSibling(ModifierKeyframeMaps maps, String instanceId, float tick)
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        KeyframeChannel<Float> limb = limbChannel(maps, instanceId);

        if (limb == null || limb.isEmpty())
        {
            return;
        }

        for (int i = limb.getKeyframes().size() - 1; i >= 0; i--)
        {
            Keyframe<Float> keyframe = limb.getKeyframes().get(i);

            if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= TICK_EPSILON)
            {
                limb.remove(i, false);
            }
        }
    }

    /**
     * After a form key was pasted/duplicated to {@code destTick}, copy the limb
     * key from {@code sourceTick} when present; otherwise seed a complementary
     * exclusive weight from the form value at dest.
     */
    @SuppressWarnings("unchecked")
    public static void pasteSibling(
        ModifierKeyframeMaps maps,
        String instanceId,
        float sourceTick,
        float destTick
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        if (Math.abs(sourceTick - destTick) <= TICK_EPSILON)
        {
            return;
        }

        KeyframeChannel<Float> form = formChannel(maps, instanceId);
        KeyframeChannel<Float> limb = limbChannel(maps, instanceId);

        if (form == null || limb == null)
        {
            return;
        }

        Keyframe<Float> limbSource = findKeyAt(limb, sourceTick);

        if (limbSource != null)
        {
            Float value = limbSource.getValue();

            limb.insert(destTick, value == null ? 0F : value.floatValue(), false);

            return;
        }

        Keyframe<Float> formDest = findKeyAt(form, destTick);
        float formValue = formDest == null || formDest.getValue() == null
            ? 1F
            : formDest.getValue().floatValue();
        float complement = formValue >= 0.5F ? 0F : 1F;

        limb.insert(destTick, complement, false);
    }

    /**
     * Coalesce duplicate keys on both scope channels at {@code tick}.
     * {@code keepForm} is preserved on the visible form channel when non-null.
     */
    public static void coalesceAt(
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        Keyframe<?> keepForm
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        ModifierKeyframeColumnSync.coalesceKeep(formChannel(maps, instanceId), tick, keepForm);
        ModifierKeyframeColumnSync.coalesceKeep(limbChannel(maps, instanceId), tick, null);
    }

    public static void coalesceAt(ModifierKeyframeMaps maps, String instanceId, float tick)
    {
        coalesceAt(maps, instanceId, tick, null);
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

    private static Keyframe<Float> findKeyAt(KeyframeChannel<Float> channel, float tick)
    {
        if (channel == null || channel.isEmpty())
        {
            return null;
        }

        for (Keyframe<Float> keyframe : channel.getKeyframes())
        {
            if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= TICK_EPSILON)
            {
                return keyframe;
            }
        }

        return null;
    }
}
