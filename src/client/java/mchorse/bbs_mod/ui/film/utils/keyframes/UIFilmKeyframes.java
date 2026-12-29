package mchorse.bbs_mod.ui.film.utils.keyframes;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.markers.FilmMarkerStrip;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.function.Consumer;

public class UIFilmKeyframes extends UIKeyframes
{
    public IUIClipsDelegate editor;
    public boolean absolute;
    private boolean scrubbingRuler;
    private final FilmMarkerStrip markers;

    public UIFilmKeyframes(IUIClipsDelegate delegate, Consumer<Keyframe> callback)
    {
        super(callback);

        this.editor = delegate;
        this.markers = new FilmMarkerStrip(
            () -> this.editor instanceof UIClipsPanel panel ? panel.filmPanel : null,
            this.graphArea,
            (tick) -> this.toGraphX(tick - this.getClipOffset()),
            (x) -> this.fromGraphX((int) x) + this.getClipOffset()
        );

        this.context((menu) -> this.markers.fillMenu(this.getContext(), menu));
    }

    public UIFilmKeyframes absolute()
    {
        this.absolute = true;

        return this;
    }

    @Override
    public int getLabelWidth()
    {
        return this.absolute
            ? BBSSettings.editorLayoutSettings.getKeyframeLabelWidth()
            : BBSSettings.editorLayoutSettings.getCameraKeyframeLabelWidth();
    }

    @Override
    protected void setLabelWidth(int width)
    {
        if (this.absolute)
        {
            BBSSettings.editorLayoutSettings.setKeyframeLabelWidth(width);
        }
        else
        {
            BBSSettings.editorLayoutSettings.setCameraKeyframeLabelWidth(width);
        }
    }

    public long getClipOffset()
    {
        if (this.absolute)
        {
            return 0;
        }

        if (this.editor == null || this.editor.getClip() == null)
        {
            return 0;
        }

        return this.editor.getClip().tick.get();
    }

    public int getOffset()
    {
        if (this.editor == null)
        {
            return 0;
        }

        return (int) (this.editor.getCursor() - this.getClipOffset());
    }

    @Override
    public float getTick()
    {
        return this.getOffset();
    }

    @Override
    protected void selectNextKeyframe(int direction)
    {
        super.selectNextKeyframe(direction);

        Keyframe keyframe = this.getGraph().getSelected();

        if (keyframe != null)
        {
            this.editor.setCursor((int) (keyframe.getTick() + this.getClipOffset()));
        }
    }

    @Override
    protected void moveNoKeyframes(UIContext context)
    {
        if (this.editor != null)
        {
            long offset = this.getClipOffset();

            this.editor.setCursor(Math.max(0, (int) (Math.round(this.fromGraphX(context.mouseX)) + offset)));
        }
    }

    @Override
    protected boolean hasTimelineChrome()
    {
        return true;
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (this.markers.mouseClicked(context))
        {
            return true;
        }

        if (this.graphArea.isInside(context) && !this.contentArea.isInside(context) && context.mouseButton == 0)
        {
            this.scrubbingRuler = true;
            this.moveNoKeyframes(context);

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        this.scrubbingRuler = false;
        this.markers.mouseReleased();

        return super.subMouseReleased(context);
    }

    @Override
    public void render(UIContext context)
    {
        if (this.scrubbingRuler)
        {
            this.moveNoKeyframes(context);
        }

        super.render(context);
    }

    @Override
    protected void renderForeground(UIContext context)
    {
        this.markers.render(context);

        if (this.editor != null)
        {
            int cx = this.toGraphX(this.getOffset());
            String label = TimeUtils.formatTime(this.getOffset()) + "/" + TimeUtils.formatTime(this.getDuration());

            context.batcher.clip(this.graphArea, context);
            UIClips.renderCursor(context, label, this.graphArea, cx - 1);
            context.batcher.unclip(context);
        }
    }
}
