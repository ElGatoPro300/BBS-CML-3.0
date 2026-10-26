package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.settings.ui.UIResolutionPresets;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.thumbnails.FilmThumbnailView;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.colors.Colors;

public class UIFilmDetailsOverlayPanel extends UIOverlayPanel
{
    private Film film;

    public UITextarea<TextLine> description;
    public UILabel timeLabel;
    public UITrackpad width;
    public UITrackpad height;

    private long lastTimeUpdate;

    public UIFilmDetailsOverlayPanel(Film film)
    {
        this(film, () -> {});
    }

    public UIFilmDetailsOverlayPanel(Film film, Runnable changed)
    {
        super(UIKeys.FILM_DETAILS_TITLE);

        this.resizable(320, 240);

        this.film = film;

        /* Stats */
        int replaysCount = film.replays.getList().size();
        int clipsCount = film.camera.get().size();
        int duration = film.camera.calculateDuration();
        long timeSpentActiveTicks = film.timeSpentActive.get();

        String timeFormatted = this.formatTime(timeSpentActiveTicks);
        String durationFormatted = TimeUtils.formatTime(duration);
        String createdFormatted = Film.formatCreatedAtForDisplay(film.createdAt.get());

        UILabel nameLabel = styleDetailRow(UI.label(UIKeys.FILM_DETAILS_NAME.format(film.getId())));
        UILabel createdLabel = styleDetailRow(UI.label(UIKeys.FILM_DETAILS_CREATED.format(createdFormatted != null ? createdFormatted : "—")));
        UILabel statsLabel = styleDetailRow(UI.label(UIKeys.FILM_DETAILS_STATS.format(replaysCount, clipsCount)));
        UILabel durationLabel = styleDetailRow(UI.label(UIKeys.FILM_DETAILS_DURATION.format(durationFormatted)));
        this.timeLabel = styleDetailRow(UI.label(UIKeys.FILM_DETAILS_TIME_SPENT.format(timeFormatted)));

        UILabel descriptionHeading = UI.label(UIKeys.FILM_DETAILS_DESCRIPTION).color(Colors.LIGHTER_GRAY);

        /* Description */
        this.description = new UITextarea<>((t) -> BaseValue.edit(this.film.description, value -> value.set(t)));
        this.description.setText(film.description.get());
        this.description.background().wrap(true).padding(8);
        this.description.h(88);

        this.width = new UITrackpad(value ->
        {
            BaseValue.edit(film.resolution, size -> size.set(value.intValue(), FilmPreviewSizing.height(film)));
            this.width.setValue(FilmPreviewSizing.width(film));
            changed.run();
        });
        this.height = new UITrackpad(value ->
        {
            BaseValue.edit(film.resolution, size -> size.set(FilmPreviewSizing.width(film), value.intValue()));
            this.height.setValue(FilmPreviewSizing.height(film));
            changed.run();
        });
        this.width.delayedInput().integer().limit(2, 8096, true).setValue(FilmPreviewSizing.width(film));
        this.height.delayedInput().integer().limit(2, 8096, true).setValue(FilmPreviewSizing.height(film));
        UIElement resolution = new UIElement();
        resolution.h(36);
        UIElement widthRow = UI.labelRow(UIKeys.SNOWSTORM_APPEARANCE_WIDTH, this.width);
        UIElement heightRow = UI.labelRow(UIKeys.SNOWSTORM_APPEARANCE_HEIGHT, this.height);
        widthRow.relative(resolution).w(1F).y(0);
        heightRow.relative(resolution).w(1F).y(20);
        UIIcon presets = UIResolutionPresets.button(this, (w, h) ->
        {
            BaseValue.edit(this.film.resolution, size -> size.set(w, h));
            this.width.setValue(FilmPreviewSizing.width(this.film));
            this.height.setValue(FilmPreviewSizing.height(this.film));
            changed.run();
        });
        presets.relative(resolution).x(1F, -UIConstants.VALUE_WIDTH - 24).y(8).wh(20, 20);
        resolution.add(widthRow, heightRow, presets);
        FilmThumbnailView thumbnail = new FilmThumbnailView(() -> BBSModClient.getTextures().getFilmThumbnails().get(film.thumbnail.get()));
        thumbnail.h(120);

        /* Layout: grouped spacing — meta, then description block, then stats */
        UIScrollView column = UI.scrollView(
            4,
            0,
            nameLabel,
            createdLabel.marginTop(2),
            thumbnail.marginTop(6),
            resolution.marginTop(6),
            descriptionHeading.marginTop(8),
            this.description.marginTop(3),
            statsLabel.marginTop(10),
            durationLabel.marginTop(3),
            this.timeLabel.marginTop(3)
        );

        column.relative(this.content).xy(6, 6).w(1F, -12).h(1F, -12);

        this.content.add(column);
    }

    @Override
    public void render(UIContext context)
    {
        super.render(context);

        if (System.currentTimeMillis() - this.lastTimeUpdate >= 1000)
        {
            this.updateTimeDisplay();
            this.lastTimeUpdate = System.currentTimeMillis();
        }
    }

    private void updateTimeDisplay()
    {
        long timeSpentActiveTicks = this.film.timeSpentActive.get();
        String timeFormatted = this.formatTime(timeSpentActiveTicks);

        this.timeLabel.label = UIKeys.FILM_DETAILS_TIME_SPENT.format(timeFormatted);
    }

    private String formatTime(long ticks)
    {
        long seconds = ticks / 20;
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;

        return String.format("%02d:%02d:%02d", hours, minutes, secs);
    }

    private static UILabel styleDetailRow(UILabel label)
    {
        return label.background(BBSSettings.primaryColor(Colors.A12));
    }
}
