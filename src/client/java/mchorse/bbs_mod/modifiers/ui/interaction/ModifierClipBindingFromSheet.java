package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.modifiers.model.ModifierClipBindingEligibility;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.factories.IOverlayChannelProvider;

/**
 * Infers a {@link ModifierReplayBindingKind#CLIP_NUMERIC_TRACK} binding from an
 * embedded clip keyframe sheet. Scalar MVP only — see
 * {@link ModifierClipBindingEligibility}.
 */
public final class ModifierClipBindingFromSheet
{
    private ModifierClipBindingFromSheet()
    {
    }

    public static boolean isEligible(UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.channel == null || sheet.isBoneTrack)
        {
            return false;
        }

        return ModifierClipBindingEligibility.isNumericOverlayChannel(sheet.channel);
    }

    public static ModifierReplayBinding create(UIKeyframeSheet sheet, String clipId)
    {
        if (!isEligible(sheet) || clipId == null || clipId.isEmpty())
        {
            return null;
        }

        IOverlayChannelProvider provider = IOverlayChannelProvider.of(sheet.channel.getFactory());
        /* Runtime matches KeyframeChannel.getId(); HUD UI sheets use prefixed sheet.id. */
        String trackId = sheet.channel.getId();
        ModifierReplayBinding binding = ModifierReplayBindingFromSheet.numeric(
            ModifierReplayBindingKind.CLIP_NUMERIC_TRACK, trackId == null ? "" : trackId, "clip", provider, sheet
        );

        binding.clipId.set(clipId);

        return binding;
    }

}
