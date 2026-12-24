package mchorse.bbs_mod.modifiers.types.outlinegeometry;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineFace;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifierType;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlinePerCube;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** Picker presentation and inspector of {@link OutlineGeometryModifierType}. */
public class OutlineGeometryModifierClientDescriptor implements IModifierClientDescriptor
{
    public static final int MENU_COLOR = 0xe39b2f;

    @Override
    public Link getTypeId()
    {
        return OutlineGeometryModifierType.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(OutlineGeometryModifierType.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.BLOCK;
    }

    @Override
    public int getMenuAccentColor()
    {
        return MENU_COLOR;
    }

    @Override
    public IKey getIncompatibilityTooltip(ModifierCompatibility compatibility)
    {
        return null;
    }

    /** The label of the track of a color channel, inside the subgroup of its color: the channel, whichever color it is of. */
    private static IKey channelLabel(String channel)
    {
        switch (channel)
        {
            case "r":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR_R;
            case "g":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR_G;
            case "b":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR_B;
            default:
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR_A;
        }
    }

    @Override
    public IKey getAnimatableParamLabel(String paramId)
    {
        switch (paramId)
        {
            case "color_r":
                return channelLabel("r");
            case "color_g":
                return channelLabel("g");
            case "color_b":
                return channelLabel("b");
            case "color_a":
                return channelLabel("a");
            case "width":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_WIDTH_TRACK;
            case OutlinePerCube.PARAM:
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_PER_CUBE_TRACK;
            case "rainbow_speed":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW_SPEED;
            case "rainbow_scale":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW_SCALE;
            case "rainbow_gradient":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_RAINBOW_GRADIENT;
            case "rainbow_phase":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_RAINBOW_PHASE;
            case "deterministic":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_DETERMINISTIC;
            case "glow":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GLOW;
            case "glow_radius":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GLOW_RADIUS;
            case "texture_mix":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TEXTURE_MIX;
            case OutlineGeometryModifier.TEXTURE:
                return UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SHAPE_TEXTURE;
            default:
                break;
        }

        for (OutlineFace face : OutlineFace.values())
        {
            for (String channel : OutlineFace.CHANNELS)
            {
                if (face.paramId(channel).equals(paramId))
                {
                    return channelLabel(channel);
                }
            }
        }

        int stop = OutlineGeometryModifier.gradientStopOf(paramId);

        if (stop >= 0)
        {
            String part = paramId.substring(paramId.lastIndexOf('_') + 1);

            return part.equals("pos") ? UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_POSITION : channelLabel(part);
        }

        if (OutlineGeometryModifier.GRADIENT_SCALE.equals(paramId))
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_ROW.get("scale");
        }

        for (String id : OutlineGeometryModifier.RAINBOW_TRANSFORM)
        {
            if (id.equals(paramId))
            {
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_TRANSFORM.get(id.substring("rainbow_".length()));
            }
        }

        for (String id : OutlineGeometryModifier.GRADIENT_TRANSFORM)
        {
            if (id.equals(paramId))
            {
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_TRANSFORM.get(id.substring("gradient_".length()));
            }
        }

        return IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
    }

    @Override
    public IKey getDopeParamGroupLabel(String groupId)
    {
        if (OutlineGeometryModifierType.GROUP_COLOR.equals(groupId))
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR;
        }

        if (OutlineGeometryModifierType.GROUP_RAINBOW.equals(groupId))
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GROUP_RAINBOW;
        }

        if (OutlineGeometryModifierType.GROUP_GLOW.equals(groupId))
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GLOW_SECTION;
        }

        if (OutlineGeometryModifierType.GROUP_TEXTURE.equals(groupId))
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TEXTURE_SECTION;
        }

        for (OutlineFace face : OutlineFace.values())
        {
            if (OutlineGeometryModifierType.faceGroupId(face).equals(groupId))
            {
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_FACE.get(face.id);
            }
        }

        if (OutlineGeometryModifierType.GROUP_RAINBOW_TRANSFORM.equals(groupId))
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_RAINBOW_TRANSFORM_GROUP;
        }

        if (OutlineGeometryModifierType.GROUP_GRADIENT_TRANSFORM.equals(groupId))
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_TRANSFORM_GROUP;
        }

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            if (OutlineGeometryModifierType.gradientGroupId(stop).equals(groupId))
            {
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_COLOR.format(stop + 1);
            }
        }

        return IModifierClientDescriptor.super.getDopeParamGroupLabel(groupId);
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        if (!(modifier instanceof OutlineGeometryModifier))
        {
            return null;
        }

        return new UIOutlineGeometryModifierPanel();
    }
}
