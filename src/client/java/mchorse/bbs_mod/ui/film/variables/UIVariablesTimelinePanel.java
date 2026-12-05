package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.variables.VariableDropZones;
import mchorse.bbs_mod.film.variables.VariableKind;
import mchorse.bbs_mod.film.variables.VariableScope;
import mchorse.bbs_mod.film.variables.VariableTrack;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.film.toolbar.TimelineToolbarHost;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarSection;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.TimelineChrome;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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
    /** Where the widgets of the panel live: the panel itself, or the room a toolbar leaves. */
    private UIElement body = this;
    private TimelineToolbarHost toolbar;

    private final List<VariableTrack> tracks = new ArrayList<>();
    private final List<UIKeyframeSheet> sheets = new ArrayList<>();

    private VariableScope scope;
    private VariableTracks lastStore;
    /** The groups and the group of each track when the sheets were arranged: a change rearranges them. */
    private String lastLayout = "";
    private List<UIKeyframeElement> arranged = List.of();
    private final Map<String, Boolean> collapsed = new HashMap<>();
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
        VariableTrackHeaderChrome chrome = new VariableTrackHeaderChrome(() -> this.sheets, this::dropTrack, this::openKindMenu, this::openGroupMenu, this::dropGroup, new VariableDropFinder(this::currentStore, () -> this.editor.view));

        chrome.setGroupLock(this::toggleGroupLock);
        this.editor.view.trackHeaderChrome(chrome);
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

    public void mountToolbar(String dockId, List<ToolbarSection> sections)
    {
        this.toolbar = new TimelineToolbarHost(this, dockId, sections);
        this.body = this.toolbar.getContent();

        for (UIElement element : new UIElement[] {this.editor, this.scopeBar, this.addButton, this.issuesButton, this.inspector})
        {
            if (element.getParent() == this)
            {
                element.removeFromParent();
                this.body.add(element);
            }
        }

        this.inspector.relative(this.body);
        this.editor.relative(this.body);
        this.layoutChrome();
    }

    public UIKeyframes getKeyframes()
    {
        return this.editor.view;
    }

    public boolean canAddVariable()
    {
        return this.currentStore() != null;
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

        this.scopeBar.relative(this.body).x(0).y(0).w(bar).h(TimelineChrome.HEADER_HEIGHT);
        this.issuesButton.relative(this.body).x(bar).y(0).w(ADD_WIDTH).h(TimelineChrome.HEADER_HEIGHT);
        this.addButton.relative(this.body).x(labelWidth - ADD_WIDTH).y(0).w(ADD_WIDTH).h(TimelineChrome.HEADER_HEIGHT);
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

        if (store != this.lastStore || !this.sameTracks(list) || !layoutKey(store, list).equals(this.lastLayout))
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

        this.arrange(store);

        if (fresh && !list.isEmpty())
        {
            view.resetView();
        }

        this.lastStore = store;
        this.lastLayout = layoutKey(store, list);
    }

    /** The groups of the store and the group of every track, as one text to compare. */
    private static String layoutKey(VariableTracks store, List<VariableTrack> list)
    {
        if (store == null)
        {
            return "";
        }

        StringBuilder key = new StringBuilder(String.join("\u0001", store.allGroups())).append(store.groups.toData()).append('\u0002');

        for (VariableTrack track : list)
        {
            key.append(track.group.get()).append('\u0001');
        }

        return key.toString();
    }

    /**
     * Puts the sheets in their groups: the tracks with no group at the root, then one foldable row per group of the author (empty
     * ones included). The fold state of each group is kept across rebuilds.
     */
    private void arrange(VariableTracks store)
    {
        for (UIKeyframeElement element : this.arranged)
        {
            if (element instanceof VariableGroupHeader header)
            {
                this.collapsed.put(header.id(), header.collapsed);
            }
        }

        Map<String, VariableGroupHeader> headers = new LinkedHashMap<>();

        if (store != null)
        {
            for (String name : store.allGroups())
            {
                headers.put(name, new VariableGroupHeader(name, IKey.constant(name), store.groupColor(name), store.groupLocked(name), this.collapsed.getOrDefault(VariableGroupHeader.PREFIX + name, false)));
            }
        }

        /* The root holds the tracks with no group and the groups, in the order the store says */
        Map<VariableTrack, UIKeyframeSheet> bySheet = new IdentityHashMap<>();
        List<UIKeyframeElement> elements = new ArrayList<>();

        for (int i = 0; i < this.tracks.size(); i++)
        {
            VariableGroupHeader header = headers.get(this.tracks.get(i).group.get());

            if (header != null)
            {
                header.add(this.sheets.get(i));
            }

            bySheet.put(this.tracks.get(i), this.sheets.get(i));
        }

        for (VariableTracks.RootItem item : store == null ? List.<VariableTracks.RootItem>of() : store.rootOrder())
        {
            elements.add(item.track() == null ? headers.get(item.group()) : bySheet.get(item.track()));
        }
        this.arranged = elements;
        this.editor.view.getDopeSheet().replaceElements(elements);
    }

    /** The row under a mouse y: a track or a group. */
    private UIKeyframeElement elementAt(int mouseY)
    {
        UIKeyframeDopeSheet sheet = this.editor.view.getDopeSheet();

        return this.find(sheet.getElements(), mouseY, new int[] {sheet.getDopeSheetY()}, (int) sheet.getTrackHeight());
    }

    private UIKeyframeElement find(List<UIKeyframeElement> elements, int mouseY, int[] y, int height)
    {
        for (UIKeyframeElement element : elements)
        {
            if (mouseY >= y[0] && mouseY < y[0] + height)
            {
                return element;
            }

            y[0] += height;

            if (element instanceof UIKeyframeGroup group)
            {
                UIKeyframeElement inside = this.find(group.getVisibleChildren(), mouseY, y, height);

                if (inside != null)
                {
                    return inside;
                }
            }
        }

        return null;
    }

    /** The name the track is listed by; an integer or boolean track says so (the kind is technical, not a sentence). */
    private static String title(VariableTrack track)
    {
        switch (track.getKind())
        {
            case INT:
                return track.getDisplayLabel() + " (int)";
            case BOOL:
                return track.getDisplayLabel() + " (bool)";
            default:
                return track.getDisplayLabel();
        }
    }

    private VariableTrack trackOf(UIKeyframeSheet sheet)
    {
        int index = sheet == null ? -1 : this.sheets.indexOf(sheet);

        return index < 0 ? null : this.tracks.get(index);
    }

    /**
     * A track dropped on a zone of the timeline: a gap of the root or of a group (also the end of a group, when it is dropped on the
     * group row). One undo step.
     */
    private void dropTrack(int from, VariableDropZones.Zone zone)
    {
        VariableTracks store = this.currentStore();

        if (store != null && from >= 0 && from < this.tracks.size())
        {
            store.insertTrack(this.tracks.get(from), zone.group(), zone.gap());
        }
    }

    /** A group dropped on a gap of the root. One undo step. */
    private void dropGroup(VariableGroupHeader group, VariableDropZones.Zone zone)
    {
        VariableTracks store = this.currentStore();

        if (store != null)
        {
            store.insertGroup(group.name, zone.gap());
        }
    }

    /** The padlock button of a group: locks it or unlocks it. One undo step. */
    private void toggleGroupLock(VariableGroupHeader header)
    {
        VariableTracks store = this.currentStore();

        if (store != null)
        {
            store.setGroupLocked(header.name, !header.locked);
        }
    }

    /** The menu of a group, from its button. */
    private void openGroupMenu(VariableGroupHeader header)
    {
        VariableTracks store = this.currentStore();

        if (store == null)
        {
            return;
        }

        this.getContext().replaceContextMenu((menu) -> this.fillGroupActions(menu, store, header));
    }

    /** Rename, color and remove a group. */
    private void fillGroupActions(ContextMenuManager menu, VariableTracks store, VariableGroupHeader header)
    {
        menu.action(Icons.EDIT, UIKeys.FILM_VARIABLES_RENAME_GROUP, () -> this.actions.renameGroup(store, header.name, header.title.get()));
        menu.action(Icons.COLOR, UIKeys.FILM_VARIABLES_COLOR, () -> this.actions.colorGroup(store, header.name, header.color));
        menu.action(Icons.REMOVE, UIKeys.FILM_VARIABLES_REMOVE_GROUP, Colors.RED, () -> this.actions.removeGroup(store, this.scope, header.name));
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
    public void addVariable()
    {
        VariableTracks store = this.currentStore();

        if (store != null)
        {
            this.actions.add(store, VariableKind.FLOAT, "");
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
        switch (kind)
        {
            case INT:
                return UIKeys.FILM_VARIABLES_KIND_INT;
            case BOOL:
                return UIKeys.FILM_VARIABLES_KIND_BOOL;
            default:
                return UIKeys.FILM_VARIABLES_KIND_FLOAT;
        }
    }

    private void fillContextMenu(ContextMenuManager menu)
    {
        VariableTracks store = this.currentStore();

        if (store == null)
        {
            return;
        }

        UIKeyframeElement hit = this.elementAt(this.getContext().mouseY);
        VariableTrack track = hit instanceof UIKeyframeSheet sheet ? this.trackOf(sheet) : null;

        /* A variable is created where the menu was opened: in the group of the row, or at the root */
        String addGroup = hit instanceof VariableGroupHeader header ? header.name : track == null ? "" : track.group.get();

        this.fillAddActions(menu, addGroup);

        if (hit instanceof VariableGroupHeader header)
        {
            this.fillGroupActions(menu, store, header);
        }

        if (track == null)
        {
            return;
        }

        for (String group : store.allGroups())
        {
            if (!group.equals(track.group.get()) && !store.groupLocked(group) && !store.groupLocked(track.group.get()))
            {
                menu.action(Icons.FOLDER, UIKeys.FILM_VARIABLES_MOVE_TO_GROUP.format(group), () -> store.setTrackGroup(track, group));
            }
        }

        if (!track.group.get().isEmpty() && !store.groupLocked(track.group.get()))
        {
            menu.action(Icons.FOLDER, UIKeys.FILM_VARIABLES_UNGROUP, () -> store.setTrackGroup(track, ""));
        }

        menu.action(Icons.EDIT, UIKeys.FILM_VARIABLES_RENAME, () -> this.actions.rename(store, this.scope, track));
        menu.action(Icons.COLOR, UIKeys.FILM_VARIABLES_COLOR, () -> this.actions.color(track));
        menu.action(Icons.COPY, UIKeys.FILM_VARIABLES_COPY_NAME, () -> this.actions.copyName(this.scope, track));
        menu.action(Icons.REMOVE, UIKeys.FILM_VARIABLES_REMOVE, Colors.RED, () -> this.actions.remove(store, this.scope, track));
    }

    private void fillAddActions(ContextMenuManager menu, String group)
    {
        VariableTracks store = this.currentStore();

        if (store != null)
        {
            /* Below the default order, so they are listed above the entries of the keyframes */
            menu.action(Icons.ADD, UIKeys.FILM_VARIABLES_ADD, () -> this.actions.add(store, VariableKind.FLOAT, group)).order(-2);
            menu.action(Icons.FOLDER, UIKeys.FILM_VARIABLES_ADD_GROUP, () -> this.actions.addGroup(store)).order(-2);
        }
    }

    /* Rendering */

    @Override
    public void render(UIContext context)
    {
        this.sync();
        this.syncInspector();
        this.sweepIssues();

        if (this.toolbar == null)
        {
            super.render(context);
        }
        else
        {
            this.toolbar.render(context, () -> UIVariablesTimelinePanel.super.render(context));
        }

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
        this.editor.relative(this.body).x(0).y(0).w(1F, shown ? -INSPECTOR_WIDTH : 0).h(1F);
        this.resize();
    }

    /** Over the graph only: the label column stays so the tabs and the add button keep working. */
    private void renderEmptyState(UIContext context)
    {
        VariableTracks store = this.currentStore();

        if (store != null && (!store.isEmpty() || !store.allGroups().isEmpty()))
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
