package mchorse.bbs_mod.modifiers.ui.limb;

import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;

import java.util.function.Consumer;

/**
 * Limb target picker: the read-only form tree on the left half, the bone list of
 * the selected form on the right half.
 */
public class UIModifierLimbSelector extends UIElement
{
    private static final int GAP = 2;

    public final UIFormTreeSelector tree;

    /**
     * @param bones  bone list shared with the owning panel (right half)
     * @param height total height in pixels
     * @param onNode called when the user picks another form in the tree
     */
    public UIModifierLimbSelector(UIBoneTreeList bones, int height, Consumer<UIFormTreeSelector.Node> onNode)
    {
        this.tree = new UIFormTreeSelector(onNode);

        this.tree.relative(this).xy(0, 0).w(0.5F, -GAP / 2).h(1F);
        bones.relative(this).x(0.5F, GAP / 2).y(0).w(0.5F, -GAP / 2).h(1F);

        this.h(height);
        this.add(this.tree, bones);
    }
}
