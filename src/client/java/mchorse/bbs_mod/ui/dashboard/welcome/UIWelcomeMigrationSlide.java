package mchorse.bbs_mod.ui.dashboard.welcome;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.converter.io.GradualFilmConverter;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.converter.UICml2MigrationOverlay;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Welcome slide asking if the user wants to convert all CML 2.0 films
 * across their worlds gradually to CML 3.0, or skip and resume later in Settings.
 */
public class UIWelcomeMigrationSlide extends UIElement
{
    private static final int COLOR_SUCCESS = 0xFF44EE88;
    private static final int COLOR_WARN = 0xFFFFBB44;
    private static final int COLOR_ERROR = 0xFFFF5555;
    private static final int COLOR_HINT = 0xFF888899;
    private static final int COLOR_PROGRESS = 0xFF44AAFF;

    private final UILabel title;
    private final UILabel subtitle;
    private final UIElement actionsRow;
    private final UIButton convertButton;
    private final UIButton skipButton;
    private final Runnable onSkip;

    public UIWelcomeMigrationSlide(Runnable onSkip)
    {
        super();

        this.onSkip = onSkip;

        this.title = UI.label(UIKeys.WELCOME_TITLE).labelAnchor(0.5F, 0.5F);
        this.subtitle = UI.label(UIKeys.WELCOME_SUBTITLE_MIGRATION).labelAnchor(0.5F, 0.5F);
        this.subtitle.color(Colors.LIGHTER_GRAY, true);

        this.convertButton = new UIButton(UIKeys.WELCOME_MIGRATION_CONVERT, (b) -> this.openMigrationOverlay());
        this.skipButton = new UIButton(UIKeys.WELCOME_MIGRATION_SKIP, (b) -> this.skipStep());

        this.convertButton.h(24);
        this.skipButton.h(24);

        this.actionsRow = new UIElement();
        this.actionsRow.row(8);
        this.actionsRow.add(this.convertButton, this.skipButton);

        this.title.relative(this).x(0.5F).y(12).w(1F).h(18).anchor(0.5F, 0F);
        this.subtitle.relative(this).x(0.5F).y(36).w(1F).h(14).anchor(0.5F, 0F);
        this.actionsRow.relative(this).x(0.5F).y(122).w(292).h(24).anchor(0.5F, 0F);

        this.add(this.title, this.subtitle, this.actionsRow);
    }

    private void openMigrationOverlay()
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        UIUtils.playClick();
        UIOverlay.addOverlay(context, new UICml2MigrationOverlay(), 360, 230);
    }

    private void skipStep()
    {
        if (this.onSkip != null)
        {
            this.onSkip.run();
        }
    }

    private void renderProgressBar(UIContext context, int cx, int barY, float progress)
    {
        int barW = 240;
        int barH = 5;
        int barX = cx - barW / 2;

        context.batcher.box(barX, barY, barX + barW, barY + barH, 0x44FFFFFF);

        if (progress >= 0F)
        {
            int fillW = Math.round(barW * progress);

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
        GradualFilmConverter.Snapshot snap = BBSModClient.getFilmConverter().getSnapshot();
        FontRenderer font = context.batcher.getFont();
        int cx = this.area.mx();
        int statusY = this.area.y + 62;
        int maxWidth = this.area.w - 30;

        if (snap.state() == GradualFilmConverter.State.SCANNING)
        {
            String text = font.limitToWidth(UIKeys.CML2_MIGRATION_SCANNING.get(), maxWidth);

            context.batcher.text(text, cx - font.getWidth(text) / 2, statusY, Colors.WHITE, true);
            this.renderProgressBar(context, cx, statusY + 18, -1F);
        }
        else if (snap.state() == GradualFilmConverter.State.RUNNING)
        {
            String text = font.limitToWidth(UIKeys.CML2_MIGRATION_PROGRESS.format(snap.processed(), snap.total()).get(), maxWidth);

            context.batcher.text(text, cx - font.getWidth(text) / 2, statusY, Colors.WHITE, true);
            this.renderProgressBar(context, cx, statusY + 18, snap.progress());

            if (!snap.currentFilm().isEmpty())
            {
                String current = font.limitToWidth(snap.currentScope() + " / " + snap.currentFilm(), maxWidth);

                context.batcher.text(current, cx - font.getWidth(current) / 2, statusY + 28, COLOR_HINT, true);
            }
        }
        else if (snap.state() == GradualFilmConverter.State.COMPLETED)
        {
            String text = "\u2714 " + font.limitToWidth(UIKeys.CML2_MIGRATION_DONE.format(snap.converted(), snap.warnings(), snap.failed()).get(), maxWidth - 16);

            context.batcher.text(text, cx - font.getWidth(text) / 2, statusY, COLOR_SUCCESS, true);

            String hint = font.limitToWidth(UIKeys.WELCOME_MIGRATION_SETTINGS_HINT.get(), maxWidth);

            context.batcher.text(hint, cx - font.getWidth(hint) / 2, statusY + 18, COLOR_HINT, true);
        }
        else if (snap.state() == GradualFilmConverter.State.CANCELLED)
        {
            String text = font.limitToWidth(UIKeys.CML2_MIGRATION_CANCELLED.format(snap.converted(), snap.total()).get(), maxWidth);

            context.batcher.text(text, cx - font.getWidth(text) / 2, statusY, COLOR_WARN, true);

            String hint = font.limitToWidth(UIKeys.WELCOME_MIGRATION_SETTINGS_HINT.get(), maxWidth);

            context.batcher.text(hint, cx - font.getWidth(hint) / 2, statusY + 18, COLOR_HINT, true);
        }
        else if (snap.state() == GradualFilmConverter.State.FAILED)
        {
            String text = "\u2716 " + font.limitToWidth(UIKeys.CML2_MIGRATION_FAILED.format(snap.error()).get(), maxWidth - 16);

            context.batcher.text(text, cx - font.getWidth(text) / 2, statusY, COLOR_ERROR, true);
        }
        else
        {
            String line1 = font.limitToWidth(UIKeys.WELCOME_MIGRATION_PROMPT.get(), maxWidth);
            String line2 = font.limitToWidth(UIKeys.WELCOME_MIGRATION_SETTINGS_HINT.get(), maxWidth);

            context.batcher.text(line1, cx - font.getWidth(line1) / 2, statusY, Colors.WHITE, true);
            context.batcher.text(line2, cx - font.getWidth(line2) / 2, statusY + 18, COLOR_HINT, true);
        }

        super.render(context);
    }
}
