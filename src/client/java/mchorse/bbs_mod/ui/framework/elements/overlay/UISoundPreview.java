package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.audio.ColorCode;
import mchorse.bbs_mod.audio.SoundCatalog;
import mchorse.bbs_mod.audio.SoundCatalog.Entry;
import mchorse.bbs_mod.audio.SoundLikeManager;
import mchorse.bbs_mod.audio.SoundPlayer;
import mchorse.bbs_mod.audio.VanillaSoundSource;
import mchorse.bbs_mod.audio.Wave;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.screenplay.UIAudioPlayer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

/**
 * Right-hand audio preview and details pane for {@link UISoundOverlayPanel}:
 * hosts an interactive waveform player, audio metadata, favorite toggle, and import/file actions.
 */
public final class UISoundPreview extends UIElement
{
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;
    private static final int WAVEFORM_HEIGHT = 56;

    public final UIAudioPlayer player;

    private final SoundLikeManager likeManager;
    private final UILabel titleLabel;
    private final UILabel pathLabel;
    private final UILabel metaLabel;
    private final UILabel emptyLabel;
    private final UIIcon favoriteButton;
    private final UIButton importButton;
    private final UIButton renameButton;
    private final UIButton deleteButton;

    private Entry currentEntry;

    public UISoundPreview(
        SoundLikeManager likeManager,
        Consumer<Entry> onToggleFavorite,
        Consumer<Entry> onImport,
        Consumer<Entry> onRename,
        Consumer<Entry> onDelete
    )
    {
        this.likeManager = likeManager;

        this.titleLabel = UI.label(IKey.EMPTY).color(Colors.WHITE);
        this.titleLabel.relative(this).xy(8, 8).w(1F, -36).h(14);

        this.favoriteButton = new UIIcon(Icons.FAVORITE, (b) ->
        {
            if (this.currentEntry != null && onToggleFavorite != null)
            {
                onToggleFavorite.accept(this.currentEntry);
            }
        });
        this.favoriteButton.relative(this).x(1F, -24).y(5).wh(20, 20);

        this.pathLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.pathLabel.relative(this).xy(8, 24).w(1F, -16).h(12);

        this.player = new UIAudioPlayer();
        this.player.relative(this).xy(8, 44).w(1F, -16).h(WAVEFORM_HEIGHT);

        this.metaLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.metaLabel.relative(this).xy(8, 44 + WAVEFORM_HEIGHT + 8).w(1F, -16).h(14);

        this.importButton = new UIButton(UIKeys.OVERLAYS_SOUNDS_IMPORT_USE, (b) ->
        {
            if (this.currentEntry != null && onImport != null)
            {
                onImport.accept(this.currentEntry);
            }
        });
        this.importButton.relative(this).x(8).y(1F, -28).w(1F, -16).h(20);

        this.renameButton = new UIButton(UIKeys.GENERAL_RENAME, (b) ->
        {
            if (this.currentEntry != null && onRename != null)
            {
                onRename.accept(this.currentEntry);
            }
        });
        this.renameButton.relative(this).x(8).y(1F, -28).w(0.5F, -10).h(20);

        this.deleteButton = new UIButton(UIKeys.GENERAL_REMOVE, (b) ->
        {
            if (this.currentEntry != null && onDelete != null)
            {
                onDelete.accept(this.currentEntry);
            }
        });
        this.deleteButton.relative(this).x(0.5F, 2).y(1F, -28).w(0.5F, -10).h(20);

        this.emptyLabel = UI.label(UIKeys.OVERLAYS_SOUNDS_PREVIEW_EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this).xy(8, 8).w(1F, -16).h(1F, -16);

        this.add(
            this.titleLabel,
            this.favoriteButton,
            this.pathLabel,
            this.player,
            this.metaLabel,
            this.importButton,
            this.renameButton,
            this.deleteButton,
            this.emptyLabel
        );

        this.clear();
    }

    public void show(Entry entry, Wave wave, List<ColorCode> colorCodes, boolean autoPlay)
    {
        this.currentEntry = entry;

        if (entry == null)
        {
            this.clear();

            return;
        }

        this.emptyLabel.setVisible(false);
        this.titleLabel.setVisible(true);
        this.pathLabel.setVisible(true);
        this.favoriteButton.setVisible(true);
        this.player.setVisible(true);
        this.metaLabel.setVisible(true);

        this.titleLabel.label = IKey.constant(entry.displayName());
        this.pathLabel.label = IKey.constant(entry.id());

        if (wave != null)
        {
            this.player.loadAudio(wave, colorCodes);

            String duration = SoundCatalog.formatDuration(wave.getDuration());
            String channels = wave.numChannels == 1
                ? UIKeys.OVERLAYS_SOUNDS_CHANNELS_MONO.get()
                : UIKeys.OVERLAYS_SOUNDS_CHANNELS_STEREO.get();

            this.metaLabel.label = UIKeys.OVERLAYS_SOUNDS_META_FORMAT.format(duration, wave.sampleRate, channels);

            if (autoPlay && this.player.getPlayer() != null)
            {
                this.player.getPlayer().play();
            }
        }
        else
        {
            this.player.delete();
            this.metaLabel.label = entry.missing() ? UIKeys.OVERLAYS_SOUNDS_PREVIEW_MISSING : IKey.EMPTY;
        }

        this.refreshState();
    }

    public void clear()
    {
        this.currentEntry = null;
        this.stop();
        this.player.delete();

        this.emptyLabel.setVisible(true);
        this.titleLabel.setVisible(false);
        this.pathLabel.setVisible(false);
        this.favoriteButton.setVisible(false);
        this.player.setVisible(false);
        this.metaLabel.setVisible(false);
        this.importButton.setVisible(false);
        this.renameButton.setVisible(false);
        this.deleteButton.setVisible(false);
    }

    public void stop()
    {
        SoundPlayer current = this.player.getPlayer();

        if (current != null)
        {
            current.stop();
        }
    }

    public void refreshState()
    {
        if (this.currentEntry == null)
        {
            return;
        }

        boolean favorite = this.likeManager != null && this.likeManager.isSoundLiked(this.currentEntry.id());

        this.favoriteButton.iconColor(favorite ? STAR_ACTIVE_COLOR : Colors.WHITE);
        this.favoriteButton.tooltip(
            favorite ? UIKeys.OVERLAYS_SOUNDS_FAVORITE_REMOVE : UIKeys.OVERLAYS_SOUNDS_FAVORITE_ADD,
            Direction.LEFT
        );

        if (!this.currentEntry.local())
        {
            boolean imported = VanillaSoundSource.getImportedLink(this.currentEntry) != null;

            this.importButton.label = imported ? UIKeys.OVERLAYS_SOUNDS_USE_IMPORTED : UIKeys.OVERLAYS_SOUNDS_IMPORT_USE;
            this.importButton.setVisible(true);
            this.renameButton.setVisible(false);
            this.deleteButton.setVisible(false);
        }
        else
        {
            boolean canModify = !this.currentEntry.missing();

            this.importButton.setVisible(false);
            this.renameButton.setVisible(canModify);
            this.deleteButton.setVisible(canModify);
        }
    }

    @Override
    public void render(UIContext context)
    {
        this.area.render(context.batcher, 0xff0d1118);

        super.render(context);

        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);
    }
}
