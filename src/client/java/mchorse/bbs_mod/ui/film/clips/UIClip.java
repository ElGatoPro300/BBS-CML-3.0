package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.actions.types.InteractEntityActionClip;
import mchorse.bbs_mod.actions.types.MobDeathActionClip;
import mchorse.bbs_mod.actions.types.SoundActionClip;
import mchorse.bbs_mod.actions.types.SwipeActionClip;
import mchorse.bbs_mod.actions.types.blocks.BreakBlockActionClip;
import mchorse.bbs_mod.actions.types.blocks.CloseContainerActionClip;
import mchorse.bbs_mod.actions.types.blocks.InteractBlockActionClip;
import mchorse.bbs_mod.actions.types.blocks.PlaceBlockActionClip;
import mchorse.bbs_mod.actions.types.chat.ChatActionClip;
import mchorse.bbs_mod.actions.types.chat.CommandActionClip;
import mchorse.bbs_mod.actions.types.item.InventoryActionClip;
import mchorse.bbs_mod.actions.types.item.ItemDropActionClip;
import mchorse.bbs_mod.actions.types.item.ItemPickupActionClip;
import mchorse.bbs_mod.actions.types.item.ProjectileActionClip;
import mchorse.bbs_mod.actions.types.item.SpawnEntityActionClip;
import mchorse.bbs_mod.actions.types.item.UseBlockItemActionClip;
import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import mchorse.bbs_mod.actions.types.item.WorldItemActionClip;
import mchorse.bbs_mod.camera.clips.effects.EffectsClientClip;
import mchorse.bbs_mod.camera.clips.hud.BossBarClip;
import mchorse.bbs_mod.camera.clips.hud.HotbarClip;
import mchorse.bbs_mod.camera.clips.misc.AudioClientClip;
import mchorse.bbs_mod.camera.clips.misc.CurveClientClip;
import mchorse.bbs_mod.camera.clips.misc.ImageClip;
import mchorse.bbs_mod.camera.clips.misc.PovCameraClientClip;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.camera.clips.misc.TrackerClientClip;
import mchorse.bbs_mod.camera.clips.misc.VideoClientClip;
import mchorse.bbs_mod.camera.clips.modifiers.AngleClip;
import mchorse.bbs_mod.camera.clips.modifiers.DollyZoomClip;
import mchorse.bbs_mod.camera.clips.modifiers.DragClip;
import mchorse.bbs_mod.camera.clips.modifiers.LookClip;
import mchorse.bbs_mod.camera.clips.modifiers.MathClip;
import mchorse.bbs_mod.camera.clips.modifiers.OrbitClip;
import mchorse.bbs_mod.camera.clips.modifiers.RemapperClip;
import mchorse.bbs_mod.camera.clips.modifiers.ShakeClip;
import mchorse.bbs_mod.camera.clips.modifiers.TranslateClip;
import mchorse.bbs_mod.camera.clips.overwrite.DollyClip;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.camera.clips.overwrite.PathClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovScreenEffectClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.actions.UIAttackActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIBreakBlockActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIChatActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UICloseContainerActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UICommandActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIDamageActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIInteractBlockActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIInteractEntityActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIInventoryActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIItemDropActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIItemPickupActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIMobDeathActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIPlaceBlockActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIProjectileActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UISoundActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UISpawnEntityActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UISwipeActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIUseBlockItemActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIUseItemActionClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIWorldItemActionClip;
import mchorse.bbs_mod.ui.film.clips.widgets.UIEnvelope;
import mchorse.bbs_mod.ui.film.pov.UIPovChatClip;
import mchorse.bbs_mod.ui.film.pov.UIPovGuiClip;
import mchorse.bbs_mod.ui.film.pov.UIPovMenuClip;
import mchorse.bbs_mod.ui.film.pov.UIPovParticleClip;
import mchorse.bbs_mod.ui.film.pov.UIPovScreenEffectClip;
import mchorse.bbs_mod.ui.film.pov.UIPovToastClip;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.TimeUtilsClient;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.undo.IUndo;

import java.util.HashMap;
import java.util.Map;

public abstract class UIClip <T extends Clip> extends UIElement
{
    private static final Map<Class, IUIClipFactory> FACTORIES = new HashMap<>();
    private static final Map<Class, Integer> SCROLLS = new HashMap<>();

    public T clip;
    public IUIClipsDelegate editor;

    public UIToggle enabled;
    public UIToggle locked;
    public UITextbox title;
    public UITrackpad layer;
    public UITrackpad tick;
    public UITrackpad duration;

    public UISection titleSection;
    public UISection metricsSection;
    public UISection envelopesSection;

    public UIEnvelope envelope;

    public UIScrollView panels;

