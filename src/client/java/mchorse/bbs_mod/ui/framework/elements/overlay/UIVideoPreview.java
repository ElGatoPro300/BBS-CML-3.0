package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.audio.AudioReader;
import mchorse.bbs_mod.audio.SoundBuffer;
import mchorse.bbs_mod.audio.SoundPlayer;
import mchorse.bbs_mod.audio.Wave;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUITreeEventListener;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.video.VideoCatalog;
import mchorse.bbs_mod.video.VideoCatalog.Entry;
import mchorse.bbs_mod.video.VideoFavorites;
import mchorse.bbs_mod.video.VideoPlayer;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Interactive right-hand live video preview pane for {@link UIVideoOverlayPanel}.
 * Uses {@link VideoPlayer} for async frame decoding and decodes preview audio off the render
 * thread so large videos never stall the UI.
 */
public final class UIVideoPreview extends UIElement implements IUITreeEventListener
{
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;
    private static final int HEADER_HEIGHT = 28;
    private static final int TRANSPORT_HEIGHT = 22;
    private static final int FOOTER_HEIGHT = 48;
    private static final float AUDIO_DRIFT_THRESHOLD = 0.25F;

    private final UILabel titleLabel;
    private final UIIcon favoriteButton;
    private final UIIcon playButton;
    private final UIIcon muteButton;
    private final UILabel metaLabel;
    private final UIButton renameButton;
    private final UIButton deleteButton;

    private final Area viewportArea = new Area();
    private final Area scrubArea = new Area();

    private Entry currentEntry;
    private Link currentLink;
    private boolean playing = true;
    private boolean muted;
    private boolean scrubbing;
    private float currentTime;
    private float knownDuration;
    private long lastNanos;

    /* Async preview audio state (decoded on background thread, uploaded on render thread). */
    private int audioGeneration;
    private volatile Wave pendingWave;
    private volatile int pendingWaveGen = -1;
    private SoundBuffer audioBuffer;
    private SoundPlayer audioPlayer;

    public UIVideoPreview(
        Consumer<Entry> onToggleFavorite,
        Consumer<Entry> onRename,
        Consumer<Entry> onDelete
    )
    {
        this.titleLabel = UI.label(IKey.EMPTY).color(Colors.WHITE);
        this.titleLabel.relative(this).xy(8, 7).w(1F, -36).h(14);

        this.favoriteButton = new UIIcon(Icons.FAVORITE, (b) ->
        {
            if (this.currentEntry != null && onToggleFavorite != null)
            {
                onToggleFavorite.accept(this.currentEntry);
            }
        });
        this.favoriteButton.relative(this).x(1F, -24).y(4).wh(20, 20);

        this.playButton = new UIIcon(() -> this.playing ? Icons.PAUSE : Icons.PLAY, (b) -> this.togglePlay());
        this.playButton.relative(this).x(8).y(1F, -(FOOTER_HEIGHT + TRANSPORT_HEIGHT + 4)).wh(20, TRANSPORT_HEIGHT);

        this.muteButton = new UIIcon(Icons.SOUND, (b) -> this.toggleMute());
        this.muteButton.relative(this).x(1F, -28).y(1F, -(FOOTER_HEIGHT + TRANSPORT_HEIGHT + 4)).wh(20, TRANSPORT_HEIGHT);

        this.metaLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.metaLabel.relative(this).x(8).y(1F, -FOOTER_HEIGHT + 2).w(1F, -16).h(14);

        this.renameButton = new UIButton(UIKeys.GENERAL_RENAME, (b) ->
        {
            if (this.currentEntry != null && onRename != null)
            {
                onRename.accept(this.currentEntry);
            }
        });
        this.renameButton.relative(this).x(8).y(1F, -26).w(0.5F, -10).h(20);

        this.deleteButton = new UIButton(UIKeys.GENERAL_REMOVE, (b) ->
        {
            if (this.currentEntry != null && onDelete != null)
            {
                onDelete.accept(this.currentEntry);
            }
        });
        this.deleteButton.relative(this).x(0.5F, 2).y(1F, -26).w(0.5F, -10).h(20);

        this.add(
            this.titleLabel,
            this.favoriteButton,
            this.playButton,
            this.muteButton,
            this.metaLabel,
            this.renameButton,
            this.deleteButton
        );

        this.updateMuteAppearance();
        this.clear();
    }

