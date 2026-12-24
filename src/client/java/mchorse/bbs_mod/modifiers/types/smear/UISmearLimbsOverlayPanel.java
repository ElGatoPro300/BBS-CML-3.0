package mchorse.bbs_mod.modifiers.types.smear;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.smear.SmearModifier;
import mchorse.bbs_mod.modifiers.smear.SmearVariables;
import mchorse.bbs_mod.modifiers.types.motion.MotionLabels;
import mchorse.bbs_mod.modifiers.types.variables.LimbRulesEdit;
import mchorse.bbs_mod.modifiers.ui.limb.UIFormTreeSelector;
import mchorse.bbs_mod.modifiers.ui.limb.UIModifierLimbSelector;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierLimbTreeFiller;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** The window of {@link SmearLimbsMenu}: which bones, which of their values, and whether they share them. */
final class UISmearLimbsOverlayPanel extends UIOverlayPanel
{
    private static final int BONE_ROWS = 9;
    private static final int MARGIN = 6;
    private static final int FOOTER = 32;

    private final Form form;
    private final UIBoneTreeList bones;
    private final UIModifierLimbSelector selector;
    private final UIText nested = new UIText().text(SmearLabels.own("by_limb_nested")).color(Colors.ORANGE, true);
    private final UIToggle separate;
    private final UIToggle together;
    private final Map<String, UIToggle> params = new LinkedHashMap<>();
    private final UIButton confirm;
    private final UIScrollView rows;
    private final Consumer<Choice> callback;

    /** Sorted, so the same bones always make the same variables in the same order. */
    private final Set<String> limbs = new TreeSet<>();
    private boolean showHidden;
    private boolean filling;

    /** @param together whether the bones that are new share one variable for each value */
    record Choice(List<String> limbs, List<String> params, boolean together, boolean separate)
    {}

    UISmearLimbsOverlayPanel(Form form, SmearModifier smear, LimbRulesEdit edit, Consumer<Choice> callback)
    {
        super(SmearLabels.own("by_limb_title"));

        this.form = form;
        this.callback = callback;
        this.limbs.addAll(edit.limbs());
        this.bones = new UIBoneTreeList(this::pick);
        this.bones.checks();
        this.bones.background();
        this.selector = new UIModifierLimbSelector(this.bones, UIStringList.DEFAULT_HEIGHT * BONE_ROWS, (node) -> this.fill(node), this.createActions());
        this.separate = new UIToggle(MotionLabels.own("separate_bones"), smear.separateBones.get(), (b) -> this.sync());
        this.separate.tooltip(MotionLabels.tip("separate_bones"));
        this.together = new UIToggle(SmearLabels.own("by_limb_together"), false, null);
        this.together.tooltip(SmearLabels.tip("by_limb_together"));
        this.confirm = new UIButton(UIKeys.GENERAL_OK, (b) -> this.confirm());

        Set<String> own = edit.params();

        this.rows = UI.scrollView(5, MARGIN, new UIText().text(SmearLabels.own("by_limb_intro")), this.selector, this.nested, this.separate, UI.label(SmearLabels.own("by_limb_animate")));

        for (ExposedVariable variable : SmearVariables.LIMB.params())
        {
            UIToggle toggle = new UIToggle(L10n.lang(variable.nameKey()), own.isEmpty() ? variable.id().equals("amount") : own.contains(variable.id()), null);

            toggle.tooltip(L10n.lang(variable.descriptionKey()));
            this.params.put(variable.id(), toggle);
            this.rows.add(toggle);
        }

        this.rows.add(this.together);
        this.rows.relative(this.content).w(1F).h(1F, -FOOTER);
        this.confirm.relative(this.content).x(0.5F).y(1F, -MARGIN).w(100).anchor(0.5F, 1F);
        this.content.add(this.rows, this.confirm);
        this.selector.tree.setForm(form, "");
        this.fill(this.selector.tree.getSelected());
    }

    private UIModifierLimbSelector.Actions createActions()
    {
        return new UIModifierLimbSelector.Actions()
        {
            @Override
            public void hiddenBones(boolean shown)
            {
                UISmearLimbsOverlayPanel.this.showHidden = shown;
                UISmearLimbsOverlayPanel.this.fill(UISmearLimbsOverlayPanel.this.selector.tree.getSelected());
            }

            @Override
            public void selectAll()
            {
                UISmearLimbsOverlayPanel.this.mark((bone) -> true, true);
            }

            @Override
            public void deselectAll()
            {
                UISmearLimbsOverlayPanel.this.mark((bone) -> true, false);
            }

            @Override
            public void selectGeometry()
            {
                UISmearLimbsOverlayPanel.this.mark(UISmearLimbsOverlayPanel.this::hasGeometry, true);
            }

            @Override
            public void deselectGeometry()
            {
                UISmearLimbsOverlayPanel.this.mark(UISmearLimbsOverlayPanel.this::hasGeometry, false);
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
        this.sync();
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
        this.sync();
    }

    private void sync()
    {
        boolean goesAlong = !this.separate.getValue() && ModifierLimbTreeFiller.isNested(this.form, this.limbs);

        this.confirm.setEnabled(!this.limbs.isEmpty());

        if (goesAlong != this.nested.isVisible())
        {
            this.nested.setVisible(goesAlong);
            this.rows.resize();
        }
    }

    @Override
    public void confirm()
    {
        if (this.limbs.isEmpty())
        {
            return;
        }

        List<String> chosen = new ArrayList<>();

        this.params.forEach((param, toggle) ->
        {
            if (toggle.getValue())
            {
                chosen.add(param);
            }
        });

        Choice choice = new Choice(List.copyOf(this.limbs), chosen, this.together.getValue(), this.separate.getValue());

        this.close();
        this.callback.accept(choice);
    }
}
