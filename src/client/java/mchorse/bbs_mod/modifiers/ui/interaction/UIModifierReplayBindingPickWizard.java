package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Add-binding category picker (Replay timeline). Family step (Channels vs
 * Variables) is skipped while Variables is unavailable — family UIKeys remain
 * for a future reintroduction.
 */
public class UIModifierReplayBindingPickWizard extends UIOverlayPanel
{
    private static final int GRID_GAP = 6;
    private static final int CARD_HEIGHT = 78;

    private final Consumer<UIReplaysEditor.ReplayCategory> onCategory;

    public UIModifierReplayBindingPickWizard(Consumer<UIReplaysEditor.ReplayCategory> onCategory)
    {
        super(UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK_CATEGORY_TITLE);

        this.onCategory = Objects.requireNonNull(onCategory, "onCategory");
        this.mountCategoryGrid();
    }

    private void mountCategoryGrid()
    {
        UIElement root = new UIElement();

        root.relative(this.content).xy(8, 8).w(1F, -16).h(1F, -16);
        root.column(GRID_GAP).vertical().stretch();

        UIReplaysEditor.ReplayCategory[] categories = UIReplaysEditor.ReplayCategory.values();
        UIElement row1 = this.categoryRow(categories[0], categories[1]);
        UIElement row2 = this.categoryRow(categories[2], categories[3]);

        root.add(row1, row2);
        root.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK_HINT).background());
        this.content.add(root);
        this.resize();
    }

    private UIElement categoryRow(
        UIReplaysEditor.ReplayCategory left,
        UIReplaysEditor.ReplayCategory right
    )
    {
        UIElement row = new UIElement();
        UIReplayCategoryCard leftCard = new UIReplayCategoryCard(left, this::acceptCategory);
        UIReplayCategoryCard rightCard = new UIReplayCategoryCard(right, this::acceptCategory);
        int halfGap = GRID_GAP / 2;

        row.h(CARD_HEIGHT);
        leftCard.relative(row).x(0).y(0).w(0.5F, -halfGap).h(1F);
        rightCard.relative(row).x(0.5F, halfGap).y(0).w(0.5F, -halfGap).h(1F);
        row.add(leftCard, rightCard);

        return row;
    }

    private void acceptCategory(UIReplaysEditor.ReplayCategory category)
    {
        this.close();
        this.onCategory.accept(category);
    }
}
