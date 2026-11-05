package mchorse.bbs_mod.modifiers.ui.limb;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Limb target picker: the read-only form tree on the left half, the bone list of the selected form on the right half,
 * an eye above the list that shows the bones the form hides, and below both a row of four icons that check or uncheck
 * every bone or the ones with geometry (a BOBJ model: with weights). The widget measures itself, so the rows above and
 * below the tree never leave a gap.
 */
public class UIModifierLimbSelector extends UIElement
{
    /** What the buttons of the widget do; the panel that owns the targets implements it. */
    public interface Actions
    {
        /** @param shown whether the bones that the form hides are listed now */
        void hiddenBones(boolean shown);

        void selectAll();

        void deselectAll();

        void selectGeometry();

        void deselectGeometry();
    }

    private static final int GAP = 2;
    private static final int HEADER = 18;
    private static final int FOOTER = 20;
    private static final int ICON = 18;

    public final UIFormTreeSelector tree;
    public final UIIcon hidden;

    private final List<UIIcon> geometryButtons = new ArrayList<>();
    private boolean showingHidden;

    /**
     * @param bones  bone list shared with the owning panel (right half)
     * @param height height in pixels of the tree and the list
     * @param onNode called when the user picks another form in the tree
     */
    public UIModifierLimbSelector(UIBoneTreeList bones, int height, Consumer<UIFormTreeSelector.Node> onNode, Actions actions)
    {
        this.tree = new UIFormTreeSelector(onNode);

        this.hidden = new UIIcon(() -> this.showingHidden ? Icons.VISIBLE : Icons.INVISIBLE, (b) ->
        {
            this.showingHidden = !this.showingHidden;
            b.tooltip(this.showingHidden ? UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_HIDE_HIDDEN : UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SHOW_HIDDEN);
            actions.hiddenBones(this.showingHidden);
        });
        this.hidden.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SHOW_HIDDEN);
        this.hidden.relative(this).x(1F, -ICON).y(0).wh(ICON, ICON);

        this.tree.relative(this).xy(0, HEADER).w(0.5F, -GAP / 2).h(height);
        bones.relative(this).x(0.5F, GAP / 2).y(HEADER).w(0.5F, -GAP / 2).h(height);

        this.h(HEADER + height + FOOTER);
        this.add(this.hidden, this.tree, bones);

        this.footer(0, Icons.CHECKMARK, UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SELECT_ALL, 0xFFFFFFFF, actions::selectAll, height);
        this.footer(1, Icons.CLOSE, UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_DESELECT_ALL, 0xFFFFFFFF, actions::deselectAll, height);
        this.footer(2, Icons.GEOMETRY_EDITOR, UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SELECT_GEOMETRY, 0xFFFFFFFF, actions::selectGeometry, height);
        this.footer(3, Icons.GEOMETRY_EDITOR, UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_DESELECT_GEOMETRY, 0xFFFF8A80, actions::deselectGeometry, height);
    }

    /** One of the four icons of the row below: they share the width of the widget in equal parts. */
    private void footer(int index, Icon icon, IKey tooltip, int color, Runnable action, int height)
    {
        UIIcon button = new UIIcon(icon, (b) -> action.run());

        button.iconColor = color;
        button.tooltip(tooltip);
        button.relative(this).x((2 * index + 1) / 8F, -ICON / 2).y(HEADER + height + (FOOTER - ICON) / 2).wh(ICON, ICON);
        this.add(button);

        if (index >= 2)
        {
            this.geometryButtons.add(button);
        }
    }

    /**
     * Whether the list holds bones. Without them (the list only has the base transform of each form) there is no geometry
     * to pick, so the two geometry icons go away. The eye only stays for a form that hides some of its bones (a model form
     * with disabled bones): a mob form or a model without hidden bones has nothing for it to show.
     */
    public void setBonesListed(boolean listed, boolean hidesBones)
    {
        this.hidden.setVisible(listed && hidesBones);

        for (UIIcon button : this.geometryButtons)
        {
            button.setVisible(listed);
        }
    }

    public boolean isShowingHidden()
    {
        return this.showingHidden;
    }

    /** Puts the eye in a state without running the action (a panel that takes the state of the one it replaces). */
    public void setShowingHidden(boolean showing)
    {
        this.showingHidden = showing;
        this.hidden.tooltip(showing ? UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_HIDE_HIDDEN : UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SHOW_HIDDEN);
    }
}