    public static void setup()
    {
        register(IdleClip.class, UIIdleClip::new);
        register(DollyClip.class, UIDollyClip::new);
        register(PathClip.class, UIPathClip::new);
        register(KeyframeClip.class, UIKeyframeClip::new);
        register(TranslateClip.class, UITranslateClip::new);
        register(AngleClip.class, UIAngleClip::new);
        register(DragClip.class, UIDragClip::new);
        register(ShakeClip.class, UIShakeClip::new);
        register(MathClip.class, UIMathClip::new);
        register(LookClip.class, UILookClip::new);
        register(TrackerClientClip.class, UITrackerClip::new);
        register(PovCameraClientClip.class, UIPovCameraClip::new);
        register(PovChatClip.class, UIPovChatClip::new);
        register(PovToastClip.class, UIPovToastClip::new);
        register(PovMenuClip.class, UIPovMenuClip::new);
        register(PovGuiClip.class, UIPovGuiClip::new);
        register(PovScreenEffectClip.class, UIPovScreenEffectClip::new);
        register(PovParticleClip.class, UIPovParticleClip::new);
        register(OrbitClip.class, UIOrbitClip::new);
        register(RemapperClip.class, UIRemapperClip::new);
        register(AudioClientClip.class, UIAudioClip::new);
        register(SubtitleClip.class, UISubtitleClip::new);
        register(ImageClip.class, UIImageClip::new);
        register(HotbarClip.class, UIHotbarClip::new);
        register(BossBarClip.class, UIBossBarClip::new);
        register(CurveClientClip.class, UICurveClip::new);
        register(DollyZoomClip.class, UIDollyZoomClip::new);
        register(VideoClientClip.class, UIVideoClip::new);
        register(EffectsClientClip.class, UIEffectsClip::new);

        register(ChatActionClip.class, UIChatActionClip::new);
        register(CommandActionClip.class, UICommandActionClip::new);
        register(PlaceBlockActionClip.class, UIPlaceBlockActionClip::new);
        register(InteractBlockActionClip.class, UIInteractBlockActionClip::new);
        register(BreakBlockActionClip.class, UIBreakBlockActionClip::new);
        register(CloseContainerActionClip.class, UICloseContainerActionClip::new);
        register(UseItemActionClip.class, UIUseItemActionClip::new);
        register(UseBlockItemActionClip.class, UIUseBlockItemActionClip::new);
        register(AttackActionClip.class, UIAttackActionClip::new);
        register(DamageActionClip.class, UIDamageActionClip::new);
        register(InventoryActionClip.class, UIInventoryActionClip::new);
        register(WorldItemActionClip.class, UIWorldItemActionClip::new);
        register(ItemDropActionClip.class, UIItemDropActionClip::new);
        register(SpawnEntityActionClip.class, UISpawnEntityActionClip::new);
        register(SoundActionClip.class, UISoundActionClip::new);
        register(ProjectileActionClip.class, UIProjectileActionClip::new);
        register(ItemPickupActionClip.class, UIItemPickupActionClip::new);
        register(InteractEntityActionClip.class, UIInteractEntityActionClip::new);
        register(SwipeActionClip.class, UISwipeActionClip::new);
        register(MobDeathActionClip.class, UIMobDeathActionClip::new);
    }

    public static <T extends Clip> void register(Class<T> clazz, IUIClipFactory<T> factory)
    {
        FACTORIES.put(clazz, factory);
    }

    public static void saveScroll(UIClip editor)
    {
        if (editor != null)
        {
            SCROLLS.put(editor.clip.getClass(), (int) editor.panels.scroll.getScroll());
        }
    }

    public static UIClip createPanel(Clip clip, IUIClipsDelegate delegate)
    {
        IUIClipFactory factory = FACTORIES.get(clip.getClass());
        UIClip clipEditor = factory == null ? null : factory.create(clip, delegate);

        if (clipEditor != null)
        {
            clipEditor.panels.scroll.setScroll(SCROLLS.getOrDefault(clip.getClass(), 0));
        }

        return clipEditor;
    }

    public static UILabel label(IKey key)
    {
        return UI.label(key).background(() -> BBSSettings.primaryColor(Colors.A50));
    }

    public UIClip(T clip, IUIClipsDelegate editor)
    {
        this.clip = clip;
        this.editor = editor;

        this.enabled = new UIToggle(UIKeys.CAMERA_PANELS_ENABLED, (b) -> this.editor.editMultiple(this.clip.enabled, (value) ->
        {
            value.set(b.getValue());
        }));
        this.locked = new UIToggle(UIKeys.CAMERA_PANELS_LOCKED, (b) -> this.editor.editMultiple(this.clip.locked, (value) ->
        {
            value.set(b.getValue());
        }));
        this.title = new UITextbox(1000, (t) -> this.editor.editMultiple(this.clip.title, value -> value.set(t)));
        this.title.tooltip(UIKeys.CAMERA_PANELS_TITLE_TOOLTIP);
        this.layer = new UITrackpad((v) -> this.editor.editMultiple(this.clip.layer, v.intValue()));
        this.layer.limit(0, Integer.MAX_VALUE, true).tooltip(UIKeys.CAMERA_PANELS_LAYER);
        this.tick = new UITrackpad((v) -> this.editor.editMultiple(this.clip.tick, (int) TimeUtils.fromTime(v)));
        this.tick.limit(0, Integer.MAX_VALUE, true).tooltip(UIKeys.CAMERA_PANELS_TICK);
        this.duration = new UITrackpad((v) ->
        {
            this.editor.editMultiple(this.clip.duration, (int) TimeUtils.fromTime(v));
            this.updateDuration((int) TimeUtils.fromTime(v));
        });
        this.duration.limit(1, Integer.MAX_VALUE, true).tooltip(UIKeys.CAMERA_PANELS_DURATION);
        this.envelope = new UIEnvelope(this);
        this.envelope.channel.setUndoId("envelope_keyframes");

        this.panels = new UIScrollView(ScrollDirection.VERTICAL);
        this.panels.scroll.cancelScrolling();
        this.panels.column(UIConstants.MARGIN).scroll().vertical().stretch().padding(UIConstants.SCROLL_PADDING);
        this.panels.full(this);

        this.registerUI();
        this.registerPanels();

        this.add(this.panels);
    }

