package mchorse.bbs_mod.ui.utils.presets;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.ModifierLabels;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.presets.KeyframePresetPlayer;
import mchorse.bbs_mod.utils.presets.PresetInspection;
import mchorse.bbs_mod.utils.presets.PresetInspection.ClipSummary;
import mchorse.bbs_mod.utils.presets.PresetInspection.Kind;
import mchorse.bbs_mod.utils.presets.PresetInspection.TrackSummary;
import mchorse.bbs_mod.utils.presets.PresetInspector;

import java.util.Locale;

/**
 * Intelligent preset visualizer pane displayed beside the preset browser.
 * Shows live looping 3D animation preview, mini clip timelines, playback scrubber,
 * and a full breakdown of every track/channel or component inside the preset.
 */
public final class UIPresetVisualizerPane extends UIElement
{
    private static final int HEADER_HEIGHT = 32;
    private static final int PLAYBACK_HEIGHT = 20;
    private static final int TRACK_ROW_HEIGHT = 26;
    private static final float LOOP_HOLD_TICKS = 7F;
    private static final float TICKS_PER_SECOND = 20F;

    private final KeyframePresetPlayer player = new KeyframePresetPlayer();
    private final UIPreset3DPreview preview3D;
    private final UIIcon resetCamera;
    private final UIElement clipCanvas;
    private final UIElement playbackBar;
    private final UIIcon playPauseButton;
    private final Area scrubArea = new Area();
    private final UILabel titleLabel;
    private final UILabel statsLabel;
    private final UILabel emptyLabel;
    private final UIScrollView detailsScroll;

    private PresetInspection inspection;
    private String presetName = "";
    private boolean playing = true;
    private boolean scrubbing;
    private float playheadTick;
    private long lastRenderNanos;

    public UIPresetVisualizerPane()
    {
        super();

        this.titleLabel = UI.label(IKey.EMPTY).color(Colors.WHITE);
        this.titleLabel.relative(this).xy(2, 2).w(1F, -4).h(12);

        this.statsLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.statsLabel.relative(this).xy(2, 16).w(1F, -4).h(12);

        this.preview3D = new UIPreset3DPreview();
        this.resetCamera = new UIIcon(Icons.REFRESH, (b) -> this.preview3D.resetCamera());
        this.resetCamera.tooltip(UIKeys.OVERLAYS_MODELS_PREVIEW_RESET, Direction.LEFT);
        this.resetCamera.relative(this.preview3D).x(1F, -22).y(2).wh(20, 20);

        this.clipCanvas = new ClipTimelineCanvas();

        this.playbackBar = new PlaybackScrubBar();
        this.playPauseButton = new UIIcon(() -> this.playing ? Icons.PAUSE : Icons.PLAY, (b) ->
        {
            this.playing = !this.playing;
            this.lastRenderNanos = System.nanoTime();
        });
        this.playPauseButton.tooltip(UIKeys.PRESETS_PREVIEW_PLAY_PAUSE, Direction.TOP);
        this.playPauseButton.relative(this.playbackBar).xy(0, 0).wh(20, PLAYBACK_HEIGHT);
        this.playbackBar.add(this.playPauseButton);

        this.detailsScroll = UI.scrollView(3, 4);

        this.emptyLabel = UI.label(UIKeys.PRESETS_PREVIEW_SELECT).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this).xy(8, 0).w(1F, -16).h(1F);

