package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.variables.VariableKind;
import mchorse.bbs_mod.film.variables.VariableScope;
import mchorse.bbs_mod.film.variables.VariableTrack;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.TimelineChrome;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Film dock Variables panel: the tracks of the variables timeline as a keyframe editor, with the local variables of the selected
 * replay and the global variables of the film as two tabs. The panel is an orchestrator: the tracks, their names and their keys
 * are the domain ({@code film.variables}), the keyframe widgets are the shared ones, and what is done to a track is
 * {@link VariableTrackActions}. The film undo handler records the changes (the tracks hang from the film), and the picked key is
 * edited in a side inspector of the panel.
 */
public class UIVariablesTimelinePanel extends UIElement
{
    private static final int INSPECTOR_WIDTH = 200;
    private static final int ADD_WIDTH = 20;
    private static final int HINT_LINE_GAP = 2;
    private static final int HINT_ICON_GAP = 6;
    private static final int HINT_MAX_LINES = 4;
    private static final long ISSUE_SWEEP_MS = 2000L;

    private final VariablesHost host;
    private final UIKeyframeEditor editor;
    private final UIElement inspector;
    private final UIVariableScopeBar scopeBar;
    private final UIIcon addButton;
    private final UIIcon issuesButton;
    private final VariableTrackActions actions;

    private final List<VariableTrack> tracks = new ArrayList<>();
    private final List<UIKeyframeSheet> sheets = new ArrayList<>();

    private VariableScope scope;
    private VariableTracks lastStore;
    private boolean inspectorShown;
    /** What the formulas could not read in the last sweep; the formulas add to the host's set again while they run. */
    private Set<String> issues = Set.of();
    private long lastSweep;
    /** The picked key is edited in the inspector of the host instead of one of the panel. */
    private final boolean external;

