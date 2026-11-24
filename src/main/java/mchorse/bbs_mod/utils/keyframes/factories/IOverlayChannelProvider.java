package mchorse.bbs_mod.utils.keyframes.factories;

import java.util.List;

/**
 * Opt-in Replay/Properties overlay channel contract.
 * Implemented by keyframe factories that expose additive float channels;
 * kept separate from {@link IKeyframeFactory} (create / interpolate / serialize).
 *
 * <p>Channel ids are stable {@link String}s (persisted on bindings / companions).
 * See {@link KeyframeOverlayChannels}.
 */
public interface IOverlayChannelProvider
{
    /**
     * When {@code true}, Replay may bind values of this provider.
     * Default {@code true} — only overlay-capable factories implement this type.
     */
    public default boolean supportsKeyframeOverlay()
    {
        return true;
    }

    /**
     * Ordered overlay channel ids for {@code value} (may be {@code null}/empty).
     * Empty list while still supporting overlay is valid (e.g. empty shape-keys map).
     */
    public List<String> listOverlayChannels(Object value);

    /**
     * Channel ids turned ON when creating a new Replay binding.
     */
    public default List<String> defaultOverlayChannels(Object value)
    {
        return this.listOverlayChannels(value);
    }

    /**
     * Read a channel as float for additive overlays. Unknown ids → {@code 0}.
     */
    public default float readOverlayChannel(Object value, String channelId)
    {
        return 0F;
    }

    /**
     * Write a channel absolute float; returns the value to store (often a copy).
     * Unknown ids → return {@code value} unchanged.
     */
    public default Object writeOverlayChannel(Object value, String channelId, float channelValue)
    {
        return value;
    }

    /**
     * Cast helper when a factory may or may not expose overlays.
     */
    public static IOverlayChannelProvider of(IKeyframeFactory<?> factory)
    {
        return factory instanceof IOverlayChannelProvider provider ? provider : null;
    }
}
