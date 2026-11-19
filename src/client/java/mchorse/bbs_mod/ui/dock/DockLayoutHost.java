package mchorse.bbs_mod.ui.dock;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Editor-owned callbacks for the shared dock layout controller.
 */
public interface DockLayoutHost
{
    UIElement getDockParent();

    Map<String, UIElement> getDockPanels();

    /** Widget used as insert-after anchor for the first splitter handle (typically the main panel). */
    UIElement getSplitterInsertAnchor();

    boolean isLayoutLocked();

    default int getDockTabBackground()
    {
        return BBSSettings.surfaceDark();
    }

    default int getDockTabActiveBackground()
    {
        return BBSSettings.surfaceLight();
    }

    default int getDockTabAccent()
    {
        return BBSSettings.primaryColor(0xff000000);
    }

    /** Browsers can resize columns without showing editor panel headers. */
    default boolean showStandalonePanelHeaders()
    {
        return true;
    }

    EditorLayoutNode getLayoutRoot();

    void setLayoutRoot(EditorLayoutNode root);

    List<EditorLayoutNode.SplitterNode> getSplitters();

    void setSplitterRatio(int index, float ratio);

    /** Inject editor-required panels into a loaded tree (identity if already complete). */
    EditorLayoutNode ensureRequiredPanels(EditorLayoutNode root);

    Icon getDockPanelIcon(String panelId);

    default IKey getDockPanelLabel(String panelId)
    {
        return null;
    }

    /** Editor-specific visibility commands shared by tab and drag-handle context menus. */
    default void fillDockPanelMenu(ContextMenuManager menu, String panelId)
    {}

    default void onDockPanelActivated(String panelId)
    {}

    default boolean canFloatDockPanel(String panelId)
    {
        return false;
    }

    default void floatDockPanel(String panelId)
    {}

    Set<String> getHiddenDockPanels();

    void setHiddenDockPanels(Set<String> hidden);

    /** When false, maximize and drag/drop are ignored (e.g. no scheme open). */
    default boolean isDockLayoutInteractionEnabled()
    {
        return true;
    }

    /** After bounds/handles/tabs change (visibility, film empty-state, etc.). */
    void onDockLayoutApplied();

    /** Splitter drag finished — e.g. sync preview resolution. */
    void onSplitterDragEnd();

    void requestDockResize();

    UIContext getDockContext();
}
