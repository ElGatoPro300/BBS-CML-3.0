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
import mchorse.bbs_mod.ui.utils.UIProgressBarRenderer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.PoseManager;

/**
 * Converts the CML 2.0 and BBS FS films of all worlds and the presets of the installation to CML 3.0: the ones picked in its list, with
 * their progress.
 */
public class UICml2MigrationOverlay extends UIOverlayPanel
{
    public static final int WIDTH = 360;
    public static final int HEIGHT = 340;

    private static final int COLOR_SUCCESS = 0xFF44EE88;
    private static final int COLOR_WARN = 0xFFFFBB44;
    private static final int COLOR_ERROR = 0xFFFF5555;
    private static final int COLOR_HINT = 0xFF99A3B5;

    private final UIText warningText;
    private final UIToggle unifyRotations;
    private final UIButton proceedButton;
    private final UIButton cancelButton;
    private final UICml2ConversionList list;
    private final UIElement tickRow;
    private final UIElement footer;

    private GradualFilmConverter.State lastState;

    public UICml2MigrationOverlay()
    {
        super(UIKeys.CML2_MIGRATION_TITLE);

        this.warningText = new UIText(UIKeys.CML2_MIGRATION_WARNING).color(Colors.WHITE, true);
        this.unifyRotations = new UIToggle(UIKeys.CML2_MIGRATION_UNIFY_ROTATIONS, false, null);

        this.proceedButton = new UIButton(UIKeys.CML2_MIGRATION_PROCEED, (b) -> this.onProceed());
        this.cancelButton = new UIButton(UIKeys.GENERAL_CANCEL, (b) -> this.onCancel());

        this.list = new UICml2ConversionList();
        this.tickRow = UI.row(8,
            new UIButton(UIKeys.CML2_MIGRATION_SELECT_ALL, (b) -> this.list.tickAll(true)),
            new UIButton(UIKeys.CML2_MIGRATION_SELECT_NONE, (b) -> this.list.tickAll(false))
        );

        this.warningText.relative(this.content).x(12).y(6).w(1F, -24).h(68);
        this.unifyRotations.relative(this.content).x(12).y(78).w(1F, -24).h(18);
        this.tickRow.relative(this.content).x(12).y(100).w(1F, -24).h(18);
        this.list.relative(this.content).x(12).y(122).w(1F, -24).h(1F, -192);

        this.footer = UI.row(8, this.proceedButton, this.cancelButton);
        this.footer.relative(this.content).x(12).y(1F, -30).w(1F, -24).h(20);

        this.content.add(this.warningText, this.unifyRotations, this.tickRow, this.list, this.footer);

        GradualFilmConverter converter = BBSModClient.getFilmConverter();

        if (!converter.isBusy())
        {
            this.scan();
        }

        else if (converter.getSnapshot().state() == GradualFilmConverter.State.READY && converter.getSnapshot().scan() != null)
        {
            this.list.fill(converter.getSnapshot().scan(), converter.getPresets());
            this.lastState = GradualFilmConverter.State.READY;
        }

        this.syncControls();
    }

    private void scan()
    {
        BBSModClient.getFilmConverter().scanAsync(BBSMod.getGameFolder().toPath(), BBSMod.getAssetsFolder().toPath(), BBSMod.getSettingsFolder().toPath());
    }

    private void onProceed()
    {
        GradualFilmConverter converter = BBSModClient.getFilmConverter();
        GradualFilmConverter.Snapshot snap = converter.getSnapshot();

        if (snap.state() == GradualFilmConverter.State.READY && snap.scan() != null)
        {
            if (this.list.hasTicked())
            {
                UIUtils.playClick();
                converter.startAsync(snap.scan(), this.list.getFilms(), this.list.getPresets(), this.unifyRotations.getValue());
                this.syncControls();
            }
        }
        else if (!snap.isBusy())
        {
            UIUtils.playClick();
            this.scan();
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

        this.list.setVisible(editable);
        this.tickRow.setVisible(editable);
        this.unifyRotations.setEnabled(editable);

        if (state == GradualFilmConverter.State.READY && snap.scan() != null)
        {
            this.proceedButton.label = UIKeys.CML2_MIGRATION_PROCEED;
            this.proceedButton.setEnabled(this.list.hasTicked());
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
            if (snap.state() == GradualFilmConverter.State.READY && snap.scan() != null)
            {
                this.list.fill(snap.scan(), BBSModClient.getFilmConverter().getPresets());
            }
            else if (snap.state() == GradualFilmConverter.State.COMPLETED || snap.state() == GradualFilmConverter.State.CANCELLED)
            {
                /* The poses of the models are kept once read */
                PoseManager.INSTANCE.clear();
            }

            this.syncControls();
        }

        if (snap.state() == GradualFilmConverter.State.READY)
        {
            this.proceedButton.setEnabled(this.list.hasTicked());
        }

        super.render(context);

        FontRenderer font = context.batcher.getFont();
        int left = this.content.area.x + 12;
        int width = Math.max(40, this.content.area.w - 24);
        /* Under the list while it is there, else where it was */
        int statusY = snap.state() == GradualFilmConverter.State.READY ? this.content.area.ey() - 62 : this.content.area.y + 106;

        this.renderStatus(context, font, snap, left, statusY, width);
    }

    private void renderStatus(UIContext context, FontRenderer font, GradualFilmConverter.Snapshot snap, int left, int y, int width)
    {
        GradualFilmConverter.State state = snap.state();

        if (state == GradualFilmConverter.State.SCANNING)
        {
            context.batcher.text(font.limitToWidth(UIKeys.CML2_MIGRATION_SCANNING.get(), width), left, y, Colors.WHITE, true);
            UIProgressBarRenderer.render(context, left, y + 14, width, -1F);

            return;
        }

        if (state == GradualFilmConverter.State.READY && snap.scan() != null)
        {
            WorldFilmScanner.ScanResult scan = snap.scan();
            int films = scan.totalConvertible(true);
            int presets = BBSModClient.getFilmConverter().getPresets().size();

            if (films + presets == 0)
            {
                String none = "\u2714 " + UIKeys.CML2_MIGRATION_NONE_FOUND.get();

                context.batcher.text(font.limitToWidth(none, width), left, y, COLOR_SUCCESS, true);
            }
            else
            {
                String found = UIKeys.CML2_MIGRATION_FOUND.format(films, presets).get();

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
            UIProgressBarRenderer.render(context, left, y + 14, width, snap.progress());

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
            UIProgressBarRenderer.render(context, left, y + 14, width, 1F);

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
}
