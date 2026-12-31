package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dock.DockLayoutHost;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What the docks of the two model editors share, the one of the dashboard and the one inside the form editor: their panels and how their layout is kept. */
abstract class ModelDock implements DockLayoutHost
{
    /** The id the layout is saved with. */
    protected abstract String layout();

    protected abstract EditorLayoutNode defaults();

    void toggleLock()
    {
        BBSSettings.editorLayoutSettings.setDockUnlocked(this.layout(), this.isLayoutLocked());
    }

    void reset()
    {
        BBSSettings.editorLayoutSettings.setHiddenPanels(this.layout(), Set.of());
        this.setLayoutRoot(this.defaults());
    }

    void fillLayoutMenu(ContextMenuManager menu, FilmDockLayout dock)
    {
        menu.action(this.isLayoutLocked() ? Icons.LOCKED : Icons.UNLOCKED, this.isLayoutLocked() ? UIKeys.FILM_LAYOUT_UNLOCK : UIKeys.FILM_LAYOUT_LOCK, () ->
        {
            this.toggleLock();
            dock.setup(true);
        });
        menu.action(Icons.REFRESH, UIKeys.FILM_LAYOUT_RESET, () ->
        {
            dock.pushLayoutUndoSnapshot();
            this.reset();
            dock.setup(true);
        });
    }

    @Override
    public boolean isLayoutLocked()
    {
        return !BBSSettings.editorLayoutSettings.isDockUnlocked(this.layout());
    }

    @Override
    public EditorLayoutNode getLayoutRoot()
    {
        return BBSSettings.editorLayoutSettings.getOrCreateLayout(this.layout(), this::defaults);
    }

    @Override
    public void setLayoutRoot(EditorLayoutNode root)
    {
        BBSSettings.editorLayoutSettings.setLayout(this.layout(), root);
    }

    @Override
    public List<EditorLayoutNode.SplitterNode> getSplitters()
    {
        List<EditorLayoutNode.SplitterNode> result = new ArrayList<>();

        EditorLayoutNode.collectSplitters(this.getLayoutRoot(), result);

        return result;
    }

    @Override
    public void setSplitterRatio(int index, float ratio)
    {
        this.getSplitters().get(index).setRatio(ratio);
    }

    @Override
    public void onSplitterDragEnd()
    {
        this.setLayoutRoot(this.getLayoutRoot());
    }

    @Override
    public EditorLayoutNode ensureRequiredPanels(EditorLayoutNode root)
    {
        Set<String> present = new HashSet<>();

        EditorLayoutNode.collectPanelIds(root, present);

        for (String id : this.getDockPanels().keySet())
        {
            if (!present.contains(id) && !this.getHiddenDockPanels().contains(id))
            {
                root = root == null ? new EditorLayoutNode.PanelNode(id) : EditorLayoutNode.copyWithInsertSplitAtRoot(root, id, 1, 0.7F);
            }
        }

        return root;
    }

    @Override
    public Icon getDockPanelIcon(String id)
    {
        return "preview".equals(id) ? Icons.VIDEO_CAMERA : Icons.GEAR;
    }

    @Override
    public IKey getDockPanelLabel(String id)
    {
        return switch (id)
        {
            case "uv" -> IKey.constant("UV");
            case "hierarchy" -> UIKeys.MODELS_GEOMETRY_HIERARCHY;
            case "properties" -> UIKeys.UI_CREATOR_GEOMETRY;
            case "general" -> UIKeys.MODELS_GENERAL;
            case "equipment" -> UIKeys.MODEL_BLOCKS_EQUIPMENT;
            case "animations" -> UIKeys.FORMS_EDITORS_ACTIONS_ANIMATIONS;
            default -> UIKeys.FILM_WORKSPACE_PREVIEW;
        };
    }

    @Override
    public Set<String> getHiddenDockPanels()
    {
        return BBSSettings.editorLayoutSettings.getHiddenPanels(this.layout());
    }

    @Override
    public void setHiddenDockPanels(Set<String> hidden)
    {
        BBSSettings.editorLayoutSettings.setHiddenPanels(this.layout(), hidden);
    }
}
