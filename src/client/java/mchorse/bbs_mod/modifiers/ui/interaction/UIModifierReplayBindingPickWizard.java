package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Centered 2-step Add-binding wizard: timeline family → Replay category.
 */
public class UIModifierReplayBindingPickWizard extends UIOverlayPanel
{
    private final Consumer<UIReplaysEditor.ReplayCategory> onCategory;
    private final UIElement stepRoot;

    public UIModifierReplayBindingPickWizard(Consumer<UIReplaysEditor.ReplayCategory> onCategory)
    {
        super(UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK_FAMILY_TITLE);

        this.onCategory = Objects.requireNonNull(onCategory, "onCategory");
        this.stepRoot = new UIElement();
        this.stepRoot.relative(this.content).xy(8, 8).w(1F, -16).h(1F, -16);
        this.stepRoot.column(4).vertical().stretch();
        this.content.add(this.stepRoot);
        this.showFamilyStep();
    }

    private void showFamilyStep()
    {
        this.title.label = UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK_FAMILY_TITLE;
        this.stepRoot.removeAll();

        UIButton channels = new UIButton(
            UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK_FAMILY_CHANNELS,
            (b) -> this.showCategoryStep()
        );
        UIButton variables = new UIButton(
            UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK_FAMILY_VARIABLES,
            (b) ->
            {
            }
        );

        variables.setEnabled(false);
        variables.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK_FAMILY_VARIABLES_SOON);

        this.stepRoot.add(channels, variables);
        this.resize();
    }

    private void showCategoryStep()
    {
        this.title.label = UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK_CATEGORY_TITLE;
        this.stepRoot.removeAll();

        for (UIReplaysEditor.ReplayCategory category : UIReplaysEditor.ReplayCategory.values())
        {
            UIReplaysEditor.ReplayCategory selected = category;
            UIButton button = new UIButton(category.label, (b) -> this.acceptCategory(selected));

            button.tooltip(category.tooltip);
            this.stepRoot.add(button);
        }

        this.stepRoot.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK_HINT).background());
        this.resize();
    }

    private void acceptCategory(UIReplaysEditor.ReplayCategory category)
    {
        this.close();
        this.onCategory.accept(category);
    }
}
