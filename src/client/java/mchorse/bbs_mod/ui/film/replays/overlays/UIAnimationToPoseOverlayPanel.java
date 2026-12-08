package mchorse.bbs_mod.ui.film.replays.overlays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.AnimationBakePlan;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

/**
 * Overlay for baking a model's cubic {@link Animation} into pose keyframes,
 * featuring live 3D playback, interactive scrubbing, and visual sample-tick markers.
 */
public class UIAnimationToPoseOverlayPanel extends UIOverlayPanel
{
    private static final int PADDING = 6;
    private static final int GAP = 6;
    private static final int HEADER_HEIGHT = 30;
    private static final int PLAYBACK_HEIGHT = 22;
    private static final int CONTROLS_HEIGHT = 82;
    private static final float LOOP_HOLD_TICKS = 6F;
    private static final float TICKS_PER_SECOND = 20F;
    private static final int MARKER_COLOR = 0xffffc845;

    public UIStringList list;
    public UIToggle onlyKeyframes;
    public UITrackpad length;
    public UITrackpad step;
    public UIButton generate;

    private final IUIAnimationPoseCallback callback;
    private final ModelForm modelForm;
    private final UISearchList<String> searchList;
    private final UILabel emptyLabel;
    private final UILabel titleLabel;
    private final UILabel summaryLabel;
    private final UIAnimationPreview preview;
    private final UIIcon resetCamera;
    private final PlaybackScrubBar playbackBar;
    private final Area scrubArea = new Area();

    private String selectedAnimation = "";
    private AnimationBakePlan bakePlan = AnimationBakePlan.build(null, true, 0, 1);
    private boolean playing = true;
    private boolean scrubbing;
    private float playheadTick;
    private long lastRenderNanos;