    public void show(Entry entry)
    {
        this.releaseMedia();
        this.currentEntry = entry;
        this.currentTime = 0F;
        this.knownDuration = 0F;
        this.scrubbing = false;
        this.lastNanos = System.nanoTime();

        if (entry == null)
        {
            this.clear();

            return;
        }

        this.currentLink = entry.missing() ? null : Link.create(entry.id());
        this.playing = !entry.missing();

        this.titleLabel.setVisible(true);
        this.favoriteButton.setVisible(true);
        this.playButton.setVisible(!entry.missing());
        this.muteButton.setVisible(!entry.missing());
        this.metaLabel.setVisible(true);
        this.titleLabel.label = IKey.constant(entry.displayName());
        this.metaLabel.label = entry.missing()
            ? UIKeys.OVERLAYS_VIDEOS_PREVIEW_MISSING
            : UIKeys.OVERLAYS_VIDEOS_META_BASIC.format(entry.formatBadge(), VideoCatalog.formatFileSize(entry.sizeBytes()));

        this.refreshState();

        if (this.currentLink != null)
        {
            this.startAsyncAudioDecode(this.currentLink);
        }
    }

    public void clear()
    {
        this.releaseMedia();
        this.currentEntry = null;
        this.currentLink = null;
        this.playing = false;
        this.scrubbing = false;
        this.currentTime = 0F;
        this.knownDuration = 0F;

        this.titleLabel.setVisible(false);
        this.favoriteButton.setVisible(false);
        this.playButton.setVisible(false);
        this.muteButton.setVisible(false);
        this.metaLabel.setVisible(false);
        this.renameButton.setVisible(false);
        this.deleteButton.setVisible(false);
    }

    public void refreshState()
    {
        if (this.currentEntry == null)
        {
            return;
        }

        boolean favorite = VideoFavorites.isFavorite(this.currentEntry.id());

        this.favoriteButton.iconColor(favorite ? STAR_ACTIVE_COLOR : Colors.WHITE);
        this.favoriteButton.tooltip(
            favorite ? UIKeys.OVERLAYS_VIDEOS_FAVORITE_REMOVE : UIKeys.OVERLAYS_VIDEOS_FAVORITE_ADD,
            Direction.LEFT
        );

        boolean canModify = !this.currentEntry.missing();

        this.renameButton.setVisible(canModify);
        this.deleteButton.setVisible(canModify);
    }

    public void releaseMedia()
    {
        this.audioGeneration += 1;
        this.pendingWave = null;
        this.pendingWaveGen = -1;
        this.disposeAudio();

        if (BBSModClient.getVideos() != null)
        {
            BBSModClient.getVideos().release(this);
        }
    }

    @Override
    public void onAddedToTree(UIElement element)
    {}

    @Override
    public void onRemovedFromTree(UIElement element)
    {
        this.releaseMedia();
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && this.currentLink != null)
        {
            if (this.scrubArea.isInside(context))
            {
                this.scrubbing = true;
                this.applyScrub(context.mouseX);

                return true;
            }

            if (this.viewportArea.isInside(context))
            {
                this.togglePlay();

                return true;
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        if (this.scrubbing)
        {
            this.scrubbing = false;
            this.lastNanos = System.nanoTime();
        }

        return super.subMouseReleased(context);
    }

    @Override
    public void render(UIContext context)
    {
        this.area.render(context.batcher, 0xff0d1118);
        this.updateAreas();

        if (this.scrubbing)
        {
            this.applyScrub(context.mouseX);
        }

        if (this.currentEntry == null)
        {
            this.renderCenteredMessage(context, this.area, UIKeys.OVERLAYS_VIDEOS_PREVIEW_EMPTY.get(), Colors.LIGHTEST_GRAY);
        }
        else if (this.currentEntry.missing())
        {
            this.viewportArea.render(context.batcher, Colors.A75);
            this.renderCenteredMessage(context, this.viewportArea, UIKeys.OVERLAYS_VIDEOS_PREVIEW_MISSING.get(), Colors.RED);
        }
        else
        {
            this.renderVideoAndTransport(context);
        }

        super.render(context);
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);
    }

