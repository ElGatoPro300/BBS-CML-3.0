package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomePropertiesPanel;
import mchorse.bbs_mod.ui.dock.DockLayoutHost;
import mchorse.bbs_mod.ui.dock.DockStackCollector;
import mchorse.bbs_mod.ui.dock.DockStackInfo;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The panels of a model editor, the one of the dashboard or the one inside the form editor. They have two layouts: the settings and the
 * geometry, which has two panels more and draws the model by itself.
 */
final class ModelDock implements DockLayoutHost
{
    private static final String PROPERTIES = "properties";
    private static final List<String> TABS = List.of("general", "equipment", "animations", PROPERTIES);

    /** Where the panels are; the editor places it. */
    final UIElement area = new UIElement();
    final UIModelGeometryEditor geometry;

    private final IModelSettingsHost owner;
    private final String settingsLayout;
    private final String geometryLayout;
    private final FilmDockLayout dock = new FilmDockLayout(this);
    private final UIElement equipment;
    private final Map<String, UIElement> settingsPanels = new LinkedHashMap<>();
    private final Map<String, UIElement> geometryPanels = new LinkedHashMap<>();
    /** The ones of the layout there is now. */
    private final Map<String, UIElement> panels = new LinkedHashMap<>();
    private boolean geometryMode;
    /** The tab that is going to change the layout, once the click on it is over. */
    private String requested;

    /**
     * @param settingsLayout the id the layout of the settings is saved with
     * @param geometryLayout the one of the geometry
     */
    ModelDock(IModelSettingsHost owner, String settingsLayout, String geometryLayout, UIElement general, UIElement equipment, UIElement animations)
    {
        this.owner = owner;
        this.settingsLayout = settingsLayout;
        this.geometryLayout = geometryLayout;
        this.geometry = new UIModelGeometryEditor(owner);
        /* The dock moves only what holds a page, which keeps its own layout */
        this.equipment = new UIHomePropertiesPanel(equipment);

        this.settingsPanels.put("preview", owner.preview());
        this.settingsPanels.put("general", new UIHomePropertiesPanel(general));
        this.settingsPanels.put("animations", new UIHomePropertiesPanel(animations));
        this.settingsPanels.put("equipment", this.equipment);
        this.settingsPanels.put(PROPERTIES, new UIHomePropertiesPanel(this.geometry.properties));
        this.geometryPanels.putAll(this.settingsPanels);
        this.geometryPanels.put("uv", new UIHomePropertiesPanel(this.geometry.uvPanel));
        this.geometryPanels.put("hierarchy", new UIHomePropertiesPanel(this.geometry.tree));
        this.applyModePanels();
        this.geometryPanels.values().forEach(this.area::add);
        this.area.add(new UIRenderable(this.dock::renderDropZoneHighlight));
        this.dock.installDragHandles();
        owner.container().keys().register(Keys.DOCK_MAXIMIZE, this.dock::toggleMaximizeUnderCursor);
        owner.container().keys().register(Keys.DOCK_UNDO_LAYOUT, this.dock::undoLayout);
    }

    boolean isGeometryMode()
    {
        return this.geometryMode;
    }

    void setGeometryMode(boolean enabled)
    {
        if (this.owner.settings() == null || enabled == this.geometryMode)
        {
            return;
        }

        String id = this.owner.settings().getId();

        this.stopGeometry();

        if (enabled && BlockbenchConversion.isNeeded(id))
        {
            BlockbenchConversion.open(this.owner.getContext(), id, () -> this.setGeometryMode(true));

            return;
        }

        if (enabled && !this.geometry.bind(id))
        {
            return;
        }

        if (enabled)
        {
            /* The layout that is left keeps the tab that was clicked, which would open the geometry the next time */
            this.activate("general");
        }

        this.geometryMode = enabled;
        this.owner.showEquipmentPreview(false);
        this.owner.preview().setFirstPerson(false, false);
        this.owner.preview().setGeometry(enabled ? this.geometry : null);
        this.applyModePanels();

        if (!enabled)
        {
            this.owner.refill();
        }

        this.dock.installDragHandles();
        this.activate(enabled ? PROPERTIES : "general");
        this.setup();
    }

    /** Follows the editor to the model it has now. The panels are placed by {@link #setup}. */
    void rebind()
    {
        String id = this.owner.settings() == null ? null : this.owner.settings().getId();

        this.geometry.viewport.stop();
        this.geometryMode = this.geometryMode && this.geometry.bind(id);
        this.owner.preview().setGeometry(this.geometryMode ? this.geometry : null);
        this.applyModePanels();
    }