    public UIAnimationToPoseOverlayPanel(IUIAnimationPoseCallback callback, ModelForm modelForm, UIKeyframeSheet sheet)
    {
        super(UIKeys.FILM_REPLAY_ANIMATION_TO_POSE_TITLE);

        this.resizable(480, 300);

        this.callback = callback;
        this.modelForm = modelForm;

        ModelInstance model = ModelFormRenderer.getModel(modelForm);

        UIElement leftPane = new UIElement();
        leftPane.relative(this.content).xy(PADDING, PADDING).w(0.42F, -PADDING - GAP / 2).h(1F, -PADDING * 2);

        UIElement rightPane = new UIElement();
        rightPane.relative(this.content).x(0.42F, GAP / 2).y(PADDING).w(0.58F, -PADDING - GAP / 2).h(1F, -PADDING * 2);

        this.list = new AnimationList((l) ->
        {
            if (!l.isEmpty())
            {
                this.pickAnimation(l.get(0));
            }
        }, model);
        this.list.background();

        if (model != null && model.animations != null)
        {
            this.list.add(model.animations.animations.keySet());
            this.list.sort();
        }

        this.searchList = new UISearchList<>(this.list);
        this.searchList.label(UIKeys.GENERAL_SEARCH);
        this.searchList.relative(leftPane).xy(0, 0).w(1F).h(1F);

        this.emptyLabel = UI.label(UIKeys.FILM_REPLAY_ANIMATION_TO_POSE_EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.searchList.list).xy(6, 0).w(1F, -12).h(1F);
        this.emptyLabel.setVisible(this.list.getList().isEmpty());

        leftPane.add(this.searchList, this.emptyLabel);

        /* Right pane: header, 3D viewport, scrub bar with sample markers, and bake controls */
        this.titleLabel = UI.label(IKey.EMPTY).color(Colors.WHITE);
        this.titleLabel.relative(rightPane).xy(2, 1).w(1F, -4).h(12);

        this.summaryLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.summaryLabel.relative(rightPane).xy(2, 15).w(1F, -4).h(12);

        this.preview = new UIAnimationPreview();
        this.preview.setModelForm(modelForm);
        this.preview.relative(rightPane).xy(0, HEADER_HEIGHT).w(1F).h(1F, -(HEADER_HEIGHT + PLAYBACK_HEIGHT + CONTROLS_HEIGHT + 12));

        this.resetCamera = new UIIcon(Icons.REFRESH, (b) -> this.preview.resetCamera());
        this.resetCamera.tooltip(UIKeys.OVERLAYS_MODELS_PREVIEW_RESET, Direction.LEFT);
        this.resetCamera.relative(this.preview).x(1F, -22).y(2).wh(20, 20);

        this.playbackBar = new PlaybackScrubBar();
        this.playbackBar.relative(rightPane).x(0).y(1F, -(CONTROLS_HEIGHT + PLAYBACK_HEIGHT + 6)).w(1F).h(PLAYBACK_HEIGHT);

        UIIcon playPause = new UIIcon(() -> this.playing ? Icons.PAUSE : Icons.PLAY, (b) ->
        {
            this.playing = !this.playing;
            this.lastRenderNanos = System.nanoTime();
        });
        playPause.tooltip(UIKeys.PRESETS_PREVIEW_PLAY_PAUSE, Direction.TOP);
        playPause.relative(this.playbackBar).xy(0, 0).wh(20, PLAYBACK_HEIGHT);
        this.playbackBar.add(playPause);

        this.onlyKeyframes = new UIToggle(UIKeys.FILM_REPLAY_ANIMATION_TO_POSE_ONLY_KEYFRAMES, (b) -> this.updateBakePlan());
        this.onlyKeyframes.tooltip(UIKeys.FILM_REPLAY_ANIMATION_TO_POSE_ONLY_KEYFRAMES_TOOLTIP);
        this.onlyKeyframes.setValue(true);

        this.length = new UITrackpad((v) -> this.updateBakePlan());
        this.length.integer().limit(1D);
        this.length.tooltip(UIKeys.FILM_REPLAY_ANIMATION_TO_POSE_LENGTH);

        this.step = new UITrackpad((v) -> this.updateBakePlan());
        this.step.integer().limit(1D).setValue(1D);
        this.step.tooltip(UIKeys.FILM_REPLAY_ANIMATION_TO_POSE_STEP);

        this.generate = new UIButton(UIKeys.FILM_REPLAY_ANIMATION_TO_POSE_GENERATE, (b) ->
        {
            String current = this.list.getCurrentFirst();

            if (current == null || current.isEmpty())
            {
                return;
            }

            this.callback.animationToPoseKeyframes(
                current,
                this.onlyKeyframes.getValue(),
                (int) this.length.getValue(),
                Math.max(1, (int) this.step.getValue())
            );

            this.close();
        });

        UIElement lengthCol = UI.column(2, UI.label(UIKeys.FILM_REPLAY_ANIMATION_TO_POSE_LENGTH, 11, Colors.LIGHTEST_GRAY), this.length);
        UIElement stepCol = UI.column(2, UI.label(UIKeys.FILM_REPLAY_ANIMATION_TO_POSE_STEP, 11, Colors.LIGHTEST_GRAY), this.step);
        UIElement controls = UI.column(5, this.onlyKeyframes, UI.row(6, lengthCol, stepCol), this.generate);
        controls.relative(rightPane).x(0).y(1F, -CONTROLS_HEIGHT).w(1F).h(CONTROLS_HEIGHT);

        rightPane.add(this.titleLabel, this.summaryLabel, this.preview, this.resetCamera, this.playbackBar, controls);
        this.content.add(leftPane, rightPane);

        if (!this.list.getList().isEmpty())
        {
            this.list.setIndex(0);
            this.pickAnimation(this.list.getCurrentFirst());
        }
        else
        {
            this.updateBakePlan();
        }
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.searchList.search);
    }

    @Override
    public void render(UIContext context)
    {
        this.tickPreview();
        super.render(context);
    }

    private void pickAnimation(String key)
    {
        this.selectedAnimation = key == null ? "" : key;

        ModelInstance model = ModelFormRenderer.getModel(this.modelForm);
        Animation animation = model == null || model.animations == null ? null : model.animations.get(this.selectedAnimation);

        if (animation != null)
        {
            this.length.setValue(Math.max(1, animation.getLengthInTicks()));
        }

        this.playheadTick = 0F;
        this.lastRenderNanos = System.nanoTime();
        this.updateBakePlan();
        this.preview.applyAnimationTick(this.selectedAnimation, 0F);
    }

    private void updateBakePlan()
    {
        ModelInstance model = ModelFormRenderer.getModel(this.modelForm);
        Animation animation = model == null || model.animations == null ? null : model.animations.get(this.selectedAnimation);
        boolean only = this.onlyKeyframes.getValue();

        this.length.setEnabled(!only);
        this.step.setEnabled(!only);

        this.bakePlan = AnimationBakePlan.build(animation, only, (int) this.length.getValue(), (int) this.step.getValue());

        if (this.selectedAnimation.isEmpty())
        {
            this.titleLabel.label = UIKeys.FILM_REPLAY_ANIMATION_TO_POSE_EMPTY;
            this.summaryLabel.label = IKey.EMPTY;
        }
        else
        {
            this.titleLabel.label = IKey.constant(this.selectedAnimation);
            this.summaryLabel.label = UIKeys.FILM_REPLAY_ANIMATION_TO_POSE_SUMMARY.format(
                this.bakePlan.keyframeCount,
                Math.round(this.bakePlan.durationTicks),
                this.bakePlan.boneCount
            );
        }

        this.generate.setEnabled(!this.selectedAnimation.isEmpty() && this.bakePlan.keyframeCount > 0);
    }

    private void tickPreview()
    {
        if (this.selectedAnimation.isEmpty())
        {
            return;
        }

        float duration = this.bakePlan.durationTicks;

        if (duration <= 0F)
        {
            this.preview.applyAnimationTick(this.selectedAnimation, 0F);

            return;
        }

        long now = System.nanoTime();

        if (this.lastRenderNanos == 0L)
        {
            this.lastRenderNanos = now;
        }

        float deltaSec = MathUtils.clamp((now - this.lastRenderNanos) / 1_000_000_000F, 0F, 0.1F);

        this.lastRenderNanos = now;

        if (this.playing && !this.scrubbing)
        {
            float cycle = duration + LOOP_HOLD_TICKS;

            this.playheadTick = (this.playheadTick + deltaSec * TICKS_PER_SECOND) % cycle;
        }

        float evalTick = Math.min(this.playheadTick, duration);

        this.preview.applyAnimationTick(this.selectedAnimation, evalTick);
    }

    private float getNormalizedPlayhead()
    {
        if (this.bakePlan.durationTicks <= 0F)
        {
            return 0F;
        }

        return MathUtils.clamp(this.playheadTick / this.bakePlan.durationTicks, 0F, 1F);
    }

    public static interface IUIAnimationPoseCallback
    {
        public void animationToPoseKeyframes(String animationKey, boolean onlyKeyframes, int length, int step);
    }

    private static final class AnimationList extends UIStringList
    {
        private final ModelInstance model;

        private AnimationList(Consumer<List<String>> callback, ModelInstance model)
        {
            super(callback);

            this.model = model;
            this.scroll.scrollItemSize = 22;
        }

        @Override
        protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
        {
            FontRenderer font = context.batcher.getFont();
            String badge = "";

            if (this.model != null && this.model.animations != null)
            {
                Animation animation = this.model.animations.get(element);

                if (animation != null)
                {
                    badge = animation.getLengthInTicks() + "t";
                }
            }

            int badgeW = badge.isEmpty() ? 0 : font.getWidth(badge) + 8;
            int maxW = Math.max(20, this.area.w - 12 - badgeW);
            String label = font.limitToWidth(element, maxW);
            int textY = y + (this.scroll.scrollItemSize - font.getHeight()) / 2;

            context.batcher.textShadow(label, x + 6, textY, hover || selected ? Colors.HIGHLIGHT : Colors.WHITE);

            if (!badge.isEmpty())
            {
                context.batcher.textShadow(badge, this.area.ex() - badgeW + 2, textY, Colors.LIGHTEST_GRAY);
            }
        }
    }

    private final class PlaybackScrubBar extends UIElement
    {
        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (UIAnimationToPoseOverlayPanel.this.scrubArea.isInside(context) && context.mouseButton == 0)
            {
                UIAnimationToPoseOverlayPanel.this.scrubbing = true;
                UIAnimationToPoseOverlayPanel.this.playing = false;
                this.updateScrub(context.mouseX);

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public boolean subMouseReleased(UIContext context)
        {
            UIAnimationToPoseOverlayPanel.this.scrubbing = false;

            return super.subMouseReleased(context);
        }

        @Override
        public void render(UIContext context)
        {
            if (UIAnimationToPoseOverlayPanel.this.scrubbing)
            {
                this.updateScrub(context.mouseX);
            }

            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0x55000000);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);

            FontRenderer font = context.batcher.getFont();
            float duration = UIAnimationToPoseOverlayPanel.this.bakePlan.durationTicks;
            float shownTick = Math.min(UIAnimationToPoseOverlayPanel.this.playheadTick, duration);
            String readout = Math.round(shownTick) + "t / " + Math.round(duration) + "t";
            int readoutW = font.getWidth(readout) + 8;

            int trackLeft = this.area.x + 24;
            int trackRight = Math.max(trackLeft + 24, this.area.ex() - readoutW - 4);
            int trackY = this.area.my();

            UIAnimationToPoseOverlayPanel.this.scrubArea.set(trackLeft, this.area.y + 2, trackRight - trackLeft, this.area.h - 4);

            context.batcher.box(trackLeft, trackY - 2, trackRight, trackY + 2, 0xff232a36);

            int accent = Colors.A100 | BBSSettings.primaryColor.get();
            float norm = UIAnimationToPoseOverlayPanel.this.getNormalizedPlayhead();
            int headX = trackLeft + Math.round(norm * (trackRight - trackLeft));

            context.batcher.box(trackLeft, trackY - 2, headX, trackY + 2, accent);

            /* Draw tick markers for every pose keyframe that will be baked */
            if (duration > 0F)
            {
                List<Float> ticks = UIAnimationToPoseOverlayPanel.this.bakePlan.sampleTicks;

                for (float t : ticks)
                {
                    float frac = MathUtils.clamp(t / duration, 0F, 1F);
                    int mx = trackLeft + Math.round(frac * (trackRight - trackLeft));

                    context.batcher.box(mx, trackY - 5, mx + 1, trackY + 5, MARKER_COLOR);
                }
            }

            context.batcher.box(headX - 1, trackY - 6, headX + 2, trackY + 6, Colors.WHITE);
            context.batcher.textShadow(readout, trackRight + 6, this.area.my() - font.getHeight() / 2, Colors.LIGHTER_GRAY);

            super.render(context);
        }

        private void updateScrub(int mouseX)
        {
            Area track = UIAnimationToPoseOverlayPanel.this.scrubArea;
            float duration = UIAnimationToPoseOverlayPanel.this.bakePlan.durationTicks;

            if (track.w <= 0 || duration <= 0F)
            {
                return;
            }

            float norm = MathUtils.clamp((mouseX - track.x) / (float) track.w, 0F, 1F);

            UIAnimationToPoseOverlayPanel.this.playheadTick = norm * duration;
        }
    }
}
