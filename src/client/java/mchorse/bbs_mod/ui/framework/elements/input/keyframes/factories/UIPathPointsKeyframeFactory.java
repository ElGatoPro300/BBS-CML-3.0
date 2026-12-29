package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.path.PathPointPlacer;
import mchorse.bbs_mod.ui.film.path.UIPathPoints;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.function.Consumer;

/** The points of a path at a keyframe. Adding or removing one does it in all the keyframes of the track, or they could not be blended. */
public class UIPathPointsKeyframeFactory extends UIKeyframeFactory<PathPoints> implements UIPathPoints.Host
{
    public final UIPathPoints points;

    public UIPathPointsKeyframeFactory(Keyframe<PathPoints> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.points = new UIPathPoints(this);
        this.points.transform.enableHotkeys();
        this.scroll.add(this.points, new UIButton(UIKeys.FORMS_PATH_CLICK, (b) ->
        {
            UIFilmPanel panel = this.getParent(UIFilmPanel.class);

            if (panel != null)
            {
                PathPointPlacer.start(panel, this.getFormPath(), this.points::addPoint);
            }
        }));
    }

    /** Where in the form of the replay the path is. */
    public String getFormPath()
    {
        UIKeyframeSheet sheet = this.editor.getGraph().getSheet(this.keyframe);
        BaseValueBasic<?> property = sheet == null ? null : sheet.property;
        Form form = property == null ? null : FormUtils.getForm(property);

        return form == null ? "" : FormUtils.getPath(form);
    }

    @Override
    public PathPoints getPoints()
    {
        return this.keyframe.getValue();
    }

    @Override
    public boolean isClosed()
    {
        UIKeyframeSheet sheet = this.editor.getGraph().getSheet(this.keyframe);

        return sheet != null && sheet.property != null && FormUtils.getForm(sheet.property) instanceof PathForm path && path.closed.get();
    }

    @Override
    public void preNotify(int flag)
    {
        this.keyframe.preNotify(flag);
    }

    @Override
    public void postNotify()
    {
        this.keyframe.postNotify();
    }

    @Override
    public void editList(Consumer<PathPoints> edit)
    {
        if (!(this.keyframe.getParent() instanceof KeyframeChannel<?> channel))
        {
            return;
        }

        int size = this.getPoints().size();

        BaseValue.edit(channel, IValueListener.FLAG_UNMERGEABLE, (value) ->
        {
            for (Keyframe<?> other : value.getKeyframes())
            {
                if (other.getValue() instanceof PathPoints points && points.size() == size)
                {
                    edit.accept(points);
                }
            }
        });
    }
}
