package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.IOverlayChannelProvider;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.HashSet;
import java.util.Set;

/**
 * Infers a {@link ModifierReplayBindingKind#CLIP_NUMERIC_TRACK} binding from an
 * embedded clip keyframe sheet. Pose / bone sheets are not eligible (MVP).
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

        IOverlayChannelProvider provider = IOverlayChannelProvider.of(sheet.channel.getFactory());

        if (provider == null || !provider.supportsKeyframeOverlay())
        {
            return false;
        }

        return provider != KeyframeFactories.POSE;
    }

    public static ModifierReplayBinding create(UIKeyframeSheet sheet, String clipId)
    {
        if (!isEligible(sheet) || clipId == null || clipId.isEmpty())
        {
            return null;
        }

        IOverlayChannelProvider provider = IOverlayChannelProvider.of(sheet.channel.getFactory());
        ModifierReplayBinding binding = new ModifierReplayBinding();
        Object sample = sampleValue(sheet);

        binding.setKind(ModifierReplayBindingKind.CLIP_NUMERIC_TRACK);
        binding.clipId.set(clipId);
        /* Runtime matches KeyframeChannel.getId(); HUD UI sheets use prefixed sheet.id. */
        String trackId = sheet.channel.getId();

        binding.targetPath.set(trackId == null ? "" : trackId);
        binding.timelineFamily.set("clip");
        binding.channels.set(new HashSet<>(provider.defaultOverlayChannels(sample)));

        if (binding.channels.get().isEmpty())
        {
            binding.channels.set(Set.of(KeyframeOverlayChannels.SCALAR));
        }

        return binding;
    }

    private static Object sampleValue(UIKeyframeSheet sheet)
    {
        if (sheet.channel == null)
        {
            return null;
        }

        if (sheet.channel.isEmpty())
        {
            return sheet.channel.getFactory().createEmpty();
        }

        Keyframe<?> keyframe = sheet.channel.get(0);

        return keyframe == null
            ? sheet.channel.getFactory().createEmpty()
            : keyframe.getValue();
    }
}
