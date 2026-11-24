package mchorse.bbs_mod.utils.keyframes.factories;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Lightweight consistency checks for {@link IOverlayChannelProvider}.
 * Not on the playback hot path — call from registration / debug setup.
 */
public final class KeyframeOverlayContract
{
    private KeyframeOverlayContract()
    {
    }

    /**
     * Asserts defaults are a subset of listed channels, with one allowed
     * exception: empty list + default {@link KeyframeOverlayChannels#SCALAR}
     * (empty shape-keys map before keys exist).
     *
     * @throws IllegalStateException when the provider violates the contract
     */
    public static void assertConsistent(IOverlayChannelProvider provider, Object sample)
    {
        if (provider == null || !provider.supportsKeyframeOverlay())
        {
            return;
        }

        List<String> listed = provider.listOverlayChannels(sample);
        List<String> defaults = provider.defaultOverlayChannels(sample);

        if (listed == null)
        {
            listed = List.of();
        }

        if (defaults == null)
        {
            defaults = List.of();
        }

        if (listed.isEmpty()
            && defaults.size() == 1
            && KeyframeOverlayChannels.SCALAR.equals(defaults.get(0)))
        {
            return;
        }

        Set<String> allowed = new HashSet<>(listed);

        for (String channelId : defaults)
        {
            if (channelId == null || channelId.isEmpty())
            {
                continue;
            }

            if (!allowed.contains(channelId))
            {
                throw new IllegalStateException(
                    provider.getClass().getSimpleName()
                        + ": defaultOverlayChannels contains '"
                        + channelId
                        + "' not in listOverlayChannels"
                );
            }
        }
    }
}
