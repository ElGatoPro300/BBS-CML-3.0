package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.ValuePathPoint;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.path.PathPointPlacer;
import mchorse.bbs_mod.ui.film.path.PathTimeline;
import mchorse.bbs_mod.ui.film.path.UIPathPointBar;
import mchorse.bbs_mod.ui.film.path.UIPathPointFields;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Quaternionf;

import java.util.function.Consumer;

/** A point of a path at a keyframe of its track. */
public class UIPathPointKeyframeFactory extends UITransformKeyframeFactory implements UIPathPointBar.Host
{
    private final ValuePathPoint point;

    /** @return null when the keyframe is not of the track of a point */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static UIKeyframeFactory create(Keyframe keyframe, UIKeyframes editor)
    {
        UIKeyframeSheet sheet = editor.getGraph().getSheet(keyframe);

        return sheet != null && sheet.property != null && sheet.property.getParent() instanceof ValuePathPoint point ? new UIPathPointKeyframeFactory(keyframe, editor, point) : null;
    }

    private UIPathPointKeyframeFactory(Keyframe<Transform> keyframe, UIKeyframes editor, ValuePathPoint point)
    {
        super(keyframe, editor);

        this.point = point;

        UIPathPointFields.setup(this.transform);
        this.scroll.prepend(new UIPathPointBar(this));
        this.scroll.add(new UIPathPointFields(this.transform));

        if (editor instanceof UIFilmKeyframes)
        {
            this.scroll.add(new UIButton(UIKeys.FORMS_PATH_CLICK, (b) -> this.place()));
        }
    }

    @Override
    protected UIPoseTransforms createTransform()
    {
        return new PointTransforms(this);
    }

    /** Each point that is added is the one the next click goes after. */
    private void place()
    {
        UIFilmPanel panel = this.getParent(UIFilmPanel.class);
        PathForm form = this.getForm();
        PathTimeline timeline = PathTimeline.of(this.editor, form);
        String[] last = {this.getPoint()};

        if (panel != null && timeline != null)
        {
            PathPointPlacer.start(panel, FormUtils.getPath(form), (place) -> last[0] = timeline.addAt(last[0], place));
        }
    }

    private void edit(Consumer<PathTimeline> edit)
    {
        PathTimeline timeline = PathTimeline.of(this.editor, this.getForm());

        if (timeline != null)
        {
            edit.accept(timeline);
        }
    }

    private PathForm getForm()
    {
        return FormUtils.getForm(this.point) instanceof PathForm form ? form : null;
    }

    @Override
    public ValuePathPoints getPoints()
    {
        return this.point.getParent() instanceof ValuePathPoints points ? points : null;
    }

    @Override
    public String getPoint()
    {
        return this.point.getId();
    }

    @Override
    public void pickPoint(String id)
    {
        this.edit((timeline) -> timeline.pick(id));
    }

    @Override
    public void addPoint()
    {
        this.edit((timeline) -> timeline.add(this.getPoint()));
    }

    @Override
    public void removePoint()
    {
        this.edit((timeline) -> timeline.remove(this.getPoint()));
    }

    @Override
    public void reversePoints()
    {
        this.edit((timeline) -> timeline.reverse(this.getPoint()));
    }

    private static class PointTransforms extends UIPoseTransforms
    {
        private PointTransforms(UITransformKeyframeFactory editor)
        {
            super(editor);
        }

        @Override
        public void setR(Axis axis, double x, double y, double z)
        {
            super.setR(axis, 0D, 0D, z);
        }

        @Override
        public void setRQuat(Quaternionf quat)
        {}

        @Override
        protected void applyRotationMode(boolean quaternion)
        {}

        @Override
        public void setS(Axis axis, double x, double y, double z)
        {
            Transform point = this.getTransform();

            if (point != null)
            {
                double size = UIPathPointFields.getEvenSize(point, x, y, z);

                super.setS(axis, size, size, size);
            }
        }
    }
}
