package mchorse.bbs_mod.ui.film.converter;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.converter.io.GradualFilmConverter;
import mchorse.bbs_mod.film.converter.io.WorldFilmScanner;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Warning, confirmation, and live gradual-progress overlay for converting
 * CML 2.0 films across all worlds to CML 3.0.
 */
public class UICml2MigrationOverlay extends UIOverlayPanel
{
    private static final int COLOR_SUCCESS = 0xFF44EE88;
    private static final int COLOR_WARN = 0xFFFFBB44;
    private static final int COLOR_ERROR = 0xFFFF5555;
    private static final int COLOR_HINT = 0xFF99A3B5;
    private static final int COLOR_PROGRESS = 0xFF44AAFF;

    private final UIText warningText;
    private final UIToggle includeAmbiguous;
    private final UIToggle unifyRotations;
    private final UIButton proceedButton;
    private final UIButton cancelButton;
    private final UIElement footer;

    private GradualFilmConverter.State lastState;

    public UICml2MigrationOverlay()
    {
        super(UIKeys.CML2_MIGRATION_TITLE);

        this.warningText = new UIText(UIKeys.CML2_MIGRATION_WARNING).color(Colors.WHITE, true);
        this.includeAmbiguous = new UIToggle(UIKeys.CML2_MIGRATION_INCLUDE_AMBIGUOUS, true, (b) -> this.syncControls());
        this.unifyRotations = new UIToggle(UIKeys.CML2_MIGRATION_UNIFY_ROTATIONS, false, null);

        this.proceedButton = new UIButton(UIKeys.CML2_MIGRATION_PROCEED, (b) -> this.onProceed());
        this.cancelButton = new UIButton(UIKeys.GENERAL_CANCEL, (b) -> this.onCancel());

        this.warningText.relative(this.content).x(12).y(10).w(1F, -24).h(74);
        this.includeAmbiguous.relative(this.content).x(12).y(88).w(1F, -24).h(18);
        this.unifyRotations.relative(this.content).x(12).y(110).w(1F, -24).h(18);

        this.footer = UI.row(8, this.proceedButton, this.cancelButton);
        this.footer.relative(this.content).x(12).y(1F, -30).w(1F, -24).h(20);

        this.content.add(this.warningText, this.includeAmbiguous, this.unifyRotations, this.footer);

        GradualFilmConverter converter = BBSModClient.getFilmConverter();

        if (!converter.isBusy())
        {
            converter.scanAsync(BBSMod.getGameFolder().toPath(), BBSMod.getAssetsFolder().toPath());
        }

        this.syncControls();
    }

    private void onProceed()
    {
        GradualFilmConverter converter = BBSModClient.getFilmConverter();
        GradualFilmConverter.Snapshot snap = converter.getSnapshot();

        if (snap.state() == GradualFilmConverter.State.READY && snap.scan() != null)
        {
            int count = snap.scan().totalConvertible(this.includeAmbiguous.getValue());

            if (count > 0)
            {
                UIUtils.playClick();
                converter.startAsync(snap.scan(), this.includeAmbiguous.getValue(), this.unifyRotations.getValue());
                this.syncControls();
            }
        }
        else if (!snap.isBusy())
        {
            UIUtils.playClick();
            converter.scanAsync(BBSMod.getGameFolder().toPath(), BBSMod.getAssetsFolder().toPath());
            this.syncControls();
        }
    }

    private void onCancel()
    {
        GradualFilmConverter converter = BBSModClient.getFilmConverter();

        if (converter.isBusy())
        {
            converter.cancel();
            UIUtils.playClick();
            this.syncControls();

            return;
        }

        this.close();
    }

    private void syncControls()
    {
        GradualFilmConverter.Snapshot snap = BBSModClient.getFilmConverter().getSnapshot();
        GradualFilmConverter.State state = snap.state();

        this.lastState = state;

        boolean editable = state == GradualFilmConverter.State.READY;

        this.includeAmbiguous.setEnabled(editable);
        this.unifyRotations.setEnabled(editable);

        if (state == GradualFilmConverter.State.READY && snap.scan() != null)
        {
            int total = snap.scan().totalConvertible(this.includeAmbiguous.getValue());

            this.proceedButton.label = UIKeys.CML2_MIGRATION_PROCEED;
            this.proceedButton.setEnabled(total > 0);
            this.cancelButton.label = UIKeys.GENERAL_CANCEL;
        }
        else if (snap.isBusy())
        {
            this.proceedButton.label = UIKeys.CML2_MIGRATION_PROCEED;
            this.proceedButton.setEnabled(false);
            this.cancelButton.label = UIKeys.GENERAL_CANCEL;
        }
        else
        {
            this.proceedButton.label = UIKeys.CML2_MIGRATION_RESCAN;
            this.proceedButton.setEnabled(true);
            this.cancelButton.label = UIKeys.GENERAL_CLOSE;
        }
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        super.renderBackground(context);
    }