    private void renderVideoAndTransport(UIContext context)
    {
        this.viewportArea.render(context.batcher, Colors.A100);
        this.consumePendingAudio();

        VideoPlayer player = this.currentLink == null ? null : BBSModClient.getVideos().getPlayer(this, this.currentLink);

        if (player == null || player.isInvalid())
        {
            this.pauseAudio();
            this.renderCenteredMessage(context, this.viewportArea, UIKeys.OVERLAYS_VIDEOS_PREVIEW_INVALID.get(), Colors.RED);
            this.renderScrubBar(context, 0F);

            return;
        }

        long now = System.nanoTime();
        float delta = this.lastNanos == 0L ? 0F : Math.min(0.1F, (now - this.lastNanos) / 1_000_000_000F);

        this.lastNanos = now;

        if (player.isValid())
        {
            this.knownDuration = Math.max(0F, player.getDuration());
            this.updateFullMetadata(player);
        }

        if (this.playing && !this.scrubbing)
        {
            this.currentTime += delta;

            if (this.knownDuration > 0F && this.currentTime >= this.knownDuration)
            {
                this.currentTime = this.currentTime % this.knownDuration;
            }
        }

        this.syncAudioPlayback();

        Texture texture = player.getFrame(Math.max(0F, this.currentTime));

        if (texture != null && texture.width > 0 && texture.height > 0)
        {
            float scale = Math.min(this.viewportArea.w / (float) texture.width, this.viewportArea.h / (float) texture.height);
            int w = Math.max(1, Math.round(texture.width * scale));
            int h = Math.max(1, Math.round(texture.height * scale));

            context.batcher.clip(this.viewportArea, context);
            context.batcher.texturedBox(
                texture.id, Colors.WHITE,
                this.viewportArea.mx(w), this.viewportArea.my(h), w, h,
                0, 0, texture.width, texture.height, texture.width, texture.height
            );
            context.batcher.unclip(context);
        }
        else
        {
            this.renderCenteredMessage(context, this.viewportArea, UIKeys.OVERLAYS_VIDEOS_PREVIEW_LOADING.get(), Colors.LIGHTEST_GRAY);
        }

        context.batcher.outline(this.viewportArea.x, this.viewportArea.y, this.viewportArea.ex(), this.viewportArea.ey(), Colors.A25);
        this.renderScrubBar(context, this.knownDuration);
    }

    private void renderScrubBar(UIContext context, float duration)
    {
        this.scrubArea.render(context.batcher, Colors.A75);

        int barX = this.scrubArea.x + 4;
        int barW = Math.max(1, this.scrubArea.w - 8);
        int barY = this.scrubArea.my() - 2;

        context.batcher.box(barX, barY, barX + barW, barY + 4, 0x44ffffff);

        float progress = duration > 0F ? MathUtils.clamp(this.currentTime / duration, 0F, 1F) : 0F;
        int fillW = Math.round(barW * progress);

        if (fillW > 0)
        {
            context.batcher.box(barX, barY, barX + fillW, barY + 4, BBSSettings.primaryColor(Colors.A100));
        }

        context.batcher.box(barX + fillW - 1, barY - 2, barX + fillW + 2, barY + 6, Colors.WHITE);

        String timeText = VideoCatalog.formatDuration(this.currentTime) + " / " + VideoCatalog.formatDuration(duration);
        FontRenderer font = context.batcher.getFont();
        int textW = font.getWidth(timeText);

        if (this.scrubArea.w > textW + 12)
        {
            context.batcher.textCard(
                timeText,
                this.scrubArea.ex() - textW - 4,
                this.scrubArea.y + (this.scrubArea.h - font.getHeight()) / 2,
                Colors.WHITE,
                Colors.A50
            );
        }
    }

    private void updateAreas()
    {
        int viewportTop = this.area.y + HEADER_HEIGHT;
        int transportY = this.area.ey() - FOOTER_HEIGHT - TRANSPORT_HEIGHT - 4;
        int viewportH = Math.max(24, transportY - viewportTop - 4);

        this.viewportArea.set(this.area.x + 8, viewportTop, Math.max(24, this.area.w - 16), viewportH);
        this.scrubArea.set(this.area.x + 32, transportY, Math.max(20, this.area.w - 64), TRANSPORT_HEIGHT);
    }

    private void updateFullMetadata(VideoPlayer player)
    {
        if (this.currentEntry == null || player.getWidth() <= 0 || player.getHeight() <= 0)
        {
            return;
        }

        String fpsText = player.getFps() > 0F
            ? String.format(Locale.ROOT, "%.0f", player.getFps())
            : "?";

        this.metaLabel.label = UIKeys.OVERLAYS_VIDEOS_META_FULL.format(
            player.getWidth(),
            player.getHeight(),
            fpsText,
            VideoCatalog.formatDuration(player.getDuration()),
            VideoCatalog.formatFileSize(this.currentEntry.sizeBytes())
        );
    }

