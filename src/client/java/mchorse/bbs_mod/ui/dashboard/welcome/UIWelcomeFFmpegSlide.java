package mchorse.bbs_mod.ui.dashboard.welcome;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.ClientFFmpegDownloader;
import mchorse.bbs_mod.ui.utils.NativeFolderPicker;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.io.File;
import java.nio.file.Path;

/**
 * Slide 3: FFmpeg encoder verification, manual file picker, and automatic download from CML-NEWS.
 */
public class UIWelcomeFFmpegSlide extends UIElement
{
    private static final int COLOR_FOUND = 0xFF44EE88;
    private static final int COLOR_ERROR = 0xFFFF5555;
    private static final int COLOR_HINT = 0xFF888899;
    private static final int COLOR_PROGRESS = 0xFF44AAFF;

    private final UILabel title;
    private final UILabel subtitle;
    private final UIElement actionsRow;
    private final UIButton pickButton;
    private final UIButton downloadButton;
    private final UIButton guideButton;
    private final ClientFFmpegDownloader downloader = new ClientFFmpegDownloader();

    private boolean available;
    private String lastCheckedPath = "";
    private String resolvedPath = "";
    private IKey statusMessage;
    private IKey errorMessage;
    private float downloadProgress = -1F;

    public UIWelcomeFFmpegSlide()
    {
        super();

        this.title = UI.label(UIKeys.WELCOME_TITLE).labelAnchor(0.5F, 0.5F);
        this.subtitle = UI.label(UIKeys.WELCOME_SUBTITLE_FFMPEG).labelAnchor(0.5F, 0.5F);
        this.subtitle.color(Colors.LIGHTER_GRAY, true);

        this.pickButton = new UIButton(UIKeys.WELCOME_FFMPEG_PICK, (b) -> this.pickFFmpegFile());
        this.downloadButton = new UIButton(UIKeys.GENERAL_DOWNLOAD, (b) -> this.toggleDownload());
        this.guideButton = new UIButton(UIKeys.WELCOME_TUTORIALS, (b) -> UIUtils.openWebLink(UIKeys.GENERAL_FFMPEG_ERROR_GUIDE_LINK.get()));

        this.pickButton.h(24);
        this.downloadButton.h(24);

        this.actionsRow = new UIElement();
        this.actionsRow.row(8);
        this.actionsRow.add(this.pickButton, this.downloadButton);

        this.title.relative(this).x(0.5F).y(12).w(1F).h(18).anchor(0.5F, 0F);
        this.subtitle.relative(this).x(0.5F).y(36).w(1F).h(14).anchor(0.5F, 0F);
        this.actionsRow.relative(this).x(0.5F).y(106).w(280).h(24).anchor(0.5F, 0F);
        this.guideButton.relative(this).x(0.5F).y(136).w(180).h(20).anchor(0.5F, 0F);

        this.add(this.title, this.subtitle, this.actionsRow, this.guideButton);

        this.refreshStatus();
    }

    public void refreshStatus()
    {
        this.lastCheckedPath = BBSSettings.videoEncoderPath.get();
        this.available = FFMpegUtils.checkFFMPEG();
        this.resolvedPath = FFMpegUtils.getFFMPEG();
    }

    private void pickFFmpegFile()
    {
        if (this.downloader.isRunning())
        {
            return;
        }

        File initial = this.resolveInitialPickerDirectory();

        this.pickButton.setEnabled(false);
        this.errorMessage = null;

        NativeFolderPicker.selectFile(UIKeys.GENERAL_FFMPEG_FIND, initial, (selected) ->
        {
            this.pickButton.setEnabled(!this.downloader.isRunning());

            if (selected == null)
            {
                return;
            }

            if (FFMpegUtils.checkExecutable(selected))
            {
                BBSSettings.videoEncoderPath.set(selected.getAbsolutePath());
                this.errorMessage = null;
                this.refreshStatus();
                UIUtils.playClick();
            }
            else
            {
                this.errorMessage = UIKeys.WELCOME_FFMPEG_INVALID_FILE;
            }
        });
    }

    private File resolveInitialPickerDirectory()
    {
        File current = new File(BBSSettings.videoEncoderPath.get());

        if (current.exists())
        {
            return current;
        }

        File managedDir = FFMpegUtils.getManagedDirectory().toFile();

        if (managedDir.isDirectory())
        {
            return managedDir;
        }

        return BBSMod.getGameFolder();
    }

