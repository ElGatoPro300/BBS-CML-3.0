package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Collects Replay/Properties companion float paths (channels / mask / bones)
 * for the expanded Modifiers timeline Bindings subgroup.
 */
public final class ModifierReplayCompanionWeights
{
    /**
     * Runtime empty-channel fallback ({@code ModifierReplayOverlay} /
     * {@code resolveFloat(..., 1F)}). Dope insert must match — float factory
     * {@code createEmpty()} is {@code 0}, which would kill overlay strength.
     */
    public static final float EMPTY_CHANNEL_FALLBACK = 1F;

    private static final float TICK_EPSILON = 1.0E-4F;

    public static final class Leaf
    {
        public final String path;
        public final String bindingId;
        public final String kindSegment;
        public final String leafId;
        public final String bindingLabel;

        public Leaf(String path, String bindingId, String kindSegment, String leafId, String bindingLabel)
        {
            this.path = path;
            this.bindingId = bindingId;
            this.kindSegment = kindSegment;
            this.leafId = leafId;
            this.bindingLabel = bindingLabel;
        }
    }

    private ModifierReplayCompanionWeights()
    {
    }

    /**
     * After a first dope insert on a previously empty {@code replay/…} weight
     * channel, replace factory {@code 0} with {@link #EMPTY_CHANNEL_FALLBACK}.
     * No-op when the channel already had keys (interpolate path) or the value
     * is not exactly {@code 0}.
     *
     * @return {@code true} if the inserted key was adjusted
     */
    @SuppressWarnings("unchecked")
    public static boolean applyInsertDefaultIfNeeded(KeyframeChannel<?> channel, float tick)
    {
        if (channel == null
            || channel.getFactory() != KeyframeFactories.FLOAT
            || channel.getKeyframes().size() != 1)
        {
            return false;
        }

        Keyframe<Float> keyframe = (Keyframe<Float>) channel.get(0);

        if (keyframe == null || Math.abs(keyframe.getTick() - tick) > TICK_EPSILON)
        {
            return false;
        }

        Float value = keyframe.getValue();

        if (value == null || value.floatValue() != 0F)
        {
            return false;
        }

        keyframe.setValue(EMPTY_CHANNEL_FALLBACK, false);

        return true;
    }

    /**
     * Relative sink params ({@code replay/<id>/channels|mask|bones/…}) for the
     * weight leaves a binding would show under Bindings companions.
     */
    public static List<String> relativeWeightParams(ModifierReplayBinding binding)
    {
        if (binding == null)
        {
            return List.of();
        }

        String bindingId = binding.bindingId.get();

        if (bindingId == null || bindingId.isEmpty())
        {
            return List.of();
        }

        List<String> out = new ArrayList<>();

        if (binding.getKind() == ModifierReplayBindingKind.POSE_TRACK)
        {
            for (String componentId : selectedMaskIds(binding))
            {
                String param = ModifierKeyframePaths.replayMaskParam(bindingId, componentId);

                if (!param.isEmpty())
                {
                    out.add(param);
                }
            }

            for (String bone : binding.bones.get())
            {
                if (bone == null || bone.isEmpty())
                {
                    continue;
                }

                String param = ModifierKeyframePaths.replayBoneParam(bindingId, bone);

                if (!param.isEmpty())
                {
                    out.add(param);
                }
            }
        }
        else
        {
            for (String channelId : selectedChannelIds(binding))
            {
                String param = ModifierKeyframePaths.replayChannelParam(bindingId, channelId);

                if (!param.isEmpty())
                {
                    out.add(param);
                }
            }
        }

        return out;
    }

    /**
     * Insert weight {@link #EMPTY_CHANNEL_FALLBACK} at {@code tick} for each
     * leaf of a newly created binding (skip paths that already have a key).
     */
    @SuppressWarnings("unchecked")
    public static void seedBindingWeightsAtTick(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierReplayBinding binding,
        float tick
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty() || binding == null)
        {
            return;
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        for (String relative : relativeWeightParams(binding))
        {
            String path = ModifierKeyframePaths.path(instanceId, bank, relative);
            KeyframeChannel<Float> channel = (KeyframeChannel<Float>) maps.getOrCreate(
                path, KeyframeFactories.FLOAT
            );

            if (channel == null || hasKeyAt(channel, tick))
            {
                continue;
            }

            channel.insert(tick, EMPTY_CHANNEL_FALLBACK, false);
        }
    }

