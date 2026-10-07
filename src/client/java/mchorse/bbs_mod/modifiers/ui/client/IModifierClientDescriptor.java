package mchorse.bbs_mod.modifiers.ui.client;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.utils.icons.Icon;

/**
 * Client-only presentation for a modifier type (picker rows, future panels).
 */
public interface IModifierClientDescriptor
{
    public Link getTypeId();

    public IKey getDisplayName();

    public Icon getIcon();

    public int getMenuAccentColor();

    /**
     * Hover hint when the type is incompatible. Null → generic incompatible key.
     */
    public IKey getIncompatibilityTooltip(ModifierCompatibility compatibility);

    /**
     * Inspector for one stack instance. Null if this type has no editor yet.
     */
    public UIModifierPanel createEditorPanel(Modifier modifier);
}
