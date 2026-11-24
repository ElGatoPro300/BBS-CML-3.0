package mchorse.bbs_mod.modifiers.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.Collection;

/**
 * Shared display labels for Replay binding channel ids (inspector toggles).
 * Persisted id {@code *} stays {@link KeyframeOverlayChannels#SCALAR}; UI shows
 * Apply (scalar membership) or All (wildcard over named sub-channels).
 */
public final class ModifierReplayBindingLabels
{
    private ModifierReplayBindingLabels()
    {
    }

    public static IKey channelDisplayLabel(String channelId, Collection<String> options)
    {
        if (!KeyframeOverlayChannels.SCALAR.equals(channelId))
        {
            return IKey.constant(channelId == null ? "" : channelId);
        }

        boolean multiNamed = false;

        if (options != null)
        {
            for (String option : options)
            {
                if (option != null && !option.isEmpty() && !KeyframeOverlayChannels.SCALAR.equals(option))
                {
                    multiNamed = true;

                    break;
                }
            }
        }

        return multiNamed
            ? UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CHANNEL_ALL
            : UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CHANNEL_APPLY;
    }
}
