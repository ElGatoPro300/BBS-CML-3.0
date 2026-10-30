package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;

import java.util.ArrayList;
import java.util.List;

/**
 * The variables an Overlay Pose exposes: the intensity and the switch, and a family of per-bone values
 * ({@code limb.<bone>.<channel>}) that a rule may write on top of what the track of that bone gives. Localization keys live
 * under {@code bbs.ui.forms.editors.modifiers.var.overlay_pose.*}; the name of a channel is the one the Overlay Transform uses.
 */
public final class OverlayPoseVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.overlay_pose.";

    /** The one description the intensity and the switch share. */
    public static final String DESCRIPTION = PREFIX + "param.description";

    public static final ExposedVariable ENVELOPE = ExposedVariable.instance(
        "envelope", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.modifiers.envelope", DESCRIPTION
    );
    public static final ExposedVariable ENABLED = ExposedVariable.instance(
        "enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.enabled", DESCRIPTION
    );

    /** The channels of a bone a rule can change: translation, rotation (degrees) and scale (1 changes nothing). */
    public static final List<String> BONE_CHANNELS = boneChannels();

    public static final ExposedVariableFamily LIMB = new ExposedVariableFamily(
        "limb", boneParams(), PREFIX + "limb.title", PREFIX + "limb.name", PREFIX + "limb.description"
    );

    public static final List<ExposedVariable> ALL = List.of(ENVELOPE, ENABLED);

    private OverlayPoseVariables()
    {
    }

    private static List<String> boneChannels()
    {
        List<String> ids = new ArrayList<>();

        ids.addAll(OverlayTransformChannels.TRANSLATE);
        ids.addAll(OverlayTransformChannels.ROTATE);
        ids.addAll(OverlayTransformChannels.SCALE);

        return List.copyOf(ids);
    }

    private static List<ExposedVariable> boneParams()
    {
        List<ExposedVariable> params = new ArrayList<>();

        for (String id : boneChannels())
        {
            params.add(ExposedVariable.instance(
                id, ValueType.FLOAT, OverlayTransformChannels.defaultOf(id), OverlayTransformVariables.channelNameKey(id), PREFIX + "limb.description"
            ));
        }

        return params;
    }
}
