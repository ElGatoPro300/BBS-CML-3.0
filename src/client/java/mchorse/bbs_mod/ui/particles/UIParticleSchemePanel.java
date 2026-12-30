package mchorse.bbs_mod.ui.particles;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.math.molang.expressions.MolangExpression;
import mchorse.bbs_mod.particles.ParticleScheme;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.DashboardWindowActions;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomePropertiesPanel;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.DataTab;
import mchorse.bbs_mod.ui.dock.DockLayoutHost;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextEditor;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.framework.elements.utils.UIUndoKeys;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeAppearanceSection;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeCollisionSection;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeCurvesSection;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeExpirationSection;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeGeneralSection;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeInitializationSection;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeLifetimeSection;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeLightingSection;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeMotionSection;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeRateSection;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeRotationSection;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeSection;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeShapeSection;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeSpaceSection;
import mchorse.bbs_mod.ui.particles.utils.MolangSyntaxHighlighter;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.resizers.layout.ColumnResizer;
import mchorse.bbs_mod.utils.IOUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Timer;
import mchorse.bbs_mod.utils.undo.IUndo;
import mchorse.bbs_mod.utils.undo.UndoManager;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class UIParticleSchemePanel extends UIDataDashboardPanel<ParticleScheme> implements DockLayoutHost, DashboardWindowActions
{
    private static final int SECTION_MARGIN = 5;

    /**
     * Default particle placeholder that comes with the engine.
     */
    public static final Link PARTICLE_PLACEHOLDER = Link.assets("particles/default_placeholder.json");

    public UITextEditor textEditor;
    public UIParticleSchemeRenderer renderer;
    public UIScrollView generalView;
    public UIScrollView emitterView;
    public UIScrollView particleView;
    public UIScrollView appearanceView;
    final FilmDockLayout dock;
    final Map<String, UIElement> panelById = new LinkedHashMap<>();

    public List<UIParticleSchemeSection> sections = new ArrayList<>();

    private ParticleLayoutController layoutController;
    private String molangId;

    /* Undo by whole-scheme snapshots. The sections write raw component fields — the scheme is a
     * ValueGroup only at its shell, the particle data underneath is plain objects — so the value
     * tree never hears about edits and the shared per-value handler has nothing to hook. Instead
     * the panel serializes the scheme on a timer, and any difference against the last snapshot
     * becomes one entry in the SAME shared UndoManager the other editors use. Schemes are small
     * JSONs, so a check twice a second costs nothing. */
    private final UIHomeBackground homeBackground = new UIHomeBackground();
    private UndoManager<ParticleScheme> undoManager;
    private MapType undoSnapshot;
    private final Timer undoCheckTimer = new Timer(400);
    private boolean applyingUndo;

    public UIParticleSchemePanel(UIDashboard dashboard)
    {
        super(dashboard);

        this.enableTabs();

        this.renderer = new UIParticleSchemeRenderer();

        this.textEditor = new UITextEditor(null).highlighter(new MolangSyntaxHighlighter());
        this.textEditor.background();

        this.generalView = this.createSectionView();
        this.emitterView = this.createSectionView();
        this.particleView = this.createSectionView();
        this.appearanceView = this.createSectionView();

        this.panelById.put("general", new UIHomePropertiesPanel(this.generalView));
        this.panelById.put("emitter", new UIHomePropertiesPanel(this.emitterView));
        this.panelById.put("particle", new UIHomePropertiesPanel(this.particleView));
        this.panelById.put("appearance", new UIHomePropertiesPanel(this.appearanceView));
        this.panelById.put("molang", this.textEditor);
        this.panelById.put("preview", this.renderer);

        this.dock = new FilmDockLayout(this);
        this.layoutController = new ParticleLayoutController(this);

        for (UIElement panel : this.panelById.values())
        {
            this.editor.add(panel);
        }

        this.editor.add(new UIRenderable(this.dock::renderDropZoneHighlight));
        this.dock.installDragHandles();

        this.add(new UIUndoKeys(this::undo, this::redo).full(this));

        this.overlay.namesList.setFileIcon(Icons.PARTICLE);

        /* ` (and Shift+`) cycles the docked stack under the cursor, or the active stack when hovering preview. */
        this.keys().register(Keys.FILM_CONTROLLER_CYCLE_EDITORS, () ->
        {
            if (this.dock.cycleAnyDockStackTab(Window.isShiftPressed() ? -1 : 1))
            {
                UIUtils.playClick();
            }
        }).category(UIKeys.SNOWSTORM_TITLE);
        /* Ctrl+Tab / Ctrl+Shift+Tab cycle the tabs of the dock stack under the cursor (like the film editor). */
        this.keys().register(Keys.FILM_CONTROLLER_NEXT_DOCK_TAB, () ->
        {
            if (this.dock.cycleDockStackTab(1))
            {
                UIUtils.playClick();
            }
        }).category(UIKeys.SNOWSTORM_TITLE);
        this.keys().register(Keys.FILM_CONTROLLER_PREV_DOCK_TAB, () ->
        {
            if (this.dock.cycleDockStackTab(-1))
            {
                UIUtils.playClick();
            }
        }).category(UIKeys.SNOWSTORM_TITLE);
        this.keys().register(Keys.DOCK_MAXIMIZE, () ->
        {
            if (this.dock.toggleMaximizeUnderCursor())
            {
                UIUtils.playClick();
            }
        }).category(UIKeys.SNOWSTORM_TITLE);
        this.keys().register(Keys.DOCK_UNDO_LAYOUT, () ->
        {
            if (this.dock.undoLayout())
            {
                UIUtils.playClick();
            }
        }).category(UIKeys.SNOWSTORM_TITLE);

        /* General tab */
        this.addSection(this.generalView, new UIParticleSchemeGeneralSection(this));
        this.addSection(this.generalView, new UIParticleSchemeCurvesSection(this));
        this.addSection(this.generalView, new UIParticleSchemeSpaceSection(this));
        this.addSection(this.generalView, new UIParticleSchemeInitializationSection(this));
        /* Emitter tab */
        this.addSection(this.emitterView, new UIParticleSchemeRateSection(this));
        this.addSection(this.emitterView, new UIParticleSchemeLifetimeSection(this));
        this.addSection(this.emitterView, new UIParticleSchemeShapeSection(this));
        /* Particle tab */
        UIParticleSchemeMotionSection motionSection = new UIParticleSchemeMotionSection(this);
        UIParticleSchemeRotationSection rotationSection = new UIParticleSchemeRotationSection(this);

        motionSection.link(rotationSection);
        rotationSection.link(motionSection);

        this.addSection(this.particleView, motionSection);
        this.addSection(this.particleView, rotationSection);
        this.addSection(this.particleView, new UIParticleSchemeExpirationSection(this));
        /* Appearance tab */
        this.addSection(this.appearanceView, new UIParticleSchemeAppearanceSection(this));
        this.addSection(this.appearanceView, new UIParticleSchemeLightingSection(this));
        this.addSection(this.appearanceView, new UIParticleSchemeCollisionSection(this));

        this.fill(null);
    }

    @Override
    protected boolean hasSidebar()
    {
        return false;
    }

    @Override
    protected void openDataManager()
    {
        this.dashboard.openAsset();
    }

    @Override
    public void fillToolsMenu(ContextMenuManager menu)
    {
        menu.action(Icons.REFRESH, UIKeys.SNOWSTORM_RESTART_EMITTER, this::restartEmitter);
        menu.action(Icons.DOWNLOAD, UIKeys.SNOWSTORM_IMPORT_MINEIMATOR, () -> MineimatorParticleActions.chooseImport(this));
    }

    @Override
    public void fillLayoutMenu(ContextMenuManager menu)
    {
        this.layoutController.fillLayoutMenu(menu);
    }

    private void clearParticles()
    {
        if (this.renderer.emitter != null)
        {
            this.renderer.emitter.particles.clear();
        }
    }

    @Override
    public void appear()
    {
        super.appear();

        this.textEditor.updateHighlighter();
    }

    @Override
    public void close()
    {
        super.close();

        this.clearParticles();
    }

    public void editMoLang(String id, Consumer<String> callback, MolangExpression expression)
    {
        /* The MoLang editor is its own dock panel (always present); editing just swaps its target. */
        this.molangId = id;
        this.textEditor.callback = callback;
        this.textEditor.setText(expression == null ? "" : expression.toString());
    }

    @Override
    protected IKey getTitle()
    {
        return UIKeys.SNOWSTORM_TITLE;
    }

    @Override
    public ContentType getType()
    {
        return ContentType.PARTICLES;
    }

    @Override
    public Icon getTabIcon(DataTab tab)
    {
        return Icons.PARTICLE;
    }

    @Override
    protected boolean shouldAutoOpenListOnFirstResize()
    {
        return false;
    }

    public void dirty()
    {
        this.renderer.emitter.setupVariables();
    }

    @Override
    public void update()
    {
        super.update();

        /* Commit pending edits into the history: any drift of the scheme's serialized form
         * against the last snapshot is one undoable step. Timer-paced, so a burst of typing
         * or dragging groups into steps instead of a keystroke-sized trail. */
        if (this.data != null && this.undoManager != null && this.undoCheckTimer.checkRepeat())
        {
            MapType current = ParticleScheme.toData(this.data);

            if (!current.equals(this.undoSnapshot))
            {
                this.undoManager.pushUndo(new SchemeSnapshotUndo(this.undoSnapshot, current));
                this.undoSnapshot = current;
            }
        }
    }

    /** Gives the open scheme a serialized state as one step of the history. Returns whether the state is a scheme. */
    public boolean edit(MapType state)
    {
        MapType before = ParticleScheme.toData(this.data);

        /* What the user was changing stays a step of its own */
        if (!before.equals(this.undoSnapshot))
        {
            this.undoManager.pushUndo(new SchemeSnapshotUndo(this.undoSnapshot, before));
            this.undoSnapshot = before;
        }

        if (!this.applySnapshot(state))
        {
            return false;
        }

        if (!before.equals(this.undoSnapshot))
        {
            this.undoManager.pushUndo(new SchemeSnapshotUndo(before, this.undoSnapshot));
        }

        return true;
    }

    public void undo()
    {
        if (this.data != null && this.undoManager != null && this.undoManager.undo(this.data))
        {
            UIUtils.playClick();
        }
    }

    public void redo()
    {
        if (this.data != null && this.undoManager != null && this.undoManager.redo(this.data))
        {
            UIUtils.playClick();
        }
    }

    /**
     * Put the scheme into the given serialized state: parse a fresh scheme (components hold plain
     * fields and molang expressions bound to their parser, so patching the live instance in place
     * is not an option) and re-bind the panel to it through the normal {@link #fill} path — the
     * sections, the preview emitter and the MoLang editor all follow the way they do on open.
     */
    private boolean applySnapshot(MapType state)
    {
        ParticleScheme fresh = ParticleScheme.parse(state.copy().asMap());

        if (fresh == null)
        {
            return false;
        }

        fresh.setId(this.data.getId());

        this.applyingUndo = true;
        this.fill(fresh);
        this.undoSnapshot = ParticleScheme.toData(fresh);
        this.applyingUndo = false;

        return true;
    }

    /** One undoable step of particle editing: the scheme's serialized form before and after. */
    private class SchemeSnapshotUndo implements IUndo<ParticleScheme>
    {
        private final MapType before;
        private final MapType after;

        public SchemeSnapshotUndo(MapType before, MapType after)
        {
            this.before = before;
            this.after = after;
        }

        @Override
        public IUndo<ParticleScheme> noMerging()
        {
            return this;
        }

        @Override
        public boolean isMergeable(IUndo<ParticleScheme> undo)
        {
            /* The timer pacing in update() is the grouping; entries never merge further. */
            return false;
        }

        @Override
        public void merge(IUndo<ParticleScheme> undo)
        {}

        @Override
        public void undo(ParticleScheme context)
        {
            UIParticleSchemePanel.this.applySnapshot(this.before);
        }

        @Override
        public void redo(ParticleScheme context)
        {
            UIParticleSchemePanel.this.applySnapshot(this.after);
        }
    }

    /**
     * Rebuild the preview emitter from scratch. Needed after structural changes (e.g. switching a
     * motion axis between dynamic and parametric), since already-spawned particles keep the manual
     * flags from their spawn and would otherwise lag behind the new mode.
     */
    public void restartEmitter()
    {
        if (this.data != null)
        {
            this.renderer.setScheme(this.data);
        }
    }

    private UIScrollView createSectionView()
    {
        UIScrollView view = UI.scrollView(SECTION_MARGIN, SECTION_MARGIN);
        view.scroll.cancelScrolling().scrollSpeed *= 3;

        return view;
    }

    private void addSection(UIScrollView view, UIParticleSchemeSection section)
    {
        this.sections.add(section);
        view.add(section);
    }

    private void refreshDockVisibility()
    {
        boolean open = this.data != null;

        /* FilmDockLayout shows only the active stack member; gate chrome when no scheme is open. */
        if (!open)
        {
            for (UIElement panel : this.panelById.values())
            {
                panel.setVisible(false);
            }
        }

        this.dock.updateDragHandleVisibility(open);
    }

    @Override
    public boolean isLayoutLocked()
    {
        return this.layoutController == null || this.layoutController.isLocked();
    }

    @Override
    public UIElement getDockParent()
    {
        return this.editor;
    }

    @Override
    public Map<String, UIElement> getDockPanels()
    {
        return this.panelById;
    }

    @Override
    public UIElement getSplitterInsertAnchor()
    {
        return this.renderer;
    }

    @Override
    public EditorLayoutNode getLayoutRoot()
    {
        return BBSSettings.editorLayoutSettings.getOrCreateLayout(ValueEditorLayout.PARTICLE, EditorLayoutNode::defaultParticleLayout);
    }

    @Override
    public void setLayoutRoot(EditorLayoutNode root)
    {
        BBSSettings.editorLayoutSettings.setLayout(ValueEditorLayout.PARTICLE, root);
    }

    @Override
    public List<EditorLayoutNode.SplitterNode> getSplitters()
    {
        List<EditorLayoutNode.SplitterNode> splitters = new ArrayList<>();

        EditorLayoutNode.collectSplitters(this.getLayoutRoot(), splitters);

        return splitters;
    }

    @Override
    public void setSplitterRatio(int index, float ratio)
    {
        List<EditorLayoutNode.SplitterNode> splitters = this.getSplitters();

        if (index >= 0 && index < splitters.size())
        {
            splitters.get(index).setRatio(MathUtils.clamp(ratio, EditorLayoutNode.MIN_RATIO, EditorLayoutNode.MAX_RATIO));
        }
    }

    @Override
    public EditorLayoutNode ensureRequiredPanels(EditorLayoutNode root)
    {
        return this.layoutController.ensurePanels(root);
    }

    @Override
    public Icon getDockPanelIcon(String panelId)
    {
        return switch (panelId)
        {
            case "general" -> Icons.GEAR;
            case "emitter" -> Icons.BUBBLE;
            case "particle" -> Icons.PARTICLE;
            case "appearance" -> Icons.MATERIAL;
            case "molang" -> Icons.CODE;
            case "preview" -> Icons.VIDEO_CAMERA;
            default -> Icons.FILE;
        };
    }

    @Override
    public IKey getDockPanelLabel(String panelId)
    {
        return switch (panelId)
        {
            case "general" -> UIKeys.SNOWSTORM_PANELS_GENERAL;
            case "emitter" -> UIKeys.SNOWSTORM_PANELS_EMITTER;
            case "particle" -> UIKeys.SNOWSTORM_PANELS_PARTICLE;
            case "appearance" -> UIKeys.SNOWSTORM_PANELS_APPEARANCE;
            case "molang" -> UIKeys.SNOWSTORM_PANELS_MOLANG;
            case "preview" -> UIKeys.SNOWSTORM_PANELS_PREVIEW;
            default -> UIKeys.SNOWSTORM_TITLE;
        };
    }

    @Override
    public Set<String> getHiddenDockPanels()
    {
        return BBSSettings.editorLayoutSettings.getHiddenPanels(ValueEditorLayout.PARTICLE);
    }

    @Override
    public void setHiddenDockPanels(Set<String> hidden)
    {
        BBSSettings.editorLayoutSettings.setHiddenPanels(ValueEditorLayout.PARTICLE, hidden);
    }

    @Override
    public boolean isDockLayoutInteractionEnabled()
    {
        return this.data != null;
    }

    @Override
    public void onDockLayoutApplied()
    {
        this.restoreSectionColumns();
        this.refreshDockVisibility();
    }

    /**
     * A full dock layout resets the flex of every panel, and the column of a section view lives in its flex (as its post resizer), so
     * the views lost it: their sections stopped being stacked from the top, and their positions grew with every layout pass, off the
     * screen, with no scroll size. The column is put back whenever it is gone.
     */
    private void restoreSectionColumns()
    {
        for (UIScrollView view : new UIScrollView[] {this.generalView, this.emitterView, this.particleView, this.appearanceView})
        {
            if (!(view.getFlex().post instanceof ColumnResizer))
            {
                view.column(SECTION_MARGIN).vertical().stretch().scroll().width(0).padding(SECTION_MARGIN);
            }
        }
    }

    @Override
    public void onSplitterDragEnd()
    {
        this.setLayoutRoot(this.getLayoutRoot());
    }

    @Override
    public void requestDockResize()
    {
        this.resize();
        this.resize();
    }

    @Override
    public UIContext getDockContext()
    {
        return this.getContext();
    }

    @Override
    protected void fillData(ParticleScheme data)
    {
        /* A fresh scheme starts a fresh history; the re-bind an undo itself performs keeps it. */
        if (!this.applyingUndo)
        {
            this.undoManager = data == null ? null : new UndoManager<>(100);
            this.undoSnapshot = data == null ? null : ParticleScheme.toData(data);
        }

        this.editMoLang(null, null, null);

        if (this.data != null)
        {
            this.renderer.setScheme(this.data);

            for (UIParticleSchemeSection section : this.sections)
            {
                section.setScheme(this.data);
            }

            this.generalView.resize();
            this.emitterView.resize();
            this.particleView.resize();
            this.appearanceView.resize();
        }
        else
        {
            this.renderer.setScheme(null);
        }

        this.dock.setup(true);
        this.refreshDockVisibility();
    }

    @Override
    public void forceSave()
    {
        super.forceSave();

        BBSModClient.getParticles().markDirty();
    }

    @Override
    public void fillDefaultData(ParticleScheme data)
    {
        super.fillDefaultData(data);

        try (InputStream asset = BBSMod.getProvider().getAsset(PARTICLE_PLACEHOLDER))
        {
            MapType map = DataToString.mapFromString(IOUtils.readText(asset));

            ParticleScheme.PARSER.fromData(data, map);
        }
        catch (Exception e)
        {}
    }

    @Override
    public void resize()
    {
        super.resize();

        if (this.dock != null)
        {
            this.dock.syncSplitterHandleBoundsIfReady();

            if (this.editor.area.w >= FilmDockLayout.EDITOR_MIN_SIZE_FOR_PX_HANDLES && this.editor.area.h >= FilmDockLayout.EDITOR_MIN_SIZE_FOR_PX_HANDLES)
            {
                this.editor.resize();
            }
        }
    }

    @Override
    public void render(UIContext context)
    {
        this.homeBackground.render(context, this.area);

        super.render(context);

        if (this.molangId != null)
        {
            FontRenderer font = context.batcher.getFont();
            int w = font.getWidth(this.molangId);

            context.batcher.textCard(this.molangId, this.textEditor.area.ex() - 6 - w, this.textEditor.area.ey() - 6 - font.getHeight());
        }
    }
}
