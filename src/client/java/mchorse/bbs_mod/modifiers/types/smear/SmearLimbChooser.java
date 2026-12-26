package mchorse.bbs_mod.modifiers.types.smear;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.ui.limb.UIFormTreeSelector;
import mchorse.bbs_mod.modifiers.ui.limb.UIModifierLimbSelector;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierLimbTreeFiller;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

/** The bones of a form and of its body parts, to mark some of them in a window. */
final class SmearLimbChooser
{
    private static final int BONE_ROWS = 9;

    final UIModifierLimbSelector selector;

    private final Form form;
    private final UIBoneTreeList bones;
    private final Runnable callback;
    /** Sorted, so the same bones always make the same variables in the same order. */
    private final Set<String> limbs = new TreeSet<>();
    private boolean showHidden;
    private boolean filling;

    /** @param callback runs when other bones may be marked, and not before {@link #open} */
    SmearLimbChooser(Form form, Collection<String> limbs, Runnable callback)
    {
        this.form = form;
        this.callback = callback;
        this.limbs.addAll(limbs);
        this.bones = new UIBoneTreeList(this::pick);
        this.bones.checks();
        this.bones.background();
        this.selector = new UIModifierLimbSelector(this.bones, UIStringList.DEFAULT_HEIGHT * BONE_ROWS, (node) -> this.fill(node), this.createActions());
    }

    /** Lists the bones, once the window is there. */
    void open()
    {
        this.selector.tree.setForm(this.form, "");
        this.fill(this.selector.tree.getSelected());
    }

    /** @return the target ids of the ones that are marked */
    Set<String> limbs()
    {
        return this.limbs;
    }

    private UIModifierLimbSelector.Actions createActions()
    {
        return new UIModifierLimbSelector.Actions()
        {
            @Override
            public void hiddenBones(boolean shown)
            {
                SmearLimbChooser.this.showHidden = shown;
                SmearLimbChooser.this.fill(SmearLimbChooser.this.selector.tree.getSelected());
            }

            @Override
            public void selectAll()
            {
                SmearLimbChooser.this.mark((bone) -> true, true);
            }

            @Override
            public void deselectAll()
            {
                SmearLimbChooser.this.mark((bone) -> true, false);
            }

            @Override
            public void selectGeometry()
            {
                SmearLimbChooser.this.mark(SmearLimbChooser.this::hasGeometry, true);
            }

            @Override
            public void deselectGeometry()
            {
                SmearLimbChooser.this.mark(SmearLimbChooser.this::hasGeometry, false);
            }
        };
    }

    private boolean hasGeometry(String target)
    {
        UIFormTreeSelector.Node node = this.selector.tree.getSelected();

        return node != null && ModifierLimbTreeFiller.hasGeometry(node.form(), target.substring(node.prefix().length()));
    }

    /** Marks the bones that are listed, or takes their mark off. */
    private void mark(Predicate<String> which, boolean marked)
    {
        UIFormTreeSelector.Node node = this.selector.tree.getSelected();
        String bone = node == null ? "" : node.prefix() + LimbTarget.LIMB_SEGMENT + "/";

        for (String target : ModifierLimbTreeFiller.visibleTargetIds(this.bones))
        {
            if (node != null && target.startsWith(bone) && !this.bones.isOrphan(target) && which.test(target))
            {
                if (marked)
                {
                    this.limbs.add(target);
                }
                else
                {
                    this.limbs.remove(target);
                }
            }
        }

        this.fill(node);
    }

    private void pick(List<String> selected)
    {
        if (this.filling)
        {
            return;
        }

        this.limbs.removeAll(ModifierLimbTreeFiller.visibleTargetIds(this.bones));
        this.limbs.addAll(selected);
        this.callback.run();
    }

    private void fill(UIFormTreeSelector.Node node)
    {
        double scroll = this.bones.scroll.getScroll();
        ModelInstance model = node == null ? null : ModifierLimbTreeFiller.modelOf(node.form());

        this.filling = true;
        this.selector.setBonesListed(true, model != null && !model.getEffectiveDisabledBones().isEmpty());
        ModifierLimbTreeFiller.fillNode(
            this.bones, node == null ? null : node.form(), node == null ? "" : node.prefix(), this.limbs, ModifierLimbTreeFiller.resolveTree(this.form), this.showHidden
        );
        this.bones.scroll.setScroll(scroll);
        this.filling = false;
        this.callback.run();
    }
}
