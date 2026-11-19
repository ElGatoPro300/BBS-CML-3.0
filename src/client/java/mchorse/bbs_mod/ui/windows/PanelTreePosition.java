package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

/**
 * Restores a UI node without invoking editor-specific removeFromParent side effects.
 */
final class PanelTreePosition
{
    final UIElement element;
    private final UIElement parent;
    private final IUIElement nextSibling;

    PanelTreePosition(UIElement element)
    {
        this.element = element;
        this.parent = element.getParent();

        int index = this.parent.getChildren().indexOf(element);

        this.nextSibling = index >= 0 && index + 1 < this.parent.getChildren().size()
            ? this.parent.getChildren().get(index + 1) : null;
    }

    void moveTo(UIElement parent)
    {
        if (this.element.getParent() != null)
        {
            this.element.getParent().remove(this.element);
        }

        parent.add(this.element);
    }

    void restore()
    {
        if (this.element.getParent() != null)
        {
            this.element.getParent().remove(this.element);
        }

        if (this.nextSibling != null && this.parent.getChildren().contains(this.nextSibling))
        {
            this.parent.addBefore(this.nextSibling, this.element);
        }
        else
        {
            this.parent.add(this.element);
        }
    }
}
