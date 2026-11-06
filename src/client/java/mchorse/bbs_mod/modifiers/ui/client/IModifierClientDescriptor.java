package mchorse.bbs_mod.modifiers.ui.client;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;

/**
 * Client-only presentation for a modifier type (picker rows, future panels).
 */
public interface IModifierClientDescriptor
{
    public Link getTypeId();

    public IKey getDisplayName();

    public Icon getIcon();

    /**
     * Short summary (two or three lines) of what the type does, shown when the name of a modifier is hovered. Null for no
     * hint. Default: {@code bbs.ui.forms.editors.modifiers.type_descriptions.<typeId>}.
     */
    public default IKey getDescription()
    {
        return UIKeys.C_MODIFIER_DESCRIPTION.get(this.getTypeId());
    }

    public int getMenuAccentColor();

    /**
     * Hover hint when the type is incompatible. Null → generic incompatible key.
     */
    public IKey getIncompatibilityTooltip(ModifierCompatibility compatibility);

    /**
     * Inspector for one stack instance. Null if this type has no editor yet.
     */
    public UIModifierPanel createEditorPanel(Modifier modifier);

    /**
     * Label for an animatable param id from
     * {@link mchorse.bbs_mod.modifiers.registry.IModifierType#getAnimatableParams()}.
     * Default: {@code bbs.ui.forms.editors.modifiers.<paramId>}.
     */
    public default IKey getAnimatableParamLabel(String paramId)
    {
        return L10n.lang("bbs.ui.forms.editors.modifiers." + paramId);
    }

    /**
     * Title of a subgroup of tracks declared by
     * {@link mchorse.bbs_mod.modifiers.registry.IModifierType#getDopeParamGroups()}.
     * Default: {@code bbs.ui.forms.editors.modifiers.group.<groupId>}.
     */
    public default IKey getDopeParamGroupLabel(String groupId)
    {
        return L10n.lang("bbs.ui.forms.editors.modifiers.group." + groupId);
    }
}