        this.add(this.titleLabel, this.statsLabel, this.preview3D, this.resetCamera, this.clipCanvas, this.playbackBar, this.detailsScroll, this.emptyLabel);
        this.clear();
    }

    public void clear()
    {
        this.inspection = null;
        this.presetName = "";
        this.playheadTick = 0F;
        this.preview3D.clearPreview();
        this.titleLabel.label = IKey.EMPTY;
        this.statsLabel.label = IKey.EMPTY;
        this.preview3D.setVisible(false);
        this.resetCamera.setVisible(false);
        this.clipCanvas.setVisible(false);
        this.playbackBar.setVisible(false);
        this.detailsScroll.setVisible(false);
        this.detailsScroll.removeAll();
        this.emptyLabel.setVisible(true);
    }

    public void inspect(String scopeKey, String name, MapType data, Form contextForm)
    {
        if (data == null)
        {
            this.clear();

            return;
        }

        this.presetName = name == null ? "" : name;
        this.inspection = PresetInspector.inspect(scopeKey, data);
        this.playheadTick = 0F;
        this.playing = true;
        this.lastRenderNanos = System.nanoTime();
        this.emptyLabel.setVisible(false);

        boolean animatedKind = this.inspection.kind == Kind.KEYFRAMES || this.inspection.kind == Kind.ANIMATION_STATE;
        boolean show3D = this.inspection.supports3DPreview;
        boolean showClips = this.inspection.kind == Kind.CLIPS && !this.inspection.clips.isEmpty();

        if (animatedKind)
        {
            this.player.load(data);

            if (show3D)
            {
                this.preview3D.showAnimated(contextForm);
                this.preview3D.applyFrame(this.player, 0F);
            }
            else
            {
                this.preview3D.clearPreview();
            }
        }
        else if (show3D)
        {
            this.preview3D.showStaticPreset(this.inspection.kind, data);
        }
        else
        {
            this.preview3D.clearPreview();
        }

        boolean showPlayback = animatedKind && this.inspection.durationTicks > 0F;

        this.titleLabel.label = IKey.constant(this.presetName);
        this.statsLabel.label = this.buildStatsLabel(this.inspection);

        this.preview3D.setVisible(show3D);
        this.resetCamera.setVisible(show3D);
        this.clipCanvas.setVisible(showClips);
        this.playbackBar.setVisible(showPlayback);
        this.detailsScroll.setVisible(true);

        this.applyPaneLayout(show3D, showClips, showPlayback);
        this.populateDetails();
        this.resize();
    }

    @Override
    public void render(UIContext context)
    {
        this.tickLoop();
        super.render(context);
    }

    private void tickLoop()
    {
        if (this.inspection == null)
        {
            return;
        }

        boolean animated = this.inspection.kind == Kind.KEYFRAMES || this.inspection.kind == Kind.ANIMATION_STATE;

        if (!animated || this.inspection.durationTicks <= 0F)
        {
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
            float totalCycle = this.inspection.durationTicks + LOOP_HOLD_TICKS;

            this.playheadTick = (this.playheadTick + deltaSec * TICKS_PER_SECOND) % totalCycle;
        }

        if (this.inspection.supports3DPreview)
        {
            float evalTick = Math.min(this.playheadTick, this.inspection.durationTicks);

            this.preview3D.applyFrame(this.player, evalTick);
        }
    }

    private float getNormalizedPlayhead()
    {
        if (this.inspection == null || this.inspection.durationTicks <= 0F)
        {
            return 0F;
        }

        return MathUtils.clamp(this.playheadTick / this.inspection.durationTicks, 0F, 1F);
    }

    private void applyPaneLayout(boolean show3D, boolean showClips, boolean showPlayback)
    {
        if (show3D)
        {
            if (showPlayback)
            {
                this.preview3D.relative(this).xy(0, HEADER_HEIGHT).w(1F).h(0.48F, -HEADER_HEIGHT);
                this.playbackBar.relative(this).x(0).y(0.48F, 4).w(1F).h(PLAYBACK_HEIGHT);
                this.detailsScroll.relative(this).x(0).y(0.48F, PLAYBACK_HEIGHT + 8).w(1F).h(0.52F, -(PLAYBACK_HEIGHT + 8));
            }
            else
            {
                this.preview3D.relative(this).xy(0, HEADER_HEIGHT).w(1F).h(0.54F, -HEADER_HEIGHT);
                this.detailsScroll.relative(this).x(0).y(0.54F, 4).w(1F).h(0.46F, -4);
            }
        }
        else if (showClips)
        {
            this.clipCanvas.relative(this).xy(0, HEADER_HEIGHT).w(1F).h(92);
            this.detailsScroll.relative(this).xy(0, HEADER_HEIGHT + 96).w(1F).h(1F, -(HEADER_HEIGHT + 96));
        }
        else if (showPlayback)
        {
            this.playbackBar.relative(this).xy(0, HEADER_HEIGHT).w(1F).h(PLAYBACK_HEIGHT);
            this.detailsScroll.relative(this).xy(0, HEADER_HEIGHT + PLAYBACK_HEIGHT + 4).w(1F).h(1F, -(HEADER_HEIGHT + PLAYBACK_HEIGHT + 4));
        }
        else
        {
            this.detailsScroll.relative(this).xy(0, HEADER_HEIGHT).w(1F).h(1F, -HEADER_HEIGHT);
        }
    }

    private void populateDetails()
    {
        this.detailsScroll.removeAll();

        if (this.inspection == null)
        {
            return;
        }

        if (!this.inspection.tracks.isEmpty())
        {
            for (TrackSummary track : this.inspection.tracks)
            {
                this.detailsScroll.add(new TrackRow(track));
            }
        }
        else if (!this.inspection.clips.isEmpty())
        {
            for (ClipSummary clip : this.inspection.clips)
            {
                String label = clip.title.isEmpty() ? clip.type : clip.type + " - " + clip.title;
                String meta = clip.duration + "t (L" + clip.layer + ")";

                this.detailsScroll.add(new DetailLineRow(Icons.FILM, this.clipColor(clip.type), label, meta));
            }
        }
        else if (!this.inspection.modifiers.isEmpty())
        {
            this.detailsScroll.add(new DetailLineRow(Icons.FOLDER, BBSSettings.primaryColor.get(), UIKeys.PRESETS_MODIFIER_ORIGIN.format(this.originName(this.inspection.source)).get(), ""));

            for (PresetInspection.ModifierSummary modifier : this.inspection.modifiers)
            {
                IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(Link.create(modifier.type()));
                String type = descriptor == null ? modifier.type() : descriptor.getDisplayName().get();
                String given = modifier.names().getOrDefault(ModifierLabels.language(), "");
                /* A name the user gave it goes first and the real type beside it */
                String name = given.isEmpty() ? type : given + " (" + type + ")";
                String label = modifier.folder().isEmpty() ? name : name + " · " + modifier.folder();
                String tracks = modifier.tracks() == 0 ? "" : UIKeys.PRESETS_MODIFIER_TRACKS.format(String.valueOf(modifier.tracks())).get();
                int accent = descriptor == null ? BBSSettings.primaryColor.get() : descriptor.getMenuAccentColor();

                this.detailsScroll.add(new DetailLineRow(Icons.FILE, accent, label, tracks));
            }
        }
        else
        {
            for (String line : this.inspection.details)
            {
                this.detailsScroll.add(new DetailLineRow(Icons.FILE, BBSSettings.primaryColor.get(), line, ""));
            }
        }
    }

    private String originName(String source)
    {
        switch (source)
        {
            case "replay": return UIKeys.PRESETS_MODIFIER_ORIGIN_REPLAY.get();
            case "state": return UIKeys.PRESETS_MODIFIER_ORIGIN_STATE.get();
            case "clip": return UIKeys.PRESETS_MODIFIER_ORIGIN_CLIP.get();
            case "form": return UIKeys.PRESETS_MODIFIER_ORIGIN_FORM.get();
            default: return source;
        }
    }

    private IKey buildStatsLabel(PresetInspection info)
    {
        String kindLabel = UIPresetVisualizerPane.kindLabel(info.kind).get();

        if (info.kind == Kind.KEYFRAMES || info.kind == Kind.ANIMATION_STATE)
        {
            String sec = String.format(Locale.ROOT, "%.2fs", info.durationTicks / TICKS_PER_SECOND);

            return UIKeys.PRESETS_PREVIEW_KEYFRAMES_STATS.format(kindLabel, info.tracks.size(), info.totalKeyframes, sec);
        }

        if (info.kind == Kind.CLIPS)
        {
            String sec = String.format(Locale.ROOT, "%.2fs", info.durationTicks / TICKS_PER_SECOND);

            return UIKeys.PRESETS_PREVIEW_CLIPS_STATS.format(kindLabel, info.clips.size(), sec);
        }

        if (info.kind == Kind.MODIFIERS)
        {
            return UIKeys.PRESETS_PREVIEW_MODIFIERS_STATS.format(kindLabel, info.modifiers.size(), info.totalKeyframes, info.foldedTracks);
        }

        return UIKeys.PRESETS_PREVIEW_GENERIC_STATS.format(kindLabel, info.totalKeyframes);
    }

    static IKey kindLabel(Kind kind)
    {
        switch (kind)
        {
            case KEYFRAMES: return UIKeys.PRESETS_KIND_KEYFRAMES;
            case ANIMATION_STATE: return UIKeys.PRESETS_KIND_ANIMATION_STATE;
            case CLIPS: return UIKeys.PRESETS_KIND_CLIPS;
            case BODY_PART: return UIKeys.PRESETS_KIND_BODY_PART;
            case LAYOUT: return UIKeys.PRESETS_KIND_LAYOUT;
            case GUN: return UIKeys.PRESETS_KIND_GUN;
            case MODIFIERS: return UIKeys.PRESETS_KIND_MODIFIERS;
            default: return UIKeys.PRESETS_KIND_GENERIC;
        }
    }

    private int clipColor(String type)
    {
        int hash = type == null ? 0 : type.hashCode();
        int[] palette = {0x4a90e2, 0x9b59b6, 0x2ecc71, 0xe67e22, 0xe74c3c, 0x1abc9c};

        return palette[Math.abs(hash) % palette.length];
    }

    private final class PlaybackScrubBar extends UIElement
    {
        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (context.mouseButton == 0 && UIPresetVisualizerPane.this.scrubArea.isInside(context))
            {
                UIPresetVisualizerPane.this.scrubbing = true;
                UIPresetVisualizerPane.this.playing = false;
                this.applyScrub(context.mouseX);

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public boolean subMouseReleased(UIContext context)
        {
            UIPresetVisualizerPane.this.scrubbing = false;

            return super.subMouseReleased(context);
        }

        private void applyScrub(int mouseX)
        {
            Area bar = UIPresetVisualizerPane.this.scrubArea;

            if (bar.w <= 0 || UIPresetVisualizerPane.this.inspection == null)
            {
                return;
            }

            float ratio = MathUtils.clamp((mouseX - bar.x) / (float) bar.w, 0F, 1F);

            UIPresetVisualizerPane.this.playheadTick = ratio * UIPresetVisualizerPane.this.inspection.durationTicks;
        }

        @Override
        public void render(UIContext context)
        {
            if (UIPresetVisualizerPane.this.scrubbing)
            {
                this.applyScrub(context.mouseX);
            }

            FontRenderer font = context.batcher.getFont();
            float dur = UIPresetVisualizerPane.this.inspection == null ? 0F : UIPresetVisualizerPane.this.inspection.durationTicks;
            float cur = Math.min(UIPresetVisualizerPane.this.playheadTick, dur);
            String timeText = String.format(Locale.ROOT, "%.2fs / %.2fs", cur / TICKS_PER_SECOND, dur / TICKS_PER_SECOND);
            int timeW = font.getWidth(timeText) + 6;
            int barX = this.area.x + 24;
            int barW = Math.max(20, this.area.w - 26 - timeW);
            int barY = this.area.my() - 4;

            UIPresetVisualizerPane.this.scrubArea.set(barX, this.area.y, barW, this.area.h);

            context.batcher.box(barX, barY, barX + barW, barY + 8, 0xff111620);
            context.batcher.outline(barX, barY, barX + barW, barY + 8, Colors.A25);

            float norm = UIPresetVisualizerPane.this.getNormalizedPlayhead();
            int fillW = Math.round(barW * norm);

            if (fillW > 0)
            {
                context.batcher.box(barX + 1, barY + 1, barX + fillW, barY + 7, Colors.A100 | BBSSettings.primaryColor.get());
            }

            int headX = barX + Math.max(1, Math.min(barW - 2, fillW));

            context.batcher.box(headX - 1, barY - 1, headX + 2, barY + 9, Colors.WHITE);
            context.batcher.text(timeText, this.area.ex() - timeW + 4, this.area.my() - font.getHeight() / 2, Colors.LIGHTEST_GRAY);

            super.render(context);
        }
    }

    private final class ClipTimelineCanvas extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            this.area.render(context.batcher, 0xff0d1118);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);

            PresetInspection info = UIPresetVisualizerPane.this.inspection;

            if (info == null || info.clips.isEmpty())
            {
                return;
            }

            int maxLayer = 0;

            for (ClipSummary clip : info.clips)
            {
                maxLayer = Math.max(maxLayer, clip.layer);
            }

            int layers = Math.max(1, maxLayer + 1);
            int pad = 6;
            int innerW = Math.max(1, this.area.w - pad * 2);
            int innerH = Math.max(1, this.area.h - pad * 2);
            int rowH = Math.max(14, Math.min(22, innerH / layers));
            float span = Math.max(1F, info.durationTicks);
            FontRenderer font = context.batcher.getFont();

            for (ClipSummary clip : info.clips)
            {
                int x1 = this.area.x + pad + Math.round(((clip.tick - info.minTick) / span) * innerW);
                int w = Math.max(6, Math.round((clip.duration / span) * innerW));
                int x2 = Math.min(this.area.ex() - pad, x1 + w);
                int y1 = this.area.ey() - pad - (clip.layer + 1) * rowH;
                int y2 = y1 + rowH - 2;
                int color = UIPresetVisualizerPane.this.clipColor(clip.type);

                context.batcher.box(x1, y1, x2, y2, Colors.setA(color, 0.72F));
                context.batcher.outline(x1, y1, x2, y2, Colors.A50);

                String label = clip.title.isEmpty() ? clip.type : clip.title;
                int availW = x2 - x1 - 4;

                if (availW > 14)
                {
                    context.batcher.textShadow(font.limitToWidth(label, availW), x1 + 3, y1 + (rowH - 2 - font.getHeight()) / 2, Colors.WHITE);
                }
            }
        }
    }

    private final class TrackRow extends UIElement
    {
        private final TrackSummary track;
        private final int accentColor;
        private final Icon icon;

        private TrackRow(TrackSummary track)
        {
            this.track = track;
            this.accentColor = UIReplaysEditor.getColor(track.shortName);
            this.icon = UIReplaysEditor.getIcon(track.shortName);
            this.h(TRACK_ROW_HEIGHT);
        }

        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            int x = this.area.x;
            int y = this.area.y;
            int w = this.area.w;
            int h = this.area.h;

            this.area.render(context.batcher, 0x38000000);
            context.batcher.box(x, y, x + 2, y + h, Colors.A100 | this.accentColor);
            context.batcher.icon(this.icon, x + 5, y + h / 2, 0F, 0.5F);

            int leftW = Math.max(70, (int) (w * 0.48F));
            int textX = x + 23;
            int textMaxW = Math.max(20, leftW - 26);
            String title = font.limitToWidth(this.track.shortName, textMaxW);
            String meta = this.track.type + " · " + this.track.keyframeCount + " kf"
                + (this.track.detail.isEmpty() ? "" : " · " + this.track.detail);
            String trimmedMeta = font.limitToWidth(meta, textMaxW);

            context.batcher.textShadow(title, textX, y + 3, Colors.WHITE);
            context.batcher.text(trimmedMeta, textX, y + 14, Colors.LIGHTEST_GRAY);

            /* Mini dopesheet strip with keyframe diamonds + live synced playhead */
            int stripX = x + leftW + 4;
            int stripW = Math.max(20, w - leftW - 10);
            int stripY = y + h / 2;

            context.batcher.box(stripX, stripY - 1, stripX + stripW, stripY + 1, 0x33ffffff);

            for (int i = 0; i < this.track.normalizedTicks.length; i++)
            {
                int px = stripX + Math.round(this.track.normalizedTicks[i] * Math.max(0, stripW - 4)) + 2;
                int dotColor = i < this.track.colorSamples.length
                    ? (Colors.A100 | this.track.colorSamples[i])
                    : (Colors.A100 | this.accentColor);

                context.batcher.box(px - 2, stripY - 2, px + 3, stripY + 3, Colors.A100);
                context.batcher.box(px - 1, stripY - 1, px + 2, stripY + 2, dotColor);
            }

            if (UIPresetVisualizerPane.this.inspection != null && UIPresetVisualizerPane.this.inspection.durationTicks > 0F)
            {
                int headX = stripX + Math.round(UIPresetVisualizerPane.this.getNormalizedPlayhead() * Math.max(0, stripW - 1));

                context.batcher.box(headX, y + 3, headX + 1, y + h - 3, 0xccffffff);
            }
        }
    }

    private static final class DetailLineRow extends UIElement
    {
        private final Icon icon;
        private final int accent;
        private final String label;
        private final String meta;

        private DetailLineRow(Icon icon, int accent, String label, String meta)
        {
            this.icon = icon;
            this.accent = accent;
            this.label = label;
            this.meta = meta;
            this.h(20);
        }

        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            int x = this.area.x;
            int y = this.area.y;
            int h = this.area.h;

            this.area.render(context.batcher, 0x33000000);
            context.batcher.box(x, y, x + 2, y + h, Colors.A100 | this.accent);
            context.batcher.icon(this.icon, Colors.LIGHTEST_GRAY, x + 11, y + h / 2, 0.5F, 0.5F);

            int metaW = this.meta.isEmpty() ? 0 : font.getWidth(this.meta) + 8;
            int maxW = Math.max(12, this.area.w - 24 - metaW);
            int textY = y + (h - font.getHeight()) / 2;

            context.batcher.textShadow(font.limitToWidth(this.label, maxW), x + 21, textY, Colors.WHITE);

            if (!this.meta.isEmpty())
            {
                context.batcher.text(this.meta, this.area.ex() - metaW + 4, textY, Colors.LIGHTEST_GRAY);
            }
        }
    }
}
