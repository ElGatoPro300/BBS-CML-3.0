package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.ui.framework.elements.UIElement;

/** Uses the shared grid layout while reporting its wrapped height to property sections. */
public final class UIInventorySlots extends UIElement
{
    private static final int CELL = 22;
    private static final int GAP = 3;

    public UIInventorySlots()
    {
        this(new UIElement[0]);
    }

    public UIInventorySlots(UIElement... slots)
    {
        this.h(72);
        this.grid(GAP).width(CELL).height(CELL);
        this.add(slots);
    }

    @Override
    protected void afterResizeApplied()
    {
        int columns = Math.max(1, (this.area.w + GAP) / (CELL + GAP));
        int rows = (this.getChildren().size() + columns - 1) / columns;
        this.h(Math.max(CELL, rows * (CELL + GAP) - GAP));
    }
}
