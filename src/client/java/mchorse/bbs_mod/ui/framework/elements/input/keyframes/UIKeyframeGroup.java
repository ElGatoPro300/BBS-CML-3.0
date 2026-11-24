package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.utils.icons.Icon;

import java.util.ArrayList;
import java.util.List;

public class UIKeyframeGroup extends UIKeyframeElement
{
    public List<UIKeyframeElement> children = new ArrayList<>();
    public boolean collapsed = true;
    /** Draw tree guide lines (as in the bone trees) in front of this group's direct children. */
    public boolean hierarchyGuides;
    /**
     * Optional channel drawn on this group's header row (not listed in
     * {@link #children}). Used by modifiers expanded package tracks.
     */
    public UIKeyframeSheet packageSheet;
    /** Optional icon drawn on the header row, left of the fold arrow (the folder icon of a group of tracks). */
    public Icon icon;
    /** Optional second icon, left of {@link #icon} (for example the padlock of a locked group). */
    public Icon badge;

    public UIKeyframeGroup(IKey title)
    {
        super(title, 0);
    }

    public List<UIKeyframeElement> getVisibleChildren()
    {
        return this.collapsed ? List.of() : this.children;
    }

    public void add(UIKeyframeElement element)
    {
        this.children.add(element);
    }
}