    private void toggleDownload()
    {
        if (this.downloader.isRunning())
        {
            this.downloader.cancel();

            return;
        }

        this.errorMessage = null;
        this.statusMessage = UIKeys.WELCOME_FFMPEG_FETCHING;
        this.downloadProgress = -1F;
        this.updateControlsState(true);

        boolean started = this.downloader.start(new ClientFFmpegDownloader.Listener()
        {
            @Override
            public void onProgress(IKey status, float progress)
            {
                UIWelcomeFFmpegSlide.this.statusMessage = status;
                UIWelcomeFFmpegSlide.this.downloadProgress = progress;
            }

            @Override
            public void onSuccess(Path installedPath)
            {
                UIWelcomeFFmpegSlide.this.statusMessage = null;
                UIWelcomeFFmpegSlide.this.errorMessage = null;
                UIWelcomeFFmpegSlide.this.downloadProgress = 1F;
                UIWelcomeFFmpegSlide.this.updateControlsState(false);
                UIWelcomeFFmpegSlide.this.refreshStatus();
                UIUtils.playClick();
            }

            @Override
            public void onError(IKey error)
            {
                UIWelcomeFFmpegSlide.this.statusMessage = null;
                UIWelcomeFFmpegSlide.this.errorMessage = error;
                UIWelcomeFFmpegSlide.this.downloadProgress = -1F;
                UIWelcomeFFmpegSlide.this.updateControlsState(false);
                UIWelcomeFFmpegSlide.this.refreshStatus();
            }

            @Override
            public void onCancelled()
            {
                UIWelcomeFFmpegSlide.this.statusMessage = null;
                UIWelcomeFFmpegSlide.this.errorMessage = null;
                UIWelcomeFFmpegSlide.this.downloadProgress = -1F;
                UIWelcomeFFmpegSlide.this.updateControlsState(false);
                UIWelcomeFFmpegSlide.this.refreshStatus();
            }
        });

        if (!started)
        {
            this.updateControlsState(false);
        }
    }

    private void updateControlsState(boolean downloading)
    {
        this.pickButton.setEnabled(!downloading);
        this.downloadButton.label = downloading ? UIKeys.GENERAL_CANCEL : UIKeys.GENERAL_DOWNLOAD;
    }

    private void renderProgressBar(UIContext context, int cx, int barY)
    {
        int barW = 240;
        int barH = 5;
        int barX = cx - barW / 2;

        context.batcher.box(barX, barY, barX + barW, barY + barH, 0x44FFFFFF);

        if (this.downloadProgress >= 0F)
        {
            int fillW = Math.round(barW * this.downloadProgress);

            if (fillW > 0)
            {
                context.batcher.box(barX, barY, barX + fillW, barY + barH, COLOR_PROGRESS);
            }
        }
        else
        {
            int sweepW = 60;
            float phase = (System.currentTimeMillis() % 1200L) / 1200F;
            int offset = Math.round((barW - sweepW) * phase);

            context.batcher.box(barX + offset, barY, barX + offset + sweepW, barY + barH, COLOR_PROGRESS);
        }
    }

    @Override
    public void render(UIContext context)
    {
        String currentPath = BBSSettings.videoEncoderPath.get();

        if (!currentPath.equals(this.lastCheckedPath) && !this.downloader.isRunning())
        {
            this.refreshStatus();
        }

        FontRenderer font = context.batcher.getFont();
        int cx = this.area.mx();
        int statusY = this.area.y + 62;

        if (this.downloader.isRunning() && this.statusMessage != null)
        {
            String text = font.limitToWidth(this.statusMessage.get(), this.area.w - 30);

            context.batcher.text(text, cx - font.getWidth(text) / 2, statusY, Colors.WHITE, true);
            this.renderProgressBar(context, cx, statusY + 18);
        }
        else if (this.errorMessage != null)
        {
            String text = "\u2716 " + font.limitToWidth(this.errorMessage.get(), this.area.w - 40);

            context.batcher.text(text, cx - font.getWidth(text) / 2, statusY, COLOR_ERROR, true);

            String hintText = this.resolvedPath.isEmpty() ? UIKeys.WELCOME_FFMPEG_NO_PATH.get() : this.resolvedPath;
            String hint = font.limitToWidth(hintText, this.area.w - 40);

            context.batcher.text(hint, cx - font.getWidth(hint) / 2, statusY + 16, COLOR_HINT, true);
        }
        else if (this.available)
        {
            String text = "\u2714 " + UIKeys.WELCOME_FFMPEG_FOUND.get();

            context.batcher.text(text, cx - font.getWidth(text) / 2, statusY, COLOR_FOUND, true);

            String displayPath = this.resolvedPath.isEmpty() ? currentPath : this.resolvedPath;
            String pathShort = font.limitToWidth(displayPath, this.area.w - 40);

            context.batcher.text(pathShort, cx - font.getWidth(pathShort) / 2, statusY + 16, COLOR_HINT, true);
        }
        else
        {
            String text = "\u2716 " + UIKeys.WELCOME_FFMPEG_NOT_FOUND.get();

            context.batcher.text(text, cx - font.getWidth(text) / 2, statusY, COLOR_ERROR, true);

            String hintText = currentPath.isEmpty() ? UIKeys.WELCOME_FFMPEG_NO_PATH.get() : currentPath;
            String hint = font.limitToWidth(hintText, this.area.w - 40);

            context.batcher.text(hint, cx - font.getWidth(hint) / 2, statusY + 16, COLOR_HINT, true);
        }

        super.render(context);
    }
}
