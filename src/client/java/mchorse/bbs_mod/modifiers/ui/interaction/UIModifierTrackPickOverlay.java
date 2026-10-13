package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Thin banner while {@link ModifierTrackPickInteraction} is active.
 * Remounts as the last child of its parent so the inspector cannot cover it.
 */
public class UIModifierTrackPickOverlay extends UIElement
{
    private final ModifierTrackPickInteraction interaction;
    private final UIButton cancel;

    public UIModifierTrackPickOverlay(ModifierTrackPickInteraction interaction)
    {
        this.interaction = interaction;
        this.cancel = new UIButton(UIKeys.GENERAL_CANCEL, (b) -> this.interaction.cancel());

        this.column(4).vertical().stretch();
        this.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK_HINT).background(), this.cancel);
        this.setVisible(false);
    }

    public void syncVisibility()
    {
        boolean want = this.interaction.isActive();

        if (this.isVisible() == want)
        {
            return;
        }

        this.setVisible(want);

        if (want)
        {
            this.bringToFront();
        }
    }

    /**
     * Re-append onto the parent so render / hit-test order is above the inspector.
     */
    private void bringToFront()
    {
        UIElement parent = this.getParent();

        if (parent == null)
        {
            return;
        }

        parent.remove(this);
        parent.add(this);
        parent.resize();
    }

    @Override
    public void render(UIContext context)
    {
        this.syncVisibility();

        if (!this.isVisible())
        {
            return;
        }

        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A50 | 0x1A1A22);
        super.render(context);
    }
}