    @Override
    public void render(UIContext context)
    {
        GradualFilmConverter.Snapshot snap = BBSModClient.getFilmConverter().getSnapshot();

        if (snap.state() != this.lastState)
        {
            this.syncControls();
        }

        super.render(context);

        FontRenderer font = context.batcher.getFont();
        int left = this.content.area.x + 12;
        int width = Math.max(40, this.content.area.w - 24);
        int statusY = this.content.area.y + 138;

        this.renderStatus(context, font, snap, left, statusY, width);
    }

    private void renderStatus(UIContext context, FontRenderer font, GradualFilmConverter.Snapshot snap, int left, int y, int width)
    {
        GradualFilmConverter.State state = snap.state();

        if (state == GradualFilmConverter.State.SCANNING)
        {
            context.batcher.text(font.limitToWidth(UIKeys.CML2_MIGRATION_SCANNING.get(), width), left, y, Colors.WHITE, true);
            this.renderBar(context, left, y + 14, width, -1F);

            return;
        }

        if (state == GradualFilmConverter.State.READY && snap.scan() != null)
        {
            WorldFilmScanner.ScanResult scan = snap.scan();
            int total = scan.totalConvertible(this.includeAmbiguous.getValue());

            if (total == 0)
            {
                String none = "\u2714 " + UIKeys.CML2_MIGRATION_NONE_FOUND.format(scan.worldsScanned(), scan.modernCount()).get();

                context.batcher.text(font.limitToWidth(none, width), left, y, COLOR_SUCCESS, true);
            }
            else
            {
                String found = UIKeys.CML2_MIGRATION_FOUND.format(
                    total, scan.worldsScanned(), scan.legacyFilms().size(), scan.ambiguousFilms().size()
                ).get();

                context.batcher.text(font.limitToWidth(found, width), left, y, COLOR_WARN, true);
            }

            String hint = UIKeys.CML2_MIGRATION_BACKUP_HINT.get();

            context.batcher.text(font.limitToWidth(hint, width), left, y + 14, COLOR_HINT, true);

            return;
        }

        if (state == GradualFilmConverter.State.RUNNING)
        {
            String label = UIKeys.CML2_MIGRATION_PROGRESS.format(snap.processed(), snap.total()).get();

            context.batcher.text(font.limitToWidth(label, width), left, y, Colors.WHITE, true);
            this.renderBar(context, left, y + 14, width, snap.progress());

            if (!snap.currentFilm().isEmpty())
            {
                String current = snap.currentScope() + " / " + snap.currentFilm();

                context.batcher.text(font.limitToWidth(current, width), left, y + 24, COLOR_HINT, true);
            }

            return;
        }

        if (state == GradualFilmConverter.State.COMPLETED)
        {
            String done = "\u2714 " + UIKeys.CML2_MIGRATION_DONE.format(snap.converted(), snap.warnings(), snap.failed()).get();

            context.batcher.text(font.limitToWidth(done, width), left, y, COLOR_SUCCESS, true);
            this.renderBar(context, left, y + 14, width, 1F);

            return;
        }

        if (state == GradualFilmConverter.State.CANCELLED)
        {
            String cancelled = UIKeys.CML2_MIGRATION_CANCELLED.format(snap.converted(), snap.total()).get();

            context.batcher.text(font.limitToWidth(cancelled, width), left, y, COLOR_WARN, true);

            return;
        }

        if (state == GradualFilmConverter.State.FAILED)
        {
            String failed = "\u2716 " + UIKeys.CML2_MIGRATION_FAILED.format(snap.error()).get();

            context.batcher.text(font.limitToWidth(failed, width), left, y, COLOR_ERROR, true);
        }
    }

    private void renderBar(UIContext context, int x, int y, int width, float progress)
    {
        int height = 5;

        context.batcher.box(x, y, x + width, y + height, 0x44FFFFFF);

        if (progress >= 0F)
        {
            int fill = Math.round(width * progress);

            if (fill > 0)
            {
                context.batcher.box(x, y, x + fill, y + height, COLOR_PROGRESS);
            }
        }
        else
        {
            int sweep = Math.min(60, width / 3);
            float phase = (System.currentTimeMillis() % 1200L) / 1200F;
            int offset = Math.round((width - sweep) * phase);

            context.batcher.box(x + offset, y, x + offset + sweep, y + height, COLOR_PROGRESS);
        }
    }
}
