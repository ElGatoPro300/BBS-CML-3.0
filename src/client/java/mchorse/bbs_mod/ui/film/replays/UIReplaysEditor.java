package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.audio.SoundBuffer;
import mchorse.bbs_mod.audio.Waveform;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.CameraUtils;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierLimbTreeFiller;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.pov.PovOverlayMenus;
import mchorse.bbs_mod.ui.film.replays.overlays.UIAnimationToPoseOverlayPanel;
import mchorse.bbs_mod.ui.film.replays.overlays.UIKeyframeSheetFilterOverlayPanel;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeTrackLayout;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.Scale;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.PlayerUtils;
import mchorse.bbs_mod.utils.RayTracing;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;

import org.joml.Vector3d;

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
    private ReplayCategory category = ReplayCategory.PLAYER;

    /* Keyframes */
    public UIKeyframeEditor keyframeEditor;

    /* Clips */
    private UIFilmPanel filmPanel;
    private Film film;
    private Replay replay;
    private boolean timelineVisible = true;
    private boolean propertiesVisible = true;
    private Set<String> keys = new LinkedHashSet<>();
    private final Map<String, IKey> filterLabels = new HashMap<>();
    private final Map<String, Set<String>> expandedPoseTabsByReplay = new HashMap<>();
    private final Map<String, Map<String, Boolean>> collapsedTrackGroupsByReplay = new HashMap<>();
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
    ) {
        if (!BBSSettings.audioWaveformVisibleInKeyframes.get()) {
            return false;
        }

        Scale scale = keyframes.getXAxis();
        boolean renderedOnce = false;

        for (Clip clip : camera.get()) {
            if (clip instanceof AudioClip audioClip) {
                Link link = audioClip.audio.get();

                if (link == null) {
                    continue;
                }

                SoundBuffer buffer = BBSModClient.getSounds().get(link, true);

                if (buffer == null || buffer.getWaveform() == null) {
                    continue;
                }

                Waveform wave = buffer.getWaveform();

                if (wave != null) {
                    int audioOffset = audioClip.offset.get();
                    float offset = audioClip.tick.get() - clipOffset;
                    int duration = Math.min((int) (wave.getDuration() * 20), clip.duration.get());

                    int x1 = (int) scale.to(offset);
                    int x2 = (int) scale.to(offset + duration);

                    wave.render(
                            context.batcher,
                            Colors.WHITE,
                            x1,
                            keyframes.area.y + 15,
                            x2 - x1,
                            20,
                            TimeUtils.toSeconds(audioOffset),
                            TimeUtils.toSeconds(audioOffset + duration)
                    );

                    renderedOnce = true;
                }
            }
        }

        return renderedOnce;
    }

    public UIReplaysEditor(UIFilmPanel filmPanel) {
        this.filmPanel = filmPanel;
        this.replayProperties = new UIReplayPropertiesPanel(filmPanel);
        this.replaysList = new UIReplaysListPanel(filmPanel, (l) -> this.setReplay(l.isEmpty() ? null : l.get(0), false, false), this.replayProperties.getFormConsumer());
        this.replayProperties.attachReplayList(this.replaysList.replays);

        this.iconBar = new UIReplayCategoryBar(this::getCategory, this::setCategory);
        this.iconBar.relative(this).x(0).y(0).w(this.getLabelWidth()).h(20);

        this.setCategory(ReplayCategory.ALL);

        List<KeyCombo> categoryKeys = List.of(Keys.REPLAYS_TAB_1, Keys.REPLAYS_TAB_2, Keys.REPLAYS_TAB_3,
            Keys.REPLAYS_TAB_4, Keys.REPLAYS_TAB_5);
        for (int i = 0; i < categoryKeys.size(); i++)
        {
            int index = i;
            this.keys().register(categoryKeys.get(i), () -> this.pickCategory(index))
                .label(() -> UIReplayCategoryBar.categories(this.category).get(index).label.get())
                .category(UIKeys.FILM_REPLAY_TITLE);
        }
        this.keys()
                .register(Keys.REPLAYS_CYCLE_TAB, this::cycleCategory)
                .category(UIKeys.FILM_REPLAY_TITLE);

        this.add(this.iconBar);
        this.markContainer();
    }

    private void pickCategory(int index)
    {
        List<ReplayCategory> values = UIReplayCategoryBar.categories(this.category);
        this.setCategory(values.get(index));
    }

    private void cycleCategory()
    {
        List<ReplayCategory> values = UIReplayCategoryBar.categories(this.category);
        int direction = Window.isShiftPressed() ? -1 : 1;
        int index = MathUtils.cycler(values.indexOf(this.category) + direction, 0, values.size() - 1);

        this.setCategory(values.get(index));
    }

    public void setCategory(ReplayCategory c) {
        boolean changedScope = this.category.isPov() != c.isPov();
        this.category = c;
        if (changedScope)
        {
            this.filmPanel.getController().handEditor.changeScope(c.isPov());
        }
        if (this.filmPanel.actionEditor != null)
        {
            this.filmPanel.actionEditor.setClips(this.replay == null ? null
                : c == ReplayCategory.POV_ACTIONS ? this.replay.pov.actions : this.replay.actions);
        }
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
        this.trackReplay = null;
        this.film = film;
        this.filmPanel.getController().orbit.clearReplayStates();

        if (film != null) {
            List<Replay> replays = film.replays.getList();
            int index = film.getId().equals(lastFilm) ? lastReplay : 0;

            if (!CollectionUtils.inRange(replays, index)) {
                index = 0;
            }

            this.replaysList.replays.refreshReplayList();
            this.setReplay(replays.isEmpty() ? null : replays.get(index), true, false);
        }
    }

    public Replay getReplay() {
        return this.replay;
    }

    public void setReplay(Replay replay) {
        this.setReplay(replay, true, false);
    }

    public void setReplay(Replay replay, boolean select, boolean resetOrbit) {
        this.savePoseTabState(this.replay);
        Replay previousReplay = this.replay;

        this.filmPanel.getController().orbit.saveReplayState(previousReplay);
        this.replay = replay;

        if (resetOrbit) {
            this.filmPanel.getController().orbit.reset();
        }
        else
        {
            this.filmPanel.getController().orbit.restoreReplayState(replay, true);
        }

        this.replayProperties.setReplay(replay);
        this.filmPanel.actionEditor.setClips(replay == null ? null
            : this.category == ReplayCategory.POV_ACTIONS ? replay.pov.actions : replay.actions);
        this.updateChannelsList();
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

        ReplayChannelSheetBuilder.applyDisabledFilter(sheets, BBSSettings.disabledSheets.get());
        ReplayChannelSheetBuilder.markFormSeparators(sheets);

        if (!sheets.isEmpty()) {
            this.keyframeEditor = new UIKeyframeEditor(consumer
                    -> new UIFilmKeyframes(this.filmPanel.cameraEditor, consumer).absolute()
            )
                    .target(this.filmPanel.editArea)
                    .editPanelTopOffset(this.filmPanel::getEditPanelTopOffsetPx);
            this.keyframeEditor.relative(this).x(0).y(0).w(1F).h(1F);
            this.keyframeEditor.setUndoId("replay_keyframe_editor");
            this.keyframeEditor.setTimelineVisible(this.timelineVisible);
            this.keyframeEditor.setPropertiesVisible(this.propertiesVisible);

            /* Update iconBar width to match label width */
            int labelWidth = this.keyframeEditor.view.getLabelWidth();
            this.iconBar.relative(this).x(0).y(0).w(labelWidth).h(20);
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

                UIClipsPanel cameraEditor = this.filmPanel.cameraEditor;
                Clip clip = cameraEditor.getClip();

                if (clip != null && BBSSettings.editorClipPreview.get())
                {
                    Scale scale = view.getXAxis();
                    float offset = clip.tick.get();
                    int duration = clip.duration.get();
                    int x1 = (int) scale.to(offset);
                    int x2 = (int) scale.to(offset + duration);

                    ClipFactoryData data = cameraEditor.clips.getFactory().getData(clip);
                    int color = data == null ? BBSSettings.primaryColor.get() : (Colors.A100 | data.color);
                    int topColor = Colors.setA(color, 0.25F);
                    int bottomColor = Colors.setA(color, 0.03F);
                    int lineColor = Colors.setA(color, 0.40F);

                    int y = view.area.y;
                    int ey = view.area.ey();

                    context.batcher.gradientVBox(x1, y, x2, ey, topColor, bottomColor);
                    context.batcher.box(x1, y, x1 + 1, ey, lineColor);
                    context.batcher.box(x2 - 1, y, x2, ey, lineColor);
                }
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
            this.keyframeEditor.view.context(menu -> {
                UIKeyframeSheet clicked = this.keyframeEditor.view.getGraph().getSheet(this.getContext().mouseY);
                if (this.category == ReplayCategory.POV_ACTIONS || this.category == ReplayCategory.POV_HUD || this.category == ReplayCategory.POV)
                {
                    PovOverlayMenus.add(menu, this.getContext(), this.replay,
                        this.replay == null ? 0 : this.replay.getTick(this.filmPanel.getCursor()), clicked, this::updateChannelsList);
                }
                PoseTrackMenus.add(menu, this.keyframeEditor.view.getDopeSheet(), clicked, this::updateChannelsList);
                Form sheetForm = clicked != null && clicked.property != null ? FormUtils.getForm(clicked.property) : null;
                if (sheetForm instanceof ModelForm modelForm) {
                    UIKeyframeSheet sheet = clicked;

                    if (sheet != null
                            && sheet.channel.getFactory() == KeyframeFactories.POSE
                            && StringUtils.fileName(sheet.id).equals("pose")) {
                        menu.action(Icons.POSE, UIKeys.FILM_REPLAY_CONTEXT_ANIMATION_TO_KEYFRAMES, () -> {
                            ModelInstance model = ModelFormRenderer.getModel(modelForm);

                            if (model != null) {
                                UIOverlay.addOverlay(
                                        this.getContext(),
                                        new UIAnimationToPoseOverlayPanel(
                                                (animationKey, onlyKeyframes, length, step) -> {
                                                    int current = this.filmPanel.getCursor();
                                                    IEntity entity = this.filmPanel.getController().getCurrentEntity();

                                                    UIReplaysEditorUtils.animationToPoseKeyframes(
                                                            this.keyframeEditor,
                                                            sheet,
                                                            modelForm,
                                                            entity,
                                                            current,
                                                            animationKey,
                                                            onlyKeyframes,
                                                            length,
                                                            step
                                                    );
                                                },
                                                modelForm,
                                                sheet
                                        ),
                                        200,
                                        197
                                );
                            }
                        });
                    }

                    boolean isPoseTrack
                            = sheet != null
                            && sheet.channel.getFactory() == KeyframeFactories.POSE
                            && PerLimbService.isPoseName(StringUtils.fileName(sheet.id));

                    boolean limbTracksOn = sheetForm instanceof ModelForm m && m.boneTracks.get();

                    if (!this.category.isPov() && isPoseTrack && sheet.selection.hasAny() && limbTracksOn) {
                        ModelForm poseModelForm = sheetForm instanceof ModelForm m ? m : modelForm;
                        menu.action(Icons.LIMB, UIKeys.FILM_REPLAY_CONTEXT_POSES_TO_LIMBS, () -> {
                            UIReplaysEditorUtils.posesToLimbTracks(this.replay, sheet, poseModelForm);

                            sheet.selection.removeSelected();
                            this.updateChannelsList();
                        });
                    }
                }

                if (this.keyframeEditor.view.getGraph() instanceof UIKeyframeDopeSheet) {
                    menu.action(Icons.FILTER, UIKeys.FILM_REPLAY_FILTER_SHEETS, () -> {
                        Set<String> disabledSet = ReplayChannelSheetBuilder.normalizeDisabledFilters(BBSSettings.disabledSheets.get());
                        Map<String, Integer> keyToColor = new HashMap<>();
                        for (UIKeyframeSheet sheet : this.keyframeEditor.view.getGraph().getSheets()) {
                            String k = ReplayChannelSheetBuilder.filterKey(sheet);
                            keyToColor.put(k, sheet.color);
                        }
                        UIKeyframeSheetFilterOverlayPanel panel = new UIKeyframeSheetFilterOverlayPanel(
                                disabledSet,
                                this.keys,
                                keyToColor,
                                this.filterLabels
                        );

                        UIOverlay.addOverlay(this.getContext(), panel, 240, 0.9F);

                        panel.onClose(e -> {
                            BBSSettings.disabledSheets.set(disabledSet);
                            this.updateChannelsList();
                        });
                    });
                }
            });

            Map<String, Boolean> collapsed = this.collapsedTrackGroupsByReplay.getOrDefault(
                this.trackGroupStateKey(this.replay, this.category.isPov()), Collections.emptyMap());
            this.trackElements = this.category == ReplayCategory.ACTIONS
                ? ReplayActionTrackLayout.arrange(sheets, poseTabs, poseTabMetas,
                    collapsed)
                : UIKeyframeTrackLayout.arrange(sheets, collapsed);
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

            this.add(this.keyframeEditor);
            /* Icon bar on top so it overlays the track names column (left labelWidth pixels) */
            if (this.iconBar.getParent() != null) {
                this.iconBar.removeFromParent();
            }
            this.add(this.iconBar);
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

    public boolean clickViewport(UIContext context, Area area) {
        if (this.filmPanel.isFlying() && area.isInside(context)) {
            if (context.mouseButton == 0 && this.filmPanel.getController().orbit.enabled) {
                this.filmPanel.getController().orbit.start(context);

                return true;
            }
            if (context.mouseButton == 2) {
                if (Window.isKeyPressed(Keys.FLIGHT_ORBIT.getMainKey())
                        && this.filmPanel.getController().orbit.enabled) {
                    this.filmPanel.getController().orbit.start(context);
                } else {
                    this.filmPanel.dashboard.orbit.start(2, context.mouseX, context.mouseY);
                }

                return true;
            }
        }

        if (this.filmPanel.isFlying()) {
            return false;
        }

        if (this.filmPanel.getController().picking.mouseClicked(context))
        {
            return true;
        }

        if (this.category.isPov())
        {
            return false;
        }

        StencilFormFramebuffer stencil = this.filmPanel.getController().getStencil();

        if (stencil.hasPicked()) {
            Pair<Form, String> pair = stencil.getPicked();

            if (pair != null && context.mouseButton < 2) {
                if (!this.isVisible()) {
                    this.filmPanel.showPanel(this);
                }

                if (context.mouseButton == 0) {
                    if (Window.isCtrlPressed()) {
                        UIReplaysEditorUtils.offerAdjacent(
                                this.getContext(),
                                pair.a,
                                pair.b,
                                bone -> this.pickForm(pair.a, bone)
                        ); 
                    }else if (Window.isShiftPressed()) {
                        UIReplaysEditorUtils.offerHierarchy(
                                this.getContext(),
                                pair.a,
                                pair.b,
                                bone -> this.pickForm(pair.a, bone)
                        ); 
                    }else {
                        this.pickForm(pair.a, pair.b);
                    }

                    return true;
                } else if (context.mouseButton == 1) {
                    if (Window.isCtrlPressed()) {
                        UIReplaysEditorUtils.offerAdjacent(this.getContext(), pair.a, pair.b, bone
                                -> UIReplaysEditorUtils.pickForm(
                                        this.keyframeEditor,
                                        this.filmPanel,
                                        pair.a,
                                        bone,
                                        true
                                )
                        );

                        return true;
                    } else if (Window.isShiftPressed()) {
                        UIReplaysEditorUtils.offerHierarchy(this.getContext(), pair.a, pair.b, bone
                                -> UIReplaysEditorUtils.pickForm(
                                        this.keyframeEditor,
                                        this.filmPanel,
                                        pair.a,
                                        bone,
                                        true
                                )
                        );

                        return true;
                    } else {
                        UIReplaysEditorUtils.pickForm(
                                this.keyframeEditor,
                                this.filmPanel,
                                pair.a,
                                pair.b,
                                true
                        );

                        return true;
                    }
                }
            }
        } else if (context.mouseButton == 1 && this.isVisible()) {
            World world = MinecraftClient.getInstance().world;
            Camera camera = this.filmPanel.getCamera();

            BlockHitResult blockHitResult = RayTracing.rayTrace(
                    world,
                    RayTracing.fromVector3d(camera.position),
                    RayTracing.fromVector3f(
                            CameraUtils.getMouseDirection(
                                    camera.projection,
                                    camera.view,
                                    context.mouseX,
                                    context.mouseY,
                                    area.x,
                                    area.y,
                                    area.w,
                                    area.h
                            )
                    ),
                    256F
            );

            if (blockHitResult.getType() != HitResult.Type.MISS) {
                Vector3d vec = new Vector3d(
                        blockHitResult.getPos().x,
                        blockHitResult.getPos().y,
                        blockHitResult.getPos().z
                );

                if (Window.isShiftPressed()) {
                    vec = new Vector3d(
                            Math.floor(vec.x) + 0.5D,
                            Math.round(vec.y),
                            Math.floor(vec.z) + 0.5D
                    );
                }

                final Vector3d finalVec = vec;

                context.replaceContextMenu(menu -> {
                    float pitch = 0F;
                    float yaw = MathUtils.toDeg(camera.rotation.y);

                    menu.action(Icons.ADD, UIKeys.FILM_REPLAY_CONTEXT_ADD, ()
                            -> this.replaysList.replays.addReplay(finalVec, pitch, yaw)
                    );
                    menu.action(Icons.POINTER, UIKeys.FILM_REPLAY_CONTEXT_MOVE_HERE, ()
                            -> this.moveReplay(finalVec.x, finalVec.y, finalVec.z)
                    );
                });

                return true;
            }
        }

        if (area.isInside(context) && this.filmPanel.getController().orbit.enabled) {
            this.filmPanel.getController().orbit.start(context);

            return true;
        }

        return false;
    }

    public void close() {
        if (this.film != null) {
            lastFilm = this.film.getId();
            Replay r = this.getReplay();

            lastReplay = r == null ? 0 : this.film.replays.getList().indexOf(r);
        }
    }

    public void teleport() {
        if (this.filmPanel.getData() == null) {
            return;
        }

        Replay replay = this.getReplay();

        if (replay != null) {
            int tick = this.filmPanel.getCursor();
            double x = replay.keyframes.x.interpolate(tick);
            double y = replay.keyframes.y.interpolate(tick);
            double z = replay.keyframes.z.interpolate(tick);
            float yaw = replay.keyframes.yaw.interpolate(tick).floatValue();
            float headYaw = replay.keyframes.headYaw.interpolate(tick).floatValue();
            float bodyYaw = replay.keyframes.bodyYaw.interpolate(tick).floatValue();
            float pitch = replay.keyframes.pitch.interpolate(tick).floatValue();
            ClientPlayerEntity player = MinecraftClient.getInstance().player;

            PlayerUtils.teleport(x, y, z, headYaw, pitch);
            player.setYaw(yaw);
            player.setHeadYaw(headYaw);
            player.setBodyYaw(bodyYaw);
            player.setPitch(pitch);
        }
    }

    @Override
    public void render(UIContext context) {
        /* Hide category bar when "edit track" overlay is open */
        this.iconBar.setVisible(
            this.timelineVisible
                && (this.keyframeEditor == null || !this.keyframeEditor.view.isEditing())
        );

        super.render(context);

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
            this.iconBar.relative(this).x(0).y(0).w(labelWidth).h(20);
            this.iconBar.resize();
        }
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        if (this.film == null)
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

        if (this.film == null)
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