    protected void registerUI()
    {}

    protected void registerPanels()
    {
        this.titleSection = new UISection(UIKeys.CAMERA_PANELS_TITLE, this.title, UI.row(this.enabled, this.locked));
        this.metricsSection = new UISection(UIKeys.CAMERA_PANELS_METRICS, UI.row(this.layer, this.tick), this.duration);

        this.panels.add(this.titleSection, this.metricsSection);

        this.addEnvelopes();
    }

    protected void addEnvelopes()
    {
        this.envelopesSection = new UISection(UIKeys.CAMERA_PANELS_ENVELOPES_TITLE, this.envelope);
        this.panels.add(this.envelopesSection);
    }

    public void handleUndo(IUndo<ValueGroup> undo, boolean redo)
    {
        this.fillData();
    }

    protected void updateDuration(int duration)
    {}

    /**
     * Makes the panel of a keyframe picked in an embedded editor go where the film editor shows properties (the side panel or the Inspector tab,
     * as its layout has it), over the panel of the clip, as the keyframe editor of the replays does; with no key picked the panel of the clip is
     * seen again. Where the editor has no such area the panel stays beside the view.
     */
    public static UIKeyframeEditor inspect(UIKeyframeEditor keyframes, IUIClipsDelegate delegate)
    {
        UIElement target = delegate.getInspectorTarget();

        if (target == null)
        {
            return keyframes;
        }

        return keyframes.target(target).editPanelTopOffset(delegate::getInspectorTopOffset).pickListener(delegate::focusInspector)
            .mountListener((panel) -> delegate.setInspectorBaseVisible(false)).unmountListener(() -> delegate.setInspectorBaseVisible(true));
    }

    /** Opens an embedded keyframe editor from the button of a clip: the view starts at its beginning with no keyframe picked, as the other ones do. */
    protected void embedKeyframes(UIKeyframeEditor keyframes)
    {
        this.editor.embedView(keyframes);
        keyframes.view.resetView();
        keyframes.view.getGraph().clearSelection();
    }

    /**
     * Embeddable numeric keyframe editor for Clip-modifier binding pick (C3).
     * Subclasses with a keyframe embed override this.
     */
    public UIKeyframeEditor getKeyframeEmbedEditor()
    {
        return null;
    }

    /**
     * Opens {@link #getKeyframeEmbedEditor()} via {@link IUIClipsDelegate#embedView}.
     *
     * @return {@code false} when this clip UI cannot embed keyframes
     */
    public boolean openKeyframeEmbed()
    {
        UIKeyframeEditor editor = this.getKeyframeEmbedEditor();

        if (editor == null)
        {
            return false;
        }

        this.editor.embedView(editor);
        editor.view.resetView();

        if (editor.view.getGraph() != null)
        {
            editor.view.getGraph().clearSelection();
        }

        return true;
    }

    public void editClip(Position position)
    {
        this.fillData();
    }

    public void fillData()
    {
        TimeUtilsClient.configure(this.tick, 0);
        TimeUtilsClient.configure(this.duration, 1);

        this.enabled.setValue(this.clip.enabled.get());
        this.locked.setValue(this.clip.locked.get());
        this.title.setText(this.clip.title.get());
        this.title.placeholder(IKey.constant(this.editor.getClipDisplayName(this.clip)));
        this.layer.setValue(this.clip.layer.get());
        this.tick.setValue(TimeUtils.toTime(this.clip.tick.get()));
        this.duration.setValue(TimeUtils.toTime(this.clip.duration.get()));
        this.envelope.fillData();
    }

    @Override
    public void render(UIContext context)
    {
        context.batcher.gradientHBox(this.area.x - 40, this.area.y, this.area.ex() - 40, this.area.ey(), 0, Colors.A25);
        context.batcher.box(this.area.ex() - 40, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);

        super.render(context);
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        if (data.getString("embed").equals("envelope"))
        {
            this.editor.embedView(this.envelope.channel);
            this.envelope.channel.view.editSheet(this.envelope.channel.view.getGraph().getSheets().get(0));
            this.envelope.channel.view.resetView();
        }
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        if (this.envelope.channel.hasParent())
        {
            data.putString("embed", "envelope");
        }
    }

    public static interface IUIClipFactory <T extends Clip>
    {
        public UIClip create(T clip, IUIClipsDelegate delegate);
    }
}