    /** Leaves what is being dragged. */
    void stopGeometry()
    {
        this.geometry.tree.cancel();
        this.geometry.viewport.stop();
    }

    void setup()
    {
        this.dock.setup(true);
    }

    /** For after the editor is resized. */
    void syncHandles()
    {
        this.dock.syncSplitterHandleBoundsIfReady();
    }

    /** What can be done with the geometry while it is edited. */
    void fillGeometryMenu(ContextMenuManager menu)
    {
        if (this.geometryMode)
        {
            this.geometry.viewport.menu(menu);
            this.geometry.menu(menu);
        }
    }

    private void applyModePanels()
    {
        this.geometryPanels.values().forEach((panel) -> panel.setVisible(false));
        this.panels.clear();
        this.panels.putAll(this.geometryMode ? this.geometryPanels : this.settingsPanels);
    }

    private void activate(String id)
    {
        this.setLayoutRoot(EditorLayoutNode.copyWithStackActivePanel(this.getLayoutRoot(), id, id));
    }

    /** Changes the layout for a tab, which stays in front unless its geometry cannot be edited. */
    private void open(String id)
    {
        this.setGeometryMode(PROPERTIES.equals(id));
        this.activate(PROPERTIES.equals(id) && !this.geometryMode ? "general" : id);
        this.setup();
    }

    private String layout()
    {
        return this.geometryMode ? this.geometryLayout : this.settingsLayout;
    }

    private EditorLayoutNode defaults()
    {
        EditorLayoutNode preview = new EditorLayoutNode.PanelNode("preview");

        if (!this.geometryMode)
        {
            return new EditorLayoutNode.SplitterNode(false, 0.68F, preview, new EditorLayoutNode.StackNode(TABS, "general"));
        }

        EditorLayoutNode side = new EditorLayoutNode.SplitterNode(true, 0.5F, new EditorLayoutNode.StackNode(TABS, PROPERTIES), new EditorLayoutNode.PanelNode("hierarchy"));

        return new EditorLayoutNode.SplitterNode(false, 0.22F, new EditorLayoutNode.PanelNode("uv"), new EditorLayoutNode.SplitterNode(false, 0.60F, preview, side));
    }

    private void toggleLock()
    {
        BBSSettings.editorLayoutSettings.setDockUnlocked(this.layout(), this.isLayoutLocked());
    }

    private void reset()
    {
        BBSSettings.editorLayoutSettings.setHiddenPanels(this.layout(), Set.of());
        this.setLayoutRoot(this.defaults());
    }

    void fillLayoutMenu(ContextMenuManager menu)
    {
        menu.action(this.isLayoutLocked() ? Icons.LOCKED : Icons.UNLOCKED, this.isLayoutLocked() ? UIKeys.FILM_LAYOUT_UNLOCK : UIKeys.FILM_LAYOUT_LOCK, () ->
        {
            this.toggleLock();
            this.setup();
        });
        menu.action(Icons.REFRESH, UIKeys.FILM_LAYOUT_RESET, () ->
        {
            this.dock.pushLayoutUndoSnapshot();
            this.reset();
            this.setup();
        });
    }

    @Override
    public UIElement getDockParent()
    {
        return this.area;
    }

    @Override
    public Map<String, UIElement> getDockPanels()
    {
        return this.panels;
    }

    @Override
    public UIElement getSplitterInsertAnchor()
    {
        return this.owner.preview();
    }

    @Override
    public boolean isDockLayoutInteractionEnabled()
    {
        return this.owner.settings() != null;
    }

    @Override
    public void onDockLayoutApplied()
    {
        for (DockStackInfo stack : DockStackCollector.collect(this.getLayoutRoot()))
        {
            if (stack.panelIds.contains(PROPERTIES))
            {
                this.onDockPanelActivated(stack.activePanelId);
            }
        }

        this.owner.showEquipmentPreview(!this.geometryMode && this.equipment.isVisible());
    }

    @Override
    public void onDockPanelActivated(String panelId)
    {
        if (!TABS.contains(panelId) || PROPERTIES.equals(panelId) == this.geometryMode)
        {
            return;
        }

        /* A click tells it twice, and the change can ask something */
        if (this.requested == null)
        {
            this.owner.getContext().defer(() ->
            {
                String id = this.requested;

                this.requested = null;
                this.open(id);
            });
        }

        this.requested = panelId;
    }

    @Override
    public void requestDockResize()
    {
        this.owner.container().resize();
    }

    @Override
    public UIContext getDockContext()
    {
        return this.owner.getContext();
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
            case PROPERTIES -> UIKeys.UI_CREATOR_GEOMETRY;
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