    public static List<Leaf> collectVisible(Modifier modifier, ModifierKeyframeMaps maps)
    {
        if (modifier == null || maps == null)
        {
            return List.of();
        }

        String instanceId = modifier.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        LinkedHashSet<String> seenPaths = new LinkedHashSet<>();
        List<Leaf> out = new ArrayList<>();

        for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
        {
            if (binding == null)
            {
                continue;
            }

            String bindingId = binding.bindingId.get();
            String label = bindingLabel(binding);

            if (bindingId == null || bindingId.isEmpty())
            {
                continue;
            }

            if (binding.getKind() == ModifierReplayBindingKind.POSE_TRACK)
            {
                for (String componentId : selectedMaskIds(binding))
                {
                    addLeaf(
                        out, seenPaths,
                        ModifierKeyframePaths.replayMaskPath(instanceId, bank, bindingId, componentId),
                        bindingId, "mask", componentId, label
                    );
                }

                for (String bone : binding.bones.get())
                {
                    if (bone == null || bone.isEmpty())
                    {
                        continue;
                    }

                    addLeaf(
                        out, seenPaths,
                        ModifierKeyframePaths.replayBonePath(instanceId, bank, bindingId, bone),
                        bindingId, "bones", bone, label
                    );
                }
            }
            else
            {
                for (String channelId : selectedChannelIds(binding))
                {
                    addLeaf(
                        out, seenPaths,
                        ModifierKeyframePaths.replayChannelPath(instanceId, bank, bindingId, channelId),
                        bindingId, "channels", channelId, label
                    );
                }
            }
        }

        /* Orphan keyed replay leaves (binding removed or id changed). */
        String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);

        maps.forEachPath(path ->
        {
            if (path == null || !path.startsWith(prefix) || !ModifierKeyframePaths.isReplayPath(path))
            {
                return;
            }

            if (seenPaths.contains(path))
            {
                return;
            }

            KeyframeChannel<?> channel = maps.get(path);

            if (channel == null || channel.isEmpty())
            {
                return;
            }

            String bindingId = ModifierKeyframePaths.extractReplayBindingId(path);
            String leafId = ModifierKeyframePaths.extractReplayLeafId(path);

            addLeaf(out, seenPaths, path, bindingId, "replay", leafId, bindingId);
        });

        return out;
    }

    private static void addLeaf(
        List<Leaf> out,
        Set<String> seenPaths,
        String path,
        String bindingId,
        String kindSegment,
        String leafId,
        String bindingLabel
    )
    {
        if (path == null || path.isEmpty() || !seenPaths.add(path))
        {
            return;
        }

        out.add(new Leaf(path, bindingId, kindSegment, leafId, bindingLabel));
    }

    private static Set<String> selectedChannelIds(ModifierReplayBinding binding)
    {
        Set<String> channels = binding.channels.get();

        if (channels == null || channels.isEmpty())
        {
            return Set.of();
        }

        return channels;
    }

    private static List<String> selectedMaskIds(ModifierReplayBinding binding)
    {
        Set<String> channels = binding.channels.get();
        List<String> ids = new ArrayList<>();

        if (channels == null || channels.isEmpty())
        {
            return ModifierTransformComponent.SHAKE_DEFAULT_IDS;
        }

        for (String id : ModifierTransformComponent.ALL_IDS)
        {
            if (channels.contains(id))
            {
                ids.add(id);
            }
        }

        if (ids.isEmpty())
        {
            for (String id : channels)
            {
                if (id != null && !id.isEmpty())
                {
                    ids.add(id);
                }
            }
        }

        Collections.sort(ids);

        return ids;
    }

    private static String bindingLabel(ModifierReplayBinding binding)
    {
        String path = binding.targetPath.get();

        if (path == null || path.isEmpty())
        {
            return binding.bindingId.get();
        }

        int slash = path.lastIndexOf('/');

        return slash == -1 ? path : path.substring(slash + 1);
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
}
