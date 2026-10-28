package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Wraps a modifier inspector with a row at its bottom: the modifier title ({@link UIModifierTitle}) at the left and a "?" at the right: the icon swaps
 * the inspector for the catalog of exposed variables of the type and back. The
 * icon sits in its own row after the content, so it never covers a control.
 */
public class UIModifierInspectorFrame extends UIElement
{
    private static final int ROW_HEIGHT = 18;

    private final UIModifierPanel panel;
    private final UIModifierVariablesCatalog catalog;
    private final UIElement helpRow;
    private final UIIcon help;
    private boolean showingCatalog;
    /* True once the row was handed to another parent (the film editor puts it above the header of the key). */
    private boolean rowDetached;
    /* Height of the content the last time the frame laid itself out. */
    private int laidOutHeight = -1;

    public UIModifierInspectorFrame(UIModifierPanel panel, IModifierType type)
    {
        super();

        this.panel = panel;
        this.catalog = new UIModifierVariablesCatalog(type);
        this.helpRow = new UIElement().h(ROW_HEIGHT);
        this.help = new UIIcon(Icons.HELP, (b) -> this.toggle());
        this.help.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_TOOLTIP);
        this.help.relative(this.helpRow).x(1F, -ROW_HEIGHT).y(0).wh(ROW_HEIGHT, ROW_HEIGHT);

        /* Icon, name and id of the modifier at the left of the same row */
        UIModifierTitle title = new UIModifierTitle(panel.getModifier(), ROW_HEIGHT);

        title.relative(this.helpRow).x(0).y(0).w(1F).h(ROW_HEIGHT);
        this.helpRow.add(title, this.help);

        this.column(4).vertical().stretch();
        this.mount();
    }

    /**
     * Takes the row (title and "?") out of the frame so the caller can mount it somewhere else, above its own header. The
     * "?" keeps working: it still swaps the content of this frame.
     */
    public UIElement detachTitleRow()
    {
        this.rowDetached = true;
        this.helpRow.removeFromParent();

        return this.helpRow;
    }

    public UIModifierPanel getPanel()
    {
        return this.panel;
    }

    private void toggle()
    {
        this.showingCatalog = !this.showingCatalog;
        this.help.tooltip(this.showingCatalog
            ? UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_BACK
            : UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_TOOLTIP);
        this.mount();
        this.relayout();
    }

    /**
     * The content can change height after the frame was laid out (foldable
     * sections measure themselves while they render), which would leave the "?"
     * row where the old height put it. When the content height changes, the
     * frame and its ancestors are laid out again.
     */
    @Override
    public void render(UIContext context)
    {
        UIElement content = this.showingCatalog ? this.catalog : this.panel;

        if (content.area.h != this.laidOutHeight)
        {
            this.laidOutHeight = content.area.h;
            this.relayout();
        }

        super.render(context);
    }

    private void relayout()
    {
        UIElement node = this;
        int depth = 0;

        while (node != null && depth < 6)
        {
            node.resize();
            node = node.getParent();
            depth += 1;
        }
    }

    private void mount()
    {
        this.panel.removeFromParent();
        this.catalog.removeFromParent();

        /* A detached row lives in another parent (above the header of the key): taking it out of there would lose the "?" for good */
        if (!this.rowDetached)
        {
            this.helpRow.removeFromParent();
        }

        boolean top = BBSSettings.modifiersInspectorTitleOnTop != null && BBSSettings.modifiersInspectorTitleOnTop.get();

        if (top && !this.rowDetached)
        {
            this.add(this.helpRow);
        }

        this.add(this.showingCatalog ? this.catalog : this.panel);

        if (!top && !this.rowDetached)
        {
            this.add(this.helpRow);
        }
    }
}
