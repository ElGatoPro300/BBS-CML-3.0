package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.forms.FormPropertyPaths;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.IOverlayChannelProvider;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Infers a Replay binding from a film replay {@link UIKeyframeSheet}.
 * Returns {@code null} when the sheet's factory does not support overlays.
 */
public final class ModifierReplayBindingFromSheet
{
    private ModifierReplayBindingFromSheet()
    {
    }

    public static boolean isEligible(UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.channel == null)
        {
            return false;
        }

        if (sheet.isBoneTrack)
        {
            return !boneNameFromSheetId(sheet.id).isEmpty();
        }

        IOverlayChannelProvider provider = IOverlayChannelProvider.of(sheet.channel.getFactory());

        return provider != null && provider.supportsKeyframeOverlay();
    }

    public static ModifierReplayBinding create(UIKeyframeSheet sheet)
    {
        return create(sheet, null, "");
    }

    /**
     * @param form      form the sheet ids are relative to; form-property paths are
     *                  stored with persistent body-part ids (entity channels such
     *                  as {@code x} are kept as is)
     * @param ownerPath persistent-id path from {@code form} to the modifier's
     *                  owner: the stored path is relative to the owner, and a
     *                  sheet outside it (including entity channels) is rejected
     * @return {@code null} when the sheet cannot be bound
     */
    public static ModifierReplayBinding create(UIKeyframeSheet sheet, Form form, String ownerPath)
    {
        if (!isEligible(sheet))
        {
            return null;
        }

        IOverlayChannelProvider provider = IOverlayChannelProvider.of(sheet.channel.getFactory());

        if (sheet.isBoneTrack)
        {
            return poseBoneBinding(sheet, form, ownerPath);
        }

        if (provider == KeyframeFactories.POSE)
        {
            String posePath = ownerRelative(form, ownerPath, sheet.id);

            return posePath == null ? null : poseTrackBinding(posePath, provider);
        }

        String path = ownerRelative(form, ownerPath, sheet.id);

        return path == null ? null : numeric(ModifierReplayBindingKind.NUMERIC_TRACK, path, guessFamily(sheet), provider, sheet);
    }

    /**
     * A numeric binding of {@code kind} to the track at {@code path}, with the overlay channels the provider offers for the first
     * value of the sheet (the scalar channel when it offers none). Shared with {@link ModifierClipBindingFromSheet}.
     */
    static ModifierReplayBinding numeric(ModifierReplayBindingKind kind, String path, String family, IOverlayChannelProvider provider, UIKeyframeSheet sheet)
    {
        ModifierReplayBinding binding = new ModifierReplayBinding();

        binding.setKind(kind);
        binding.targetPath.set(path);
        binding.timelineFamily.set(family);
        binding.channels.set(new HashSet<>(provider.defaultOverlayChannels(sampleValue(sheet))));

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

    private static ModifierReplayBinding poseTrackBinding(String posePath, IOverlayChannelProvider provider)
    {
        ModifierReplayBinding binding = new ModifierReplayBinding();
        List<String> defaults = provider == null
            ? KeyframeOverlayChannels.POSE_TRANSFORM_DEFAULT_IDS
            : provider.defaultOverlayChannels(null);

        binding.setKind(ModifierReplayBindingKind.POSE_TRACK);
        binding.targetPath.set(posePath == null || posePath.isEmpty() ? "pose" : posePath);
        binding.timelineFamily.set("model");
        binding.channels.set(new HashSet<>(defaults));

        return binding;
    }

    /**
     * Stable path of {@code sheetId} relative to the owner, or {@code null} when
     * the sheet is outside the owner's subtree.
     */
    private static String ownerRelative(Form form, String ownerPath, String sheetId)
    {
        String stable = sheetId == null ? "" : FormPropertyPaths.toStable(form, sheetId);

        if (ownerPath == null || ownerPath.isEmpty())
        {
            return stable;
        }

        return stable.startsWith(ownerPath) ? stable.substring(ownerPath.length()) : null;
    }

    private static ModifierReplayBinding poseBoneBinding(UIKeyframeSheet sheet, Form form, String ownerPath)
    {
        String bone = boneNameFromSheetId(sheet.id);

        if (bone.isEmpty())
        {
            return null;
        }

        /* A bone sheet id is "<pose path>/<bone>"; a bare bone name means the root pose. */
        int slash = sheet.id.lastIndexOf('/');
        String posePath = ownerRelative(form, ownerPath, slash == -1 ? "pose" : sheet.id.substring(0, slash));

        if (posePath == null)
        {
            return null;
        }

        ModifierReplayBinding binding = poseTrackBinding(posePath, KeyframeFactories.POSE);

        binding.bones.set(Set.of(bone));

        return binding;
    }

    private static String guessFamily(UIKeyframeSheet sheet)
    {
        if (sheet.property != null)
        {
            return "props";
        }

        return "player";
    }

    /**
     * Bone sheet ids are typically {@code …/pose/&lt;bone&gt;} or a bare bone
     * name via {@code PerLimbService.toPoseBoneKey}.
     */
    static String boneNameFromSheetId(String sheetId)
    {
        if (sheetId == null || sheetId.isEmpty())
        {
            return "";
        }

        int slash = sheetId.lastIndexOf('/');

        return slash == -1 ? sheetId : sheetId.substring(slash + 1);
    }
}
