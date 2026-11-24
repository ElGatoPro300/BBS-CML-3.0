package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * The keyed track of an Action Overlay: one channel of {@code ActionsOverlay} values (factory {@code actions_overlay}) under
 * {@code instances/<id>/<bank>/actions}. A track with no key, or a key with no slot, means {@code <none>}.
 */
public final class OverlayActionsTrack
{
    /** The id of the track as a parameter of the modifier. */
    public static final String PARAM = "actions";

    private OverlayActionsTrack()
    {
    }

    /** The path of the track in the keys of the host. */
    public static String pathOf(String instanceId, ModifierKeyframeBank bank)
    {
        return ModifierKeyframePaths.path(instanceId, bank, PARAM);
    }

    /** The channel of the track, or {@code null} when nothing has been keyed (or created) there. */
    @SuppressWarnings("unchecked")
    public static KeyframeChannel<ActionsOverlay> channelOf(ModifierKeyframeMaps maps, String instanceId, ModifierKeyframeBank bank)
    {
        if (maps == null)
        {
            return null;
        }

        KeyframeChannel<?> channel = maps.get(pathOf(instanceId, bank));

        return channel != null ? (KeyframeChannel<ActionsOverlay>) channel : null;
    }

    /**
     * What the track says at a tick: the key before it rules (steps), and the first key rules before it, as in every channel
     * (the actions track of a form works the same). {@code null} when there is no track or no key, which is {@code <none>} for
     * every slot. The value is shared with the key: read it, never change it.
     */
    public static ActionsOverlay valueAt(KeyframeChannel<ActionsOverlay> channel, float tick)
    {
        if (channel == null || channel.isEmpty())
        {
            return null;
        }

        return channel.interpolate(tick, null);
    }
}
