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
    /** Optional button of the header row, left of the fold arrow; a left click on it runs {@link #action}. */
    public Icon actionIcon;
    public IKey actionTooltip;
    public Runnable action;
    /** Optional text drawn across the tracks of the header row while the group has nothing in it. */
    public IKey emptyHint;
    /** Optional control drawn across the tracks of the header row: arrows through the entries of the group, and an option. */
    public UIKeyframeGroupPager pager;

    public UIKeyframeGroup(IKey title)
    {
        super(title, 0);
    }

    public List<UIKeyframeElement> getVisibleChildren()
    {
        return this.collapsed ? List.of() : this.children;
    }

    /** A group that says what to do while it is empty has nothing to fold then. */
    public boolean showsFold()
    {
        return this.emptyHint == null || !this.children.isEmpty();
    }

    /** How far from the right end of the label column the button starts. */
    public int getActionOffset()
    {
        return this.showsFold() ? 34 : 16;
    }

    public void add(UIKeyframeElement element)
    {
        this.children.add(element);
    }

    /** Unfolds the groups that an element is in. */
    public boolean unfoldTo(UIKeyframeElement element)
    {
        for (UIKeyframeElement child : this.children)
        {
            if (child == element || child instanceof UIKeyframeGroup group && group.unfoldTo(element))
            {
                this.collapsed = false;

                return true;
            }
        }

        return false;
    }
}
