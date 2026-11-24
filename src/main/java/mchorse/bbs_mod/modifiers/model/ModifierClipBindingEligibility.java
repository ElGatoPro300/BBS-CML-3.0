package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IOverlayChannelProvider;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Domain eligibility for Clip-modifier numeric track bindings (C3–C5).
 * MVP scalars only: double / float / int / long / bool. Pose, shape-keys,
 * color, string, and link stay out (pose deferred; others have no overlay
 * provider or are non-scalar).
 */
public final class ModifierClipBindingEligibility
{
    private ModifierClipBindingEligibility()
    {
    }

    /**
     * {@code true} when the clip tree exposes at least one overlayable numeric
     * {@link KeyframeChannel} (not pose).
     */
    public static boolean hasNumericOverlayTrack(Clip clip)
    {
        return clip != null && scan(clip);
    }

    /**
     * {@code true} when {@code trackId} resolves to an overlayable numeric
     * channel under {@code clip}. Accepts bare channel ids and legacy HUD sheet
     * paths ({@code hud/layout/x} → {@code x}).
     */
    public static boolean hasTrack(Clip clip, String trackId)
    {
        if (clip == null || trackId == null || trackId.isEmpty())
        {
            return false;
        }

        if (findChannel(clip, trackId) != null)
        {
            return true;
        }

        String bare = bareTrackId(trackId);

        return !bare.equals(trackId) && findChannel(clip, bare) != null;
    }

    /**
     * {@code true} when a binding {@code targetPath} refers to {@code channelId}
     * (exact or legacy {@code …/channelId} sheet path).
     */
    public static boolean matchesTrack(String bindingPath, String channelId)
    {
        if (bindingPath == null || bindingPath.isEmpty() || channelId == null || channelId.isEmpty())
        {
            return false;
        }

        return channelId.equals(bindingPath) || channelId.equals(bareTrackId(bindingPath));
    }

    /** Last path segment; HUD embeds historically used {@code prefix/channelId}. */
    public static String bareTrackId(String trackId)
    {
        if (trackId == null || trackId.isEmpty())
        {
            return "";
        }

        int slash = trackId.lastIndexOf('/');

        if (slash < 0 || slash >= trackId.length() - 1)
        {
            return trackId;
        }

        return trackId.substring(slash + 1);
    }

    public static boolean isNumericOverlayChannel(KeyframeChannel<?> channel)
    {
        if (channel == null)
        {
            return false;
        }

        IOverlayChannelProvider provider = IOverlayChannelProvider.of(channel.getFactory());

        if (provider == null || !provider.supportsKeyframeOverlay())
        {
            return false;
        }

        Object factory = channel.getFactory();

        /* Explicit CLIP MVP allowlist — not “any IOverlayChannelProvider”. */
        return factory == KeyframeFactories.DOUBLE
            || factory == KeyframeFactories.FLOAT
            || factory == KeyframeFactories.INTEGER
            || factory == KeyframeFactories.LONG
            || factory == KeyframeFactories.BOOLEAN;
    }

    private static boolean scan(BaseValue value)
    {
        if (value instanceof KeyframeChannel<?> channel)
        {
            return isNumericOverlayChannel(channel);
        }

        if (value instanceof ValueGroup group)
        {
            for (BaseValue child : group.getAll())
            {
                if (scan(child))
                {
                    return true;
                }
            }
        }

        return false;
    }

    private static KeyframeChannel<?> findChannel(BaseValue value, String trackId)
    {
        if (value instanceof KeyframeChannel<?> channel)
        {
            return trackId.equals(channel.getId()) && isNumericOverlayChannel(channel)
                ? channel
                : null;
        }

        if (value instanceof ValueGroup group)
        {
            for (BaseValue child : group.getAll())
            {
                KeyframeChannel<?> found = findChannel(child, trackId);

                if (found != null)
                {
                    return found;
                }
            }
        }

        return null;
    }
}
