package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;

import java.util.function.Function;

/** Picker presentation and inspector of one of the colour modifier types. */
public class ColorModifierClientDescriptor implements IModifierClientDescriptor
{
    private static final String VARIABLE_PREFIX = "bbs.ui.forms.editors.modifiers.var.color.";

    private final Link typeId;
    private final Icon icon;
    private final int color;
    private final Function<Modifier, UIModifierPanel> panel;

    /**
     * @param panel makes the inspector of a modifier, or returns {@code null} for a type that has none yet
     */
    public ColorModifierClientDescriptor(Link typeId, Icon icon, int color, Function<Modifier, UIModifierPanel> panel)
    {
        this.typeId = typeId;
        this.icon = icon;
        this.color = color;
        this.panel = panel;
    }

    @Override
    public Link getTypeId()
    {
        return this.typeId;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(this.typeId);
    }

    @Override
    public Icon getIcon()
    {
        return this.icon;
    }

    @Override
    public int getMenuAccentColor()
    {
        return this.color;
    }

    @Override
    public IKey getIncompatibilityTooltip(ModifierCompatibility compatibility)
    {
        return null;
    }

    @Override
    public IKey getAnimatableParamLabel(String paramId)
    {
        /* "enabled" keeps the shared label; every other parameter is named like its variable */
        if (paramId.equals(ColorMaskModifier.TEXTURE))
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SHAPE_TEXTURE;
        }

        if (paramId.equals(ColorMaskModifier.REPLAY))
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SPACE_REPLAY;
        }

        return paramId.equals("enabled")
            ? IModifierClientDescriptor.super.getAnimatableParamLabel(paramId)
            : L10n.lang(VARIABLE_PREFIX + paramId);
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return this.panel.apply(modifier);
    }
}
