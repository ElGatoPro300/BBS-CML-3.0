package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.ik.IKReaches;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierLimbTreeFiller;
import mchorse.bbs_mod.settings.values.ui.ValueTimelineToolbarDocks;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.film.toolbar.TimelineToolbarHost;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeTrackLayout;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class UIReplaysEditor extends UIElement {

    private static final Map<String, Icon> ICONS = new HashMap<>();
    private static String lastFilm = "";
    private static int lastReplay;

    public UIReplaysListPanel replaysList;
    public UIReplayPropertiesPanel replayProperties;

    public UIElement iconBar;
    private TimelineToolbarHost toolbarHost;
    private ReplayCategory category = ReplayCategory.PLAYER;

    /* Keyframes */
    public UIKeyframeEditor keyframeEditor;

    /* Clips */
    private final UIFilmPanel filmPanel;
    private final boolean povOnly;
    private Film film;
    private Replay replay;
    private boolean timelineVisible = true;
    private boolean propertiesVisible = true;
    private Set<String> keys = new LinkedHashSet<>();
    private final Map<String, IKey> filterLabels = new HashMap<>();
    private final Map<String, Set<String>> expandedPoseTabsByReplay = new HashMap<>();
    private final Map<String, Map<String, Boolean>> collapsedTrackGroupsByReplay = new HashMap<>();
    /** The emitter of a Particle group that each replay shows, by replay id: a form that is put back (a closed form editor, an undo) starts with none. */
    private final Map<String, String> shownEmitterByReplay = new HashMap<>();
    private List<UIKeyframeElement> trackElements = Collections.emptyList();
    private Replay trackReplay;
    private boolean trackPov;
    private Set<String> trackParentIds = Collections.emptySet();

    public enum ReplayCategory {
        ALL(
                Icons.LIST,
                L10n.lang("bbs.ui.film.replays.category.all"),
                L10n.lang("bbs.ui.film.replays.category.all.tooltip")
        ),
        PLAYER(
                Icons.PLAYER,
                L10n.lang("bbs.ui.film.replays.category.player"),
                L10n.lang("bbs.ui.film.replays.category.player.tooltip")
        ),
        ACTIONS(
                Icons.CONVERT,
                L10n.lang("bbs.ui.film.replays.category.actions"),
                L10n.lang("bbs.ui.film.replays.category.actions.tooltip")
        ),
        MODEL(
                Icons.BLOCK,
                L10n.lang("bbs.ui.film.replays.category.model"),
                L10n.lang("bbs.ui.film.replays.category.model.tooltip")
        ),
        POSE(
                Icons.POSE,
                L10n.lang("bbs.ui.film.replays.category.pose"),
                L10n.lang("bbs.ui.film.replays.category.pose.tooltip")
        ),
        POV(ALL.icon, ALL.label, ALL.tooltip),
        POV_HAND(Icons.POSE, UIKeys.POV_HANDS, UIKeys.POV_HANDS),
        POV_HUD(Icons.HEART, UIKeys.HOTBAR.get("recorded_hud"), UIKeys.HOTBAR.get("recorded_hud")),
        POV_BODY_PARTS(Icons.BLOCK, UIKeys.FORMS_EDITOR_BODY_PART, UIKeys.FORMS_EDITOR_BODY_PART),
        POV_ACTIONS(Icons.CONVERT, UIKeys.FORMS_EDITORS_ACTIONS_TITLE, UIKeys.FORMS_EDITORS_ACTIONS_TITLE);

        public final Icon icon;
        public final IKey label;
        public final IKey tooltip;

        private ReplayCategory(Icon icon, IKey label, IKey tooltip) {
            this.icon = icon;
            this.label = label;
            this.tooltip = tooltip;
        }

        public boolean isPov()
        {
            return this.ordinal() >= POV.ordinal();
        }
    }

    static {

        ICONS.put("x", Icons.X);
        ICONS.put("y", Icons.Y);
        ICONS.put("z", Icons.Z);

        ICONS.put("pitch", Icons.VERTICAL);
        ICONS.put("headYaw", Icons.HORIZONTAL);

        ICONS.put("visible", Icons.VISIBLE);
        ICONS.put("texture", Icons.MATERIAL);
        ICONS.put("pose", Icons.POSE);
        ICONS.put("transform", Icons.ALL_DIRECTIONS);
        ICONS.put(PathPointTracks.CHANNEL, Icons.CURVES);
        ICONS.put("path_progress", Icons.CURVES);
        ICONS.put(IKReaches.TRACK, Icons.LIMB);
        ICONS.put("color", Icons.BUCKET);
        ICONS.put("lighting", Icons.LIGHT);
        ICONS.put("actions", Icons.CONVERT);
        ICONS.put("shape_keys", Icons.HEART_ALT);
        ICONS.put("text", Icons.FONT);

        ICONS.put("stick_lx", Icons.LEFT_STICK);
        ICONS.put("stick_rx", Icons.RIGHT_STICK);
        ICONS.put("trigger_l", Icons.TRIGGER);
        ICONS.put("extra1_x", Icons.CURVES);
        ICONS.put("extra2_x", Icons.CURVES);
        ICONS.put("item_main_hand", Icons.LIMB);

        ICONS.put("user1", Icons.PARTICLE);

        ICONS.put("paused", Icons.TIME);
        ICONS.put("frequency", Icons.STOPWATCH);
        ICONS.put("count", Icons.BUCKET);

        ICONS.put("settings", Icons.GEAR);
    }

    public static Icon getIcon(String key) {
        String topLevel = StringUtils.fileName(key);

        return ICONS.getOrDefault(topLevel, Icons.NONE);
    }

    public static int getColor(String key)
    {
        return KeyframeTrackCatalog.color(key);
    }

    public static boolean renderBackground(
        UIContext context,
        UIKeyframes keyframes,
        Clips camera,
        int clipOffset
    )
    {
        return ReplayKeyframeContextAndBg.renderBackground(context, keyframes, camera, clipOffset);
    }

    public UIReplaysEditor(UIFilmPanel filmPanel)
    {
        this(filmPanel, false);
    }

    public UIReplaysEditor(UIFilmPanel filmPanel, boolean povOnly)
    {
        this.filmPanel = filmPanel;
        this.povOnly = povOnly;

        if (!povOnly)
        {
            this.replayProperties = new UIReplayPropertiesPanel(filmPanel);
            this.replaysList = new UIReplaysListPanel(filmPanel, (l) -> this.setReplay(l.isEmpty() ? null : l.get(0), false, false), this.replayProperties.getFormConsumer());
            this.replayProperties.attachReplayList(this.replaysList.replays);
        }

        this.iconBar = new UIReplayCategoryBar(this::getCategory, this::setCategory, povOnly);
        this.toolbarHost = new TimelineToolbarHost(this, ValueTimelineToolbarDocks.REPLAY,
            ReplayToolbarSections.build(this, filmPanel, this.keys, this.filterLabels));
        this.iconBar.relative(this.toolbarHost.getContent()).x(0).y(0).w(this.getLabelWidth()).h(20);

        this.setCategory(povOnly ? ReplayCategory.POV : ReplayCategory.ALL);

        List<KeyCombo> categoryKeys = List.of(Keys.REPLAYS_TAB_1, Keys.REPLAYS_TAB_2, Keys.REPLAYS_TAB_3,
            Keys.REPLAYS_TAB_4, Keys.REPLAYS_TAB_5);
        for (int i = 0; i < categoryKeys.size(); i++)
        {
            int index = i;
            this.keys().register(categoryKeys.get(i), () -> this.pickCategory(index))
                .label(() -> UIReplayCategoryBar.categories(this.povOnly).get(index).label.get())
                .category(UIKeys.FILM_REPLAY_TITLE);
        }
        this.keys()
                .register(Keys.REPLAYS_CYCLE_TAB, this::cycleCategory)
                .category(UIKeys.FILM_REPLAY_TITLE);

        this.toolbarHost.getContent().add(this.iconBar);
        this.markContainer();
    }

    public boolean isPovOnly()
    {
        return this.povOnly;
    }

    private void pickCategory(int index)
    {
        List<ReplayCategory> values = UIReplayCategoryBar.categories(this.povOnly);
        this.setCategory(values.get(index));
    }

    private void cycleCategory()
    {
        List<ReplayCategory> values = UIReplayCategoryBar.categories(this.povOnly);
        int direction = Window.isShiftPressed() ? -1 : 1;
        int index = MathUtils.cycler(values.indexOf(this.category) + direction, 0, values.size() - 1);

        this.setCategory(values.get(index));
    }

    public void setCategory(ReplayCategory c)
    {
        if (c == null || c.isPov() != this.povOnly)
        {
            c = this.povOnly ? ReplayCategory.POV : ReplayCategory.ALL;
        }

        this.category = c;
        this.filmPanel.syncActionEditorClips();
        this.updateChannelsList();
    }

    public ReplayCategory getCategory() {
        return this.category;
    }

    public void pickPlayerCategory()
    {
        if (this.category != ReplayCategory.PLAYER)
        {
            this.setCategory(ReplayCategory.PLAYER);
        }
    }

    private int getLabelWidth() {
        return this.keyframeEditor != null ? this.keyframeEditor.view.getLabelWidth() : UIKeyframes.LABEL_WIDTH_DEFAULT;
    }

    public void setFilm(Film film) {
        this.savePoseTabState(this.replay);
        this.expandedPoseTabsByReplay.clear();
        this.collapsedTrackGroupsByReplay.clear();
        this.shownEmitterByReplay.clear();
        this.trackReplay = null;
        this.film = film;

        if (!this.povOnly)
        {
            this.filmPanel.getController().orbit.clearReplayStates();
        }

        if (film != null && !this.povOnly) {
            List<Replay> replays = film.replays.getList();
            int index = film.getId().equals(lastFilm) ? lastReplay : 0;

            if (!CollectionUtils.inRange(replays, index)) {
                index = 0;
            }

            this.replaysList.replays.refreshReplayList();
            this.setReplay(replays.isEmpty() ? null : replays.get(index), true, false);
        }
        else if (!this.povOnly)
        {
            this.replay = null;

            if (this.filmPanel.povEditor != null)
            {
                this.filmPanel.povEditor.syncFromPrimary(null, null);
            }
        }
        else
        {
            this.updateChannelsList();
        }
    }

    public void syncFromPrimary(Film film, Replay replay)
    {
        if (!this.povOnly)
        {
            return;
        }

        if (this.film != film)
        {
            this.savePoseTabState(this.replay);
            this.expandedPoseTabsByReplay.clear();
            this.collapsedTrackGroupsByReplay.clear();
            this.shownEmitterByReplay.clear();
            this.trackReplay = null;
            this.film = film;
        }
        else
        {
            this.savePoseTabState(this.replay);
        }

        this.replay = replay;
        this.updateChannelsList();
    }

    public Replay getReplay() {
        return this.replay;
    }

    public void setReplay(Replay replay) {
        this.setReplay(replay, true, false);
    }

    public void setReplay(Replay replay, boolean select, boolean resetOrbit) {
        if (this.povOnly)
        {
            this.syncFromPrimary(this.film, replay);

            return;
        }

        this.savePoseTabState(this.replay);
        Replay previousReplay = this.replay;

        this.filmPanel.getController().orbit.saveReplayState(previousReplay);

        /* The orbit camera glides to the new replay when it is the one in use */
        Camera glideFrom = null;

        if (replay != null && replay != previousReplay
            && this.filmPanel.getController().getPovMode() == UIFilmController.CAMERA_MODE_ORBIT
            && this.filmPanel.getController().orbit.enabled)
        {
            glideFrom = new Camera();
            glideFrom.copy(this.filmPanel.getCamera());
        }

        this.replay = replay;

        if (resetOrbit) {
            this.filmPanel.getController().orbit.reset();
        }
        else
        {
            this.filmPanel.getController().orbit.restoreReplayState(replay, true);
        }

        this.filmPanel.getController().orbit.animateFrom(glideFrom);

        this.replayProperties.setReplay(replay);
        this.filmPanel.syncActionEditorClips();
        this.updateChannelsList();

        if (this.filmPanel.povEditor != null)
        {
            this.filmPanel.povEditor.syncFromPrimary(this.film, replay);
        }

        this.filmPanel.getController().handEditor.updateCamera();

        if (select && replay != null) {
            this.replaysList.replays.scrollToReplay(replay);
        }

        Film film = this.filmPanel.getData();

        if (replay != previousReplay && film != null && film.getId() != null && !film.getId().isEmpty())
        {
            int idx = replay == null ? -1 : film.replays.getList().indexOf(replay);

            CollabFilmClientNetwork.sendReplaySelection(film.getId(), idx);
        }
    }

    public void moveReplay(double x, double y, double z) {
        if (this.replay != null) {
            int cursor = this.filmPanel.getCursor();

            this.replay.keyframes.x.insert(cursor, x);
            this.replay.keyframes.y.insert(cursor, y);
            this.replay.keyframes.z.insert(cursor, z);
        }
    }

    public void updateChannelsList() {
        if (this.trackReplay == this.replay)
        {
            this.savePoseTabState(this.replay);
        }

        UIKeyframes lastEditor = this.keyframeEditor != null ? this.keyframeEditor.view : null;

        if (this.keyframeEditor != null) {
            this.keyframeEditor.removeFromParent();
            this.keyframeEditor = null;
        }

        if (this.replay == null) {
            return;
        }

        ParticleEmitterTrackRow.restore(this.shownEmitterByReplay, this.replay);

        ReplayChannelSheetBuilder.Result built = ReplayChannelSheetBuilder.build(this.replay, this.category);
        List<UIKeyframeSheet> sheets = built.sheets;
        Map<UIKeyframeSheet, List<UIKeyframeSheet>> poseTabs = built.poseTabs;
        Map<UIKeyframeSheet, TreeGuides.Meta> poseTabMetas = built.poseTabMetas;

        this.keys.clear();
        this.keys.addAll(ReplayChannelSheetBuilder.collectFilterKeys(sheets));
        this.filterLabels.clear();
        if (this.category.isPov())
        {
            for (UIKeyframeSheet sheet : sheets)
            {
                this.filterLabels.put(ReplayChannelSheetBuilder.filterKey(sheet), sheet.title);
            }
        }
        else
        {
            ParticleEmitterTrackRow.labelFilters(sheets, this.filterLabels);
            /* The tracks of the points are hidden all together */
            this.filterLabels.put(PathPointTracks.CHANNEL, UIKeys.FORMS_PATH_POINTS);
        }

        ReplayChannelSheetBuilder.applyDisabledFilter(sheets, BBSSettings.disabledSheets.get());
        ReplayTrackActions.applyStyles(this.replay, sheets);
        ReplayChannelSheetBuilder.markFormSeparators(sheets);

        if (!sheets.isEmpty()) {
            this.keyframeEditor = new UIKeyframeEditor(consumer
                    -> new UIFilmKeyframes(this.filmPanel.cameraEditor, consumer).absolute()
            )
                    .target(this.filmPanel.editArea)
                    .editPanelTopOffset(this.filmPanel::getEditPanelTopOffsetPx)
                    .pickListener(this.filmPanel::focusInspectorTab);
            this.keyframeEditor.relative(this.toolbarHost.getContent()).x(0).y(0).w(1F).h(1F);
            this.keyframeEditor.setUndoId(this.povOnly ? "pov_keyframe_editor" : "replay_keyframe_editor");
            this.keyframeEditor.setTimelineVisible(this.timelineVisible);
            this.keyframeEditor.setPropertiesVisible(this.propertiesVisible);

            /* Update iconBar width to match label width */
            int labelWidth = this.keyframeEditor.view.getLabelWidth();
            this.iconBar.relative(this.toolbarHost.getContent()).x(0).y(0).w(labelWidth).h(20);
            this.iconBar.resize();

            /* Reset */
            if (lastEditor != null) {
                this.keyframeEditor.view.copyViewport(lastEditor);
                this.keyframeEditor.view.anchorKeepWorld = lastEditor.anchorKeepWorld;
            }

            this.keyframeEditor.view.backgroundRenderer(context ->
            {
                UIKeyframes view = this.keyframeEditor.view;

                renderBackground(context, view, this.film.camera, 0);
                ReplayKeyframeContextAndBg.renderClipPreviewOverlay(context, view, this.filmPanel.cameraEditor);
            });
            this.keyframeEditor.view.duration(() -> this.film.camera.calculateDuration());
            this.keyframeEditor.view.trackPickHandler(sheet ->
                this.filmPanel.modifierTrackPick.tryPick(sheet)
            );
            this.keyframeEditor.view.trackPickHighlight(sheet ->
                this.filmPanel.modifierTrackPick.shouldHighlight(sheet)
            );
            this.keyframeEditor.view.trackPickActive(() ->
                this.filmPanel.modifierTrackPick.isActive()
            );
            this.keyframeEditor.view.trackPickCancel(this.filmPanel.modifierTrackPick::cancel);
            this.keyframeEditor.view.groupCollapseListener(this::keepGroupFold);
            this.keyframeEditor.view.context(menu ->
                ReplayKeyframeContextAndBg.populateContextMenu(this, this.filmPanel, menu, this.keys, this.filterLabels)
            );

            Map<String, Boolean> collapsed = NbtTrackRow.folds(this.collapsedTrackGroupsByReplay.getOrDefault(
                this.trackGroupStateKey(this.replay, this.category.isPov()), this.trackGroupDefaults()), this.trackGroupDefaults(), this.replay);
            this.trackElements = this.category == ReplayCategory.ACTIONS
                ? ReplayActionTrackLayout.arrange(sheets, poseTabs, poseTabMetas,
                    collapsed)
                : UIKeyframeTrackLayout.arrange(sheets, collapsed);
            NbtTrackRow.add(this.trackElements, collapsed, this, this.filmPanel, this.replay, this.category);
            ParticleEmitterTrackRow.add(this.trackElements, collapsed, this, this.shownEmitterByReplay, this.replay, this.category);
            ParticleStreamTrackRow.add(this.trackElements, collapsed, this, this.replay, this.category);
            PathPointTrackRow.add(this.trackElements, this);
            this.trackReplay = this.replay;
            this.trackPov = this.category.isPov();
            this.trackParentIds = new HashSet<>();

            for (UIKeyframeSheet parent : poseTabs.keySet())
            {
                this.trackParentIds.add(parent.id);
            }

            for (UIKeyframeElement element : this.trackElements)
            {
                this.keyframeEditor.view.addElement(element);
            }

            Set<String> expandedPoseIds = this.expandedPoseTabsByReplay.getOrDefault(
                this.replay == null ? "" : this.replay.getId(),
                Collections.emptySet()
            );
            this.keyframeEditor.view.getDopeSheet().configurePoseTabs(poseTabs, poseTabMetas, expandedPoseIds);
            this.keyframeEditor.view.getDopeSheet().configurePoseEye(this::hasHiddenBones, this::showsHiddenBones, this::toggleHiddenBones);
            this.keyframeEditor.view.getDopeSheet().poseTree.restore(collapsed);

            this.toolbarHost.getContent().add(this.keyframeEditor);
            /* Icon bar on top so it overlays the track names column (left labelWidth pixels) */
            if (this.iconBar.getParent() != null) {
                this.iconBar.removeFromParent();
            }
            this.toolbarHost.getContent().add(this.iconBar);
        }

        this.resize();

        if (this.keyframeEditor != null && lastEditor == null) {
            this.keyframeEditor.view.resetView();
        }
    }

    /** Whether the form of a pose track hides bones of its model, which is what the eye of the track is for. */
    private boolean hasHiddenBones(UIKeyframeSheet sheet)
    {
        Form form = sheet.property == null ? null : FormUtils.getForm(sheet.property);
        ModelInstance model = ModifierLimbTreeFiller.modelOf(form);

        return model != null && !model.getEffectiveDisabledBones().isEmpty();
    }

    private boolean showsHiddenBones(UIKeyframeSheet sheet)
    {
        return this.replay != null && this.replay.shownHiddenBones.get().contains(sheet.id);
    }

    /** Lists the tracks of the hidden bones of a pose track, or stops listing them; the choice is saved with the film. */
    private void toggleHiddenBones(UIKeyframeSheet sheet)
    {
        if (this.replay == null)
        {
            return;
        }

        Set<String> shown = new HashSet<>(this.replay.shownHiddenBones.get());

        if (!shown.remove(sheet.id))
        {
            shown.add(sheet.id);
        }

        this.replay.shownHiddenBones.set(shown);
        this.updateChannelsList();
    }

    private void savePoseTabState(Replay replay)
    {
        if (replay == null || this.keyframeEditor == null)
        {
            return;
        }

        Set<String> expanded = new HashSet<>(this.expandedPoseTabsByReplay.getOrDefault(replay.getId(), Collections.emptySet()));

        expanded.removeAll(this.trackParentIds);
        expanded.addAll(this.keyframeEditor.view.getDopeSheet().getExpandedPoseTabIds());
        this.expandedPoseTabsByReplay.put(replay.getId(), expanded);
        Map<String, Boolean> collapsed = this.collapsedTrackGroupsByReplay.computeIfAbsent(
            this.trackGroupStateKey(replay, this.trackPov), id -> new HashMap<>());

        UIKeyframeTrackLayout.remember(this.trackElements, collapsed);
        this.keyframeEditor.view.getDopeSheet().poseTree.remember(collapsed);

        for (UIKeyframeElement element : this.trackElements)
        {
            if (element instanceof ReplayActionTrackLayout.ActionGroup group)
            {
                collapsed.put(group.id, group.collapsed);
            }
        }
    }

    /** Keeps the fold of a group across films and worlds; the group of a body part is of one form only, so it is left out. */
    private void keepGroupFold(UIKeyframeGroup group)
    {
        if (group instanceof UIKeyframeTrackLayout.TrackGroup track && !track.id.startsWith("body:") && BBSSettings.editorLayoutSettings != null)
        {
            BBSSettings.editorLayoutSettings.setTrackGroupFolded(track.id, track.collapsed);
        }
    }

    /** What the groups of tracks fold to in a replay the user has not folded anything in: what a layout preset gave their kind. */
    private Map<String, Boolean> trackGroupDefaults()
    {
        return BBSSettings.editorLayoutSettings == null ? Collections.emptyMap() : BBSSettings.editorLayoutSettings.getTrackGroupRoles();
    }

    /**
     * The groups of tracks that are folded in the replay on screen that a layout preset can carry: the ones with a name of a kind of
     * track, not the ones of a body part, whose id is of one form of one film.
     */
    public Map<String, Boolean> portableTrackGroupFolds()
    {
        Map<String, Boolean> folds = new HashMap<>(this.trackGroupDefaults());

        if (this.replay != null && this.keyframeEditor != null)
        {
            this.savePoseTabState(this.replay);
            folds.putAll(this.collapsedTrackGroupsByReplay.getOrDefault(this.trackGroupStateKey(this.replay, this.category.isPov()), Collections.emptyMap()));
        }

        folds.keySet().removeIf((id) -> id.contains("/") || id.length() == 36 && id.indexOf('-') == 8);
        folds.values().removeIf((folded) -> !folded);

        /* The NBT group folds by itself in some replays: only a fold the user chose goes into a preset */
        folds.remove(UIKeyframeTrackLayout.NBT_GROUP);

        if (Boolean.TRUE.equals(this.trackGroupDefaults().get(UIKeyframeTrackLayout.NBT_GROUP)))
        {
            folds.put(UIKeyframeTrackLayout.NBT_GROUP, true);
        }

        return folds;
    }

    /** Puts the folds of a layout preset on the replays this editor has seen, over what was there, and draws the tracks again. */
    public void applyTrackGroupFolds(Map<String, Boolean> folds)
    {
        for (Map<String, Boolean> state : this.collapsedTrackGroupsByReplay.values())
        {
            state.keySet().removeAll(folds.keySet());
            state.putAll(folds);
        }

        if (this.replay != null && this.keyframeEditor != null)
        {
            this.collapsedTrackGroupsByReplay.computeIfAbsent(this.trackGroupStateKey(this.replay, this.category.isPov()), (id) -> new HashMap<>()).putAll(folds);
            this.updateChannelsList();
        }
    }

    private String trackGroupStateKey(Replay replay, boolean pov)
    {
        return pov ? "pov/" + replay.getId() : replay.getId();
    }

    /**
     * Re-applies keyframe parameters panel position (e.g. after layout lock
     * toggle).
     */
    public void refreshEditPanelOffset() {
        if (this.keyframeEditor != null) {
            this.keyframeEditor.refreshEditPanelOffset();
        }

        if (this.replaysList != null)
        {
            this.replaysList.refreshEditPanelOffset();
        }

        if (this.replayProperties != null)
        {
            this.replayProperties.refreshEditPanelOffset();
        }
    }

    public void setTimelineVisible(boolean visible)
    {
        this.timelineVisible = visible;
        this.iconBar.setVisible(visible);
        this.toolbarHost.setTimelineVisible(visible);

        if (this.keyframeEditor != null)
        {
            this.keyframeEditor.setTimelineVisible(visible);
        }
    }

    public void setPropertiesVisible(boolean visible)
    {
        this.propertiesVisible = visible;

        if (this.keyframeEditor != null)
        {
            this.keyframeEditor.setPropertiesVisible(visible);
        }
    }

    @Override
    public void setVisible(boolean visible)
    {
        super.setVisible(visible);

        /* Keep the dope sheet with the timeline; editArea panel sync uses propertiesVisible. */
        if (this.keyframeEditor != null)
        {
            this.keyframeEditor.setVisible(visible);
        }
    }

    public void pickForm(Form form, String bone) {
        UIReplaysEditorUtils.pickForm(this.keyframeEditor, this.filmPanel, form, bone);
    }

    public boolean clickViewport(UIContext context, Area area)
    {
        return ReplayViewportInput.clickViewport(this, this.filmPanel, context, area);
    }

    public void close()
    {
        if (!this.povOnly && this.film != null)
        {
            lastFilm = this.film.getId();
            Replay r = this.getReplay();

            lastReplay = r == null ? 0 : this.film.replays.getList().indexOf(r);
        }
    }

    public void teleport()
    {
        ReplayViewportInput.teleport(this.filmPanel, this.getReplay());
    }

    @Override
    public void render(UIContext context) {
        /* Hide category bar when "edit track" overlay is open */
        this.iconBar.setVisible(
            this.timelineVisible
                && (this.keyframeEditor == null || !this.keyframeEditor.view.isEditing())
        );

        this.toolbarHost.render(context, () -> UIReplaysEditor.super.render(context));

        /* 2.2-style interaction hint card (bottom-left of Channels timeline). */
        if (this.timelineVisible && this.filmPanel.modifierTrackPick.isActive())
        {
            Area hintArea = this.keyframeEditor != null ? this.keyframeEditor.view.area : this.area;

            ModifierTrackPickVisuals.renderHint(
                context,
                hintArea,
                UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK_HINT
            );
        }
    }

    @Override
    public void resize() {
        super.resize();

        /* Update iconBar width when resizing */
        if (this.keyframeEditor != null) {
            int labelWidth = this.keyframeEditor.view.getLabelWidth();
            this.iconBar.relative(this.toolbarHost.getContent()).x(0).y(0).w(labelWidth).h(20);
            this.iconBar.resize();
        }
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        if (this.film == null || this.povOnly || this.replaysList == null)
        {
            return;
        }

        List<Integer> selection = DataStorageUtils.intListFromData(data.getList("selection"));
        List<Integer> currentIndices = this.replaysList.replays.getCurrentIndices();

        this.setReplay(
                CollectionUtils.getSafe(this.film.replays.getList(), data.getInt("replay")),
                true,
                false
        );

        currentIndices.clear();
        currentIndices.addAll(selection);
        this.replaysList.replays.update();
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        if (this.film == null || this.povOnly || this.replaysList == null)
        {
            return;
        }

        int index = this.film.replays.getList().indexOf(this.getReplay());

        data.putInt("replay", index);
        data.put(
                "selection",
                DataStorageUtils.intListToData(this.replaysList.replays.getCurrentIndices())
        );
    }
}
