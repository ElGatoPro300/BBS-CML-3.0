package mchorse.bbs_mod.ui.film.subtitles;

import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;

/** A subtitle of the list: when it starts, when it ends and what it says. */
final class UISubtitleRow extends UIElement
{
    private static final int HEIGHT = 44;
    private static final int TIMES = 74;

    final SubtitleClip clip;

    private final UITrackpad start;
    private final UITrackpad end;
    private final UITextarea<TextLine> text;
    private String shown;

    UISubtitleRow(SubtitleClip clip, Consumer<SubtitleClip> show, Consumer<SubtitleClip> remove)
    {
        this.clip = clip;

        UIIcon go = new UIIcon(Icons.PLAY, (b) -> show.accept(clip));
        UIIcon delete = new UIIcon(Icons.REMOVE, (b) -> remove.accept(clip));

        go.tooltip(UIKeys.TEXT_STYLE.get("subtitles.show"));
        delete.tooltip(UIKeys.GENERAL_REMOVE);
        this.start = new UITrackpad((value) ->
        {
            int last = this.clip.tick.get() + this.clip.duration.get();
            int tick = Math.min((int) TimeUtils.fromTime(value), last - 1);

            this.clip.tick.set(tick);
            this.clip.duration.set(last - tick);
        });
        this.start.tooltip(UIKeys.TEXT_STYLE.get("subtitles.start"));
        this.end = new UITrackpad((value) -> this.clip.duration.set(Math.max(1, (int) TimeUtils.fromTime(value) - this.clip.tick.get())));
        this.end.tooltip(UIKeys.TEXT_STYLE.get("subtitles.end"));
        this.start.limit(0D);
        this.end.limit(0D);
        this.text = new UITextarea<TextLine>((value) -> this.flush()).background();
        this.text.padding(4).wrap();

        go.relative(this).xy(0, 1).wh(20, 20);
        delete.relative(this).xy(0, 21).wh(20, 20);
        this.start.relative(this).xy(22, 1).wh(TIMES, 20);
        this.end.relative(this).xy(22, 22).wh(TIMES, 20);
        this.text.relative(this).xy(TIMES + 26, 1).w(1F, -TIMES - 28).h(41);
        this.add(go, delete, this.start, this.end, this.text);
        this.h(HEIGHT);
    }

    /** Stores what was written. The text area does not tell all of it when it is written fast. */
    void flush()
    {
        String text = this.text.getText();

        if (this.shown != null && !text.equals(this.shown))
        {
            this.shown = text;
            this.clip.setText(text);
        }
    }

    @Override
    public void render(UIContext context)
    {
        if (!this.text.isFocused())
        {
            this.flush();
        }

        String text = this.clip.getText();

        /* It can be changed from other places, as undoing does */
        if (!text.equals(this.shown) && (this.shown == null || !this.text.isFocused()))
        {
            this.shown = text;
            this.text.setText(text);
        }

        if (!this.start.isFocused() && !this.start.isDragging())
        {
            this.start.setValue(TimeUtils.toTime(this.clip.tick.get()));
        }

        if (!this.end.isFocused() && !this.end.isDragging())
        {
            this.end.setValue(TimeUtils.toTime(this.clip.tick.get() + this.clip.duration.get()));
        }

        if (!this.clip.enabled.get())
        {
            this.area.render(context.batcher, Colors.A25);
        }

        super.render(context);
    }
}