    public UIVariablesTimelinePanel(VariablesHost host)
    {
        this.host = host;
        this.scope = host.getDefaultScope();
        this.actions = new VariableTrackActions(this::getContext, host::getReferenceTexts);

        this.inspector = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                this.area.render(context.batcher, BBSSettings.surfaceDark());

                super.render(context);
            }
        };
        this.inspector.relative(this).x(1F, -INSPECTOR_WIDTH).y(0).w(INSPECTOR_WIDTH).h(1F);
        this.inspector.setVisible(false);

        this.external = host.getEditTarget() != null;
        this.editor = new UIKeyframeEditor(host::createView)
            .target(this.external ? host.getEditTarget() : this.inspector)
            .editPanelTopOffset(host::getEditTopOffset)
            .pickListener(host::onKeyPicked);
        this.editor.setUndoId(host.getUndoId());
        this.editor.view.duration(host::getDuration);
        this.editor.view.backgroundRenderer((context) -> host.renderBackground(context, this.editor.view));
        this.editor.view.context(this::fillContextMenu);
        this.editor.view.trackHeaderChrome(new VariableTrackHeaderChrome(() -> this.sheets, this::moveTrack, this::openKindMenu, this::rowAt));
        this.editor.relative(this).x(0).y(0).w(1F).h(1F);

        this.scopeBar = new UIVariableScopeBar(host.getScopes(), () -> this.scope, this::setScope);
        this.addButton = new UIIcon(Icons.ADD, (b) -> this.addVariable());
        this.addButton.tooltip(UIKeys.FILM_VARIABLES_ADD, Direction.BOTTOM);

        this.issuesButton = new UIIcon(Icons.WARNING, (b) -> this.openIssues());
        this.issuesButton.setVisible(false);

        this.layoutChrome();
        this.add(this.editor, this.scopeBar, this.addButton, this.issuesButton);

        if (!this.external)
        {
            this.add(this.inspector);
        }
    }

    public VariableScope getScope()
    {
        return this.scope;
    }

    public void setScope(VariableScope scope)
    {
        if (scope != null && scope != this.scope)
        {
            this.scope = scope;
            this.sync();
        }
    }

    @Override
    public void setVisible(boolean visible)
    {
        super.setVisible(visible);

        this.editor.setVisible(visible);
        this.scopeBar.setVisible(visible);
        this.addButton.setVisible(visible);
        this.issuesButton.setVisible(visible && !this.issues.isEmpty());
        this.inspector.setVisible(visible && this.inspectorShown);
    }

    /** Shows or hides the inspector of the picked key when the host owns it. */
    public void setPropertiesVisible(boolean visible)
    {
        this.editor.setPropertiesVisible(visible);
    }

    @Override
    public void resize()
    {
        this.layoutChrome();

        super.resize();
    }

    /** The tabs and the add button sit over the label column of the editor, as the Modifiers timeline does. */
    private void layoutChrome()
    {
        int labelWidth = Math.max(this.editor.view.getLabelWidth(), ADD_WIDTH * 3);

        int bar = labelWidth - ADD_WIDTH * (this.issues.isEmpty() ? 1 : 2);

        this.scopeBar.relative(this).x(0).y(0).w(bar).h(TimelineChrome.HEADER_HEIGHT);
        this.issuesButton.relative(this).x(bar).y(0).w(ADD_WIDTH).h(TimelineChrome.HEADER_HEIGHT);
        this.addButton.relative(this).x(labelWidth - ADD_WIDTH).y(0).w(ADD_WIDTH).h(TimelineChrome.HEADER_HEIGHT);
    }

    /* The data this panel shows */

    private VariableTracks currentStore()
    {
        return this.host.getStore(this.scope);
    }

    /* Keeping the sheets in step with the tracks */

    /**
     * Rebuilds the sheets when the store or its tracks changed (a track added, removed, or loaded by an undo) and otherwise only
     * refreshes names and colors in place, so a rename or a color drag does not drop the selected key.
     */
    private void sync()
    {
        VariableTracks store = this.currentStore();
        List<VariableTrack> list = store == null ? List.of() : store.getAllTyped();

        if (store != this.lastStore || !this.sameTracks(list))
        {
            this.rebuild(store, list);

            return;
        }

        for (int i = 0; i < list.size(); i++)
        {
            VariableTrack track = list.get(i);
            UIKeyframeSheet sheet = this.sheets.get(i);
            String title = title(track);

            if (!title.equals(sheet.title.get()))
            {
                sheet.title = IKey.constant(title);
            }

            sheet.color = track.color.get() & Colors.RGB;
        }
    }

    private boolean sameTracks(List<VariableTrack> list)
    {
        if (list.size() != this.tracks.size())
        {
            return false;
        }

        for (int i = 0; i < list.size(); i++)
        {
            if (list.get(i) != this.tracks.get(i) || this.sheets.get(i).channel != list.get(i).getChannel())
            {
                return false;
            }
        }

        return true;
    }

    private void rebuild(VariableTracks store, List<VariableTrack> list)
    {
        UIKeyframes view = this.editor.view;
        boolean fresh = store != this.lastStore || this.tracks.isEmpty();

        view.pickKeyframe(null);
        view.removeAllSheets();
        this.tracks.clear();
        this.sheets.clear();

        for (VariableTrack track : list)
        {
            String id = this.scope.name() + "/" + this.tracks.size() + "/" + track.getName();
            UIKeyframeSheet sheet = new UIKeyframeSheet(id, IKey.constant(title(track)), track.color.get() & Colors.RGB, false, track.getChannel(), null);

            this.tracks.add(track);
            this.sheets.add(sheet);
            view.addSheet(sheet);
        }

        view.organizeTracks();

        if (fresh && !list.isEmpty())
        {
            view.resetView();
        }

        this.lastStore = store;
    }

    /** The name the track is listed by; an integer track says so (the kind is technical, not a sentence). */
    private static String title(VariableTrack track)
    {
        return track.isInt() ? track.getDisplayLabel() + " (int)" : track.getDisplayLabel();
    }

    private VariableTrack trackOf(UIKeyframeSheet sheet)
    {
        int index = sheet == null ? -1 : this.sheets.indexOf(sheet);

        return index < 0 ? null : this.tracks.get(index);
    }

    /** The row of the track under a mouse y; above the list is the first row and below it the last. */
    private int rowAt(int mouseY)
    {
        UIKeyframeSheet sheet = this.editor.view.getDopeSheet().getSheet(mouseY);

        if (sheet != null)
        {
            return this.sheets.indexOf(sheet);
        }

        if (this.sheets.isEmpty())
        {
            return -1;
        }

        return mouseY < this.editor.view.getDopeSheet().getDopeSheetY(this.sheets.get(0)) ? 0 : this.sheets.size() - 1;
    }

    /** A track dragged to another place of the list: one undo step, the sheets are rebuilt by the next sync. */
    private void moveTrack(int from, int to)
    {
        VariableTracks store = this.currentStore();

        if (store != null && from >= 0 && from < this.tracks.size())
        {
            store.moveTrack(this.tracks.get(from), to);
        }
    }

    /* Warnings */

    /**
     * Every couple of seconds takes what the formulas could not read and clears it, so the list heals by itself when a variable is
     * created or a formula fixed (the formulas that still fail add their names again as they run).
     */
    private void sweepIssues()
    {
        long now = System.currentTimeMillis();

        if (now - this.lastSweep < ISSUE_SWEEP_MS)
        {
            return;
        }

        this.lastSweep = now;

        Set<String> found = new LinkedHashSet<>(this.host.collectIssues());

        this.host.clearIssues();

        if (found.isEmpty() != this.issues.isEmpty())
        {
            this.issues = found;
            this.issuesButton.setVisible(!found.isEmpty());
            this.resize();
        }
        else
        {
            this.issues = found;
        }

        this.issuesButton.tooltip(UIKeys.FILM_VARIABLES_ISSUES.format(this.issues.size()), Direction.BOTTOM);
    }

    private void openIssues()
    {
        Set<String> list = this.issues;

        this.getContext().replaceContextMenu((menu) ->
        {
            for (String issue : list)
            {
                menu.action(Icons.COPY, IKey.constant(issue), () -> Window.setClipboard(issue));
            }

            menu.action(Icons.CLOSE, UIKeys.FILM_VARIABLES_ISSUES_CLEAR, () ->
            {
                this.host.clearIssues();
                this.issues = Set.of();
                this.issuesButton.setVisible(false);
                this.resize();
            });
        });
    }

    /* Menus */

    /** A new variable is always a float; its type is changed afterwards with the button of its track. */
    private void addVariable()
    {
        VariableTracks store = this.currentStore();

        if (store != null)
        {
            this.actions.add(store, VariableKind.FLOAT);
        }
    }

    /** The list of types a track can be changed to, the current one checked; the keys are kept and adapted to the new type. */
    private void openKindMenu(int row)
    {
        if (row < 0 || row >= this.tracks.size())
        {
            return;
        }

        VariableTrack track = this.tracks.get(row);

        this.getContext().replaceContextMenu((menu) ->
        {
            for (VariableKind kind : VariableKind.values())
            {
                boolean current = track.getKind() == kind;

                menu.action(current ? Icons.CHECKMARK : Icons.NONE, kindLabel(kind), () -> track.convertTo(kind));
            }
        });
    }

    public static IKey kindLabel(VariableKind kind)
    {
        return kind == VariableKind.INT ? UIKeys.FILM_VARIABLES_KIND_INT : UIKeys.FILM_VARIABLES_KIND_FLOAT;
    }

    private void fillContextMenu(ContextMenuManager menu)
    {
        VariableTracks store = this.currentStore();

        if (store == null)
        {
            return;
        }

        VariableTrack track = this.trackOf(this.editor.view.getDopeSheet().getSheet(this.getContext().mouseY));

        this.fillAddActions(menu);

        if (track == null)
        {
            return;
        }

        menu.action(Icons.EDIT, UIKeys.FILM_VARIABLES_RENAME, () -> this.actions.rename(store, this.scope, track));
        menu.action(Icons.COLOR, UIKeys.FILM_VARIABLES_COLOR, () -> this.actions.color(track));
        menu.action(Icons.COPY, UIKeys.FILM_VARIABLES_COPY_NAME, () -> this.actions.copyName(this.scope, track));
        menu.action(Icons.REMOVE, UIKeys.FILM_VARIABLES_REMOVE, Colors.RED, () -> this.actions.remove(store, this.scope, track));
    }

    private void fillAddActions(ContextMenuManager menu)
    {
        VariableTracks store = this.currentStore();

        if (store != null)
        {
            menu.action(Icons.ADD, UIKeys.FILM_VARIABLES_ADD, () -> this.actions.add(store, VariableKind.FLOAT));
        }
    }

    /* Rendering */

    @Override
    public void render(UIContext context)
    {
        this.sync();
        this.syncInspector();
        this.sweepIssues();

        super.render(context);

        this.renderEmptyState(context);
    }

    /** The side inspector takes room from the timeline only while a key is picked. */
    private void syncInspector()
    {
        boolean shown = !this.external && this.editor.getEditPanel() != null;

        if (shown == this.inspectorShown)
        {
            return;
        }

        this.inspectorShown = shown;
        this.inspector.setVisible(shown && this.isVisible());
        this.editor.relative(this).x(0).y(0).w(1F, shown ? -INSPECTOR_WIDTH : 0).h(1F);
        this.resize();
    }

    /** Over the graph only: the label column stays so the tabs and the add button keep working. */
    private void renderEmptyState(UIContext context)
    {
        VariableTracks store = this.currentStore();

        if (store != null && !store.isEmpty())
        {
            return;
        }

        Area graph = this.editor.view.graphArea;

        if (graph == null || graph.w < 40 || graph.h < 40)
        {
            return;
        }

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, graph);
        }
        else
        {
            graph.render(context.batcher, BBSSettings.surfaceLight());
        }

        IKey hint = store == null ? UIKeys.FILM_VARIABLES_NO_REPLAY : UIKeys.FILM_VARIABLES_EMPTY;
        FontRenderer font = context.batcher.getFont();
        List<String> lines = font.wrap(hint.get(), Math.max(40, graph.w - 24));

        if (lines == null || lines.isEmpty())
        {
            return;
        }

        lines = lines.subList(0, Math.min(lines.size(), HINT_MAX_LINES));

        int lineStep = font.getHeight() + HINT_LINE_GAP;
        int textHeight = lines.size() * lineStep - HINT_LINE_GAP;
        int iconHalf = 8;
        int top = graph.my() - (iconHalf * 2 + HINT_ICON_GAP + textHeight) / 2;

        context.batcher.icon(UIVariableScopeBar.icon(this.scope), Colors.setA(Colors.WHITE, 0.18F), graph.mx(), top + iconHalf, 0.5F, 0.5F);

        int y = top + iconHalf * 2 + HINT_ICON_GAP;

        for (String line : lines)
        {
            context.batcher.textShadow(line, graph.mx() - font.getWidth(line) / 2, y, Colors.setA(Colors.WHITE, 0.35F));
            y += lineStep;
        }
    }
}
