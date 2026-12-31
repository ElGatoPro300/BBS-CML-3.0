package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.ValuePathPoint;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.path.PathDrawTool;
import mchorse.bbs_mod.ui.film.path.PathTimeline;
import mchorse.bbs_mod.ui.film.path.UIPathPointBar;
import mchorse.bbs_mod.ui.film.path.UIPathPointFields;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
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
    /** Draws the path in the view of the film. */
    private final UIToggle draw = new UIToggle(UIKeys.FORMS_PATH_DRAW, (b) -> this.toggleDrawing());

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
        this.draw.tooltip(UIKeys.FORMS_PATH_DRAW_TOOLTIP);

        UIPathPointFields.setup(this.transform);
        this.scroll.prepend(new UIPathPointBar(this));
        this.scroll.add(new UIPathPointFields(this.transform));

        if (editor instanceof UIFilmKeyframes)
        {
            this.scroll.add(this.draw);
        }
    }

    @Override
    protected UIPoseTransforms createTransform()
    {
        return new PointTransforms(this);
    }

    private PathDrawTool getDrawTool()
    {
        UIFilmPanel panel = this.getParent(UIFilmPanel.class);

        return panel == null ? null : panel.preview.getPathTool();
    }

    private void toggleDrawing()
    {
        PathDrawTool tool = this.getDrawTool();

        if (tool != null)
        {
            tool.toggle();
        }
    }

    public ValuePathPoint getPoint()
    {
        return this.point;
    }

    @Override
    public void render(UIContext context)
    {
        PathDrawTool tool = this.draw.hasParent() ? this.getDrawTool() : null;

        if (tool != null)
        {
            this.draw.setEnabled(tool.isAvailable());
            this.draw.setValue(tool.isActive());
        }

        super.render(context);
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
    public void addPoint()
    {
        this.edit((timeline) -> timeline.add(this.point.getId()));
    }

    @Override
    public void removePoint()
    {
        this.edit((timeline) -> timeline.remove(this.point.getId()));
    }

    @Override
    public void reversePoints()
    {
        this.edit((timeline) -> timeline.reverse(this.point.getId()));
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
            if (this.getTransform() != null)
            {
                double size = UIPathPointFields.getEvenSize(this, x, y, z);

                super.setS(axis, size, size, size);
            }
        }
    }
}