    private void applyScrub(int mouseX)
    {
        if (this.knownDuration <= 0F || this.scrubArea.w <= 8)
        {
            return;
        }

        float ratio = MathUtils.clamp((mouseX - (this.scrubArea.x + 4)) / (float) (this.scrubArea.w - 8), 0F, 1F);

        this.currentTime = ratio * this.knownDuration;
        this.pauseAudio();
    }

    private void togglePlay()
    {
        this.playing = !this.playing;
        this.lastNanos = System.nanoTime();

        if (!this.playing)
        {
            this.pauseAudio();
        }
    }

    private void toggleMute()
    {
        this.muted = !this.muted;
        this.updateMuteAppearance();

        if (this.muted)
        {
            this.pauseAudio();
        }
    }

    private void updateMuteAppearance()
    {
        this.muteButton.iconColor(this.muted ? Colors.GRAY : Colors.WHITE);
        this.muteButton.tooltip(
            this.muted ? UIKeys.OVERLAYS_VIDEOS_PREVIEW_UNMUTE : UIKeys.OVERLAYS_VIDEOS_PREVIEW_MUTE,
            Direction.LEFT
        );
    }

    private void startAsyncAudioDecode(Link link)
    {
        final int gen = this.audioGeneration;
        Thread thread = new Thread(() ->
        {
            try
            {
                Wave wave = AudioReader.read(BBSMod.getProvider(), link);

                if (wave != null && wave.getBytesPerSample() > 2)
                {
                    wave = wave.convertTo16();
                }

                if (gen == this.audioGeneration && wave != null)
                {
                    this.pendingWave = wave;
                    this.pendingWaveGen = gen;
                }
            }
            catch (Exception ignored)
            {}
        }, "BBS-VideoPreview-Audio");

        thread.setDaemon(true);
        thread.start();
    }

    private void consumePendingAudio()
    {
        Wave wave = this.pendingWave;
        int gen = this.pendingWaveGen;

        if (wave == null)
        {
            return;
        }

        this.pendingWave = null;
        this.pendingWaveGen = -1;

        if (gen != this.audioGeneration)
        {
            return;
        }

        this.disposeAudio();

        try
        {
            this.audioBuffer = new SoundBuffer(null, wave, null);
            this.audioPlayer = new SoundPlayer(this.audioBuffer);
            this.audioPlayer.setRelative(true);
            this.audioPlayer.setVolume(1F);
        }
        catch (Exception ignored)
        {
            this.disposeAudio();
        }
    }

    private void syncAudioPlayback()
    {
        if (this.audioPlayer == null)
        {
            return;
        }

        if (!this.playing || this.muted || this.scrubbing)
        {
            this.pauseAudio();

            return;
        }

        float audioDuration = this.audioBuffer == null ? 0F : this.audioBuffer.getDuration();

        if (audioDuration <= 0F || this.currentTime >= audioDuration)
        {
            this.pauseAudio();

            return;
        }

        if (!this.audioPlayer.isPlaying())
        {
            this.audioPlayer.setPlaybackPosition(this.currentTime);
            this.audioPlayer.play();
        }
        else if (Math.abs(this.audioPlayer.getPlaybackPosition() - this.currentTime) > AUDIO_DRIFT_THRESHOLD)
        {
            this.audioPlayer.setPlaybackPosition(this.currentTime);
        }
    }

    private void pauseAudio()
    {
        if (this.audioPlayer != null && this.audioPlayer.isPlaying())
        {
            this.audioPlayer.pause();
        }
    }

    private void disposeAudio()
    {
        if (this.audioPlayer != null)
        {
            this.audioPlayer.delete();
            this.audioPlayer = null;
        }

        if (this.audioBuffer != null)
        {
            this.audioBuffer.delete();
            this.audioBuffer = null;
        }
    }

    private void renderCenteredMessage(UIContext context, Area target, String text, int color)
    {
        FontRenderer font = context.batcher.getFont();
        String trimmed = font.limitToWidth(text, Math.max(0, target.w - 12));
        int w = font.getWidth(trimmed);
        int h = font.getHeight();

        context.batcher.textShadow(trimmed, target.mx() - w / 2, target.my() - h / 2, color);
    }
}
