package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.HashSet;
import java.util.Set;

/**
 * Infers a Replay binding from a film replay {@link UIKeyframeSheet}.
 * Returns {@code null} when the sheet cannot host a Shake overlay.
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

        IKeyframeFactory factory = sheet.channel.getFactory();

        return factory == KeyframeFactories.POSE || isOverlayableNumeric(factory);
    }

    public static ModifierReplayBinding create(UIKeyframeSheet sheet)
    {
        if (!isEligible(sheet))
        {
            return null;
        }

        IKeyframeFactory factory = sheet.channel.getFactory();

        if (sheet.isBoneTrack)
        {
            return poseBoneBinding(sheet);
        }

        if (factory == KeyframeFactories.POSE)
        {
            return poseTrackBinding(sheet.id);
        }

        ModifierReplayBinding binding = new ModifierReplayBinding();

        binding.setKind(ModifierReplayBindingKind.NUMERIC_TRACK);
        binding.targetPath.set(sheet.id == null ? "" : sheet.id);
        binding.timelineFamily.set(guessFamily(sheet));
        binding.channels.set(Set.of("*"));

        return binding;
    }

    private static ModifierReplayBinding poseTrackBinding(String posePath)
    {
        ModifierReplayBinding binding = new ModifierReplayBinding();

        binding.setKind(ModifierReplayBindingKind.POSE_TRACK);
        binding.targetPath.set(posePath == null || posePath.isEmpty() ? "pose" : posePath);
        binding.timelineFamily.set("model");
        binding.channels.set(new HashSet<>(ModifierTransformComponent.SHAKE_DEFAULT_IDS));

        return binding;
    }

    private static ModifierReplayBinding poseBoneBinding(UIKeyframeSheet sheet)
    {
        String bone = boneNameFromSheetId(sheet.id);

        if (bone.isEmpty())
        {
            return null;
        }

        ModifierReplayBinding binding = poseTrackBinding("pose");

        binding.bones.set(Set.of(bone));

        return binding;
    }

    private static boolean isOverlayableNumeric(IKeyframeFactory factory)
    {
        return factory == KeyframeFactories.FLOAT
            || factory == KeyframeFactories.DOUBLE
            || factory == KeyframeFactories.INTEGER
            || factory == KeyframeFactories.LONG
            || factory == KeyframeFactories.BOOLEAN
            || factory == KeyframeFactories.SHAPE_KEYS;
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
