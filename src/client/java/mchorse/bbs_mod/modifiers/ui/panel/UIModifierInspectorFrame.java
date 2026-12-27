package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.ArrayList;
import java.util.List;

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
    private final UIIcon layersIcon;
    private final UIIcon actorsIcon;
    private boolean layersOpen;
    private boolean showingCatalog;
    /* Editors of the host that go under the panel and, like it, give way to the catalog of the "?" */
    private final List<UIElement> companions = new ArrayList<>();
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

        this.layersIcon = new UIIcon(Icons.GALLERY, (b) -> this.toggleLayers());
        this.layersIcon.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS);
        /* The line and gradient of the selected icons, on the edge that faces the section that opens */
        this.layersIcon.highlight(() -> this.layersOpen, Direction.BOTTOM);
        this.layersIcon.relative(this.helpRow).x(1F, -ROW_HEIGHT * 2).y(0).wh(ROW_HEIGHT, ROW_HEIGHT);
        panel.getRenderLayers().setRelayout(this::relayout);

        /* A switch, not a section: lit while the modifier does nothing on actors, one slot to the left of the render layers */
        this.actorsIcon = new UIIcon(Icons.USER, (b) -> this.toggleActors());
        this.actorsIcon.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_DISABLE_ON_ACTORS);
        this.actorsIcon.highlight(() -> this.panel.getModifier() != null && this.panel.getModifier().disableOnActors.get(), Direction.BOTTOM);
        this.actorsIcon.relative(this.helpRow).x(1F, -ROW_HEIGHT * (panel.hasRenderLayers() ? 3 : 2)).y(0).wh(ROW_HEIGHT, ROW_HEIGHT);

        /* Icon, name and id of the modifier at the left of the same row */
        int common = 1 + (panel.hasRenderLayers() ? 1 : 0) + (panel.hasActorGate() ? 1 : 0);
        List<ModifierHeaderAction> actions = panel.headerActions();
        UIModifierTitle title = new UIModifierTitle(panel.getModifier(), ROW_HEIGHT * (common + actions.size()));

        title.relative(this.helpRow).x(0).y(0).w(1F).h(ROW_HEIGHT);
        this.helpRow.add(title, this.help);

        if (panel.hasRenderLayers())
        {
            this.helpRow.add(this.layersIcon);
        }

        if (panel.hasActorGate())
        {
            this.helpRow.add(this.actorsIcon);
        }

        /* The ones of the type go to the left of the common ones */
        for (int i = 0; i < actions.size(); i++)
        {
            ModifierHeaderAction action = actions.get(i);
            UIIcon icon = new UIIcon(action.icon(), (b) -> action.action().accept(b.getContext()));

            icon.tooltip(action.tooltip());
            icon.highlight(action.lit(), Direction.BOTTOM);
            icon.relative(this.helpRow).x(1F, -ROW_HEIGHT * (common + actions.size() - i)).y(0).wh(ROW_HEIGHT, ROW_HEIGHT);
            this.helpRow.add(icon);
        }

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

    /**
     * Mounts an element of the host under the panel (the editor of the key a folded package key stands for). It belongs to the content of
     * the inspector: the "?" replaces it with the catalog together with the panel, and the back arrow brings it back.
     */
    public void addCompanion(UIElement companion)
    {
        this.companions.add(companion);
        this.mount();
    }

    public boolean isLayersOpen()
    {
        return this.layersOpen;
    }

    /** Opens or closes the render layers section (the state the author had before an undo rebuilt the editor). */
    public void setLayersOpen(boolean open)
    {
        if (open != this.layersOpen && (!open || this.panel.hasRenderLayers()))
        {
            this.toggleLayers();
        }
    }

    public UIModifierPanel getPanel()
    {
        return this.panel;
    }

    private void toggleActors()
    {
        if (this.panel.getModifier() != null)
        {
            this.panel.getModifier().disableOnActors.set(!this.panel.getModifier().disableOnActors.get());
        }
    }

    private void toggleLayers()
    {
        this.layersOpen = !this.layersOpen;
        this.mount();
        this.relayout();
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
        UIElement layers = this.panel.getRenderLayers();
        boolean showLayers = this.layersOpen && this.panel.hasRenderLayers() && !this.showingCatalog;

        this.panel.removeFromParent();
        this.catalog.removeFromParent();
        this.companions.forEach(UIElement::removeFromParent);
        layers.removeFromParent();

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

        /* Unfolds below the header; above it when the header is at the bottom of the inspector */
        if (showLayers && (top || this.rowDetached))
        {
            this.add(layers);
        }

        this.add(this.showingCatalog ? this.catalog : this.panel);

        if (!this.showingCatalog)
        {
            this.companions.forEach(this::add);
        }

        if (showLayers && !top && !this.rowDetached)
        {
            this.add(layers);
        }

        if (!top && !this.rowDetached)
        {
            this.add(this.helpRow);
        }
    }
}
