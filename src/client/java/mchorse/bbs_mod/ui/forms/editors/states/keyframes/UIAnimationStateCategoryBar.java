package mchorse.bbs_mod.ui.forms.editors.states.keyframes;

import mchorse.bbs_mod.ui.framework.elements.buttons.UICategoryTab;
import mchorse.bbs_mod.ui.framework.elements.utils.TimelineChrome;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Compact Base / Modifiers / Constraints / Variables tabs, without the ones that are turned off; mirrors {@code UIReplayCategoryBar}. */
public class UIAnimationStateCategoryBar extends UITabStrip
{
    public UIAnimationStateCategoryBar(Supplier<AnimationStateCategory> active, Consumer<AnimationStateCategory> select)
    {
        super(ScrollDirection.HORIZONTAL);

        List<AnimationStateCategory> shown = Arrays.stream(AnimationStateCategory.values()).filter(AnimationStateCategory::isEnabled).toList();

        this.active(() -> shown.indexOf(active.get()));
        this.background(() -> 0xff10151e);
        this.fixed();
        this.row(0);

        for (AnimationStateCategory category : shown)
        {
            UICategoryTab tab = new UICategoryTab(category.icon, category.label, category.tooltip, () -> active.get() == category, () -> select.accept(category));

            tab.wh(0, TimelineChrome.HEADER_HEIGHT);
            this.addTab(tab);
        }
    }
}
