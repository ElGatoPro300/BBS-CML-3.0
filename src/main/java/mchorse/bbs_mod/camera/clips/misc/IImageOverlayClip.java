package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Common domain contract for 2D screen overlay clips (ImageClip, VideoClip).
 * Exposes layout and transform properties agnostically for 2D gizmo manipulation.
 */
public interface IImageOverlayClip
{
    ValueString getOverlayId();

    default String getIdentifier()
    {
        ValueString id = this.getOverlayId();

        return id != null ? id.get() : "";
    }

    ImageOverlay getOverlay();

    ValueBoolean getUniformSize();

    ValueBoolean getUseKeyframes();

    ValueBoolean getUniformSeeded();

    ImageUniform getUniform();

    KeyframeChannel<Double> getChannelX();

    KeyframeChannel<Double> getChannelY();

    KeyframeChannel<Double> getChannelWidth();

    KeyframeChannel<Double> getChannelHeight();

    KeyframeChannel<Double> getChannelAnchorX();

    KeyframeChannel<Double> getChannelAnchorY();

    KeyframeChannel<Double> getChannelWindowX();

    KeyframeChannel<Double> getChannelWindowY();

    KeyframeChannel<Double> getChannelRotation();

    KeyframeChannel<Double> getChannelRotationX();

    KeyframeChannel<Double> getChannelRotationY();

    void ensureChannelsSeeded(float tick);

    void ensureUniformSeeded(float tick);

    /** Converts legacy placement before a user edit; ordinary overlays require no conversion. */
    default void prepareLayoutEdit()
    {}
}
