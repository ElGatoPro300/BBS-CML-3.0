package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;

/**
 * Foldable groups for the inspector of a modifier: a titled, transparent
 * {@link UISection} (no fill, so the surface behind shows through) whose
 * open / closed state is remembered per id.
 */
public final class UIModifierSections
{
    private UIModifierSections()
    {
    }

    /**
     * @param id       stable id of the group, like {@code trail.copies}
     * @param expanded whether it starts open (a saved choice wins)
     */
    public static UISection section(String id, IKey title, boolean expanded, UIElement... rows)
    {
        UISection section = new UISection(title, rows).plain().stateId("modifier." + id);

        return section.fallbackExpanded(expanded);
    }
}
