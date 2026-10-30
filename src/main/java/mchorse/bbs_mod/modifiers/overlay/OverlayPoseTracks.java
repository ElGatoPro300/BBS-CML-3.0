package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * The keyed tracks of an Overlay Pose. A track is named by a canonical {@link LimbTarget} id: the id of a bone
 * ({@code limb/head}, {@code bp/3/limb/arm}) holds a {@code PoseTransform} per key, like the bone tracks of a replay, and
 * {@code self} (the "Pose base" of a form) holds a whole {@code Pose} per key, like the pose track of a replay. The Form scope
 * and the Limb scope read the same tracks; the scope only decides which of them act.
 */
public final class OverlayPoseTracks
{
    private OverlayPoseTracks()
    {
    }

    /** Whether the target id is the whole pose of a form ("Pose base") and not one bone. */
    public static boolean isBase(String limbPath)
    {
        LimbTarget target = LimbTarget.parse(limbPath);

        return target != null && target.isSelf();
    }

    /** The factory of the keys of a track: a whole pose for the base, a bone transform for a bone. */
    public static IKeyframeFactory<?> factoryOf(String limbPath)
    {
        return isBase(limbPath) ? KeyframeFactories.POSE : KeyframeFactories.POSE_TRANSFORM;
    }

    /** The path of the track in the keys of the host. */
    public static String pathOf(String instanceId, ModifierKeyframeBank bank, String limbPath)
    {
        return ModifierKeyframePaths.poseTrackPath(instanceId, bank, limbPath);
    }

    /** The channel of a track, or {@code null} when nothing has been keyed (or created) there. */
    public static KeyframeChannel<?> channelOf(ModifierKeyframeMaps maps, String instanceId, ModifierKeyframeBank bank, String limbPath)
    {
        return maps.get(pathOf(instanceId, bank, limbPath));
    }
}
