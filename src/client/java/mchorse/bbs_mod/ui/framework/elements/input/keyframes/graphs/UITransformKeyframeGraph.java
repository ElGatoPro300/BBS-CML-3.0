package mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.curves.KeyframeTimingCurve;
import mchorse.bbs_mod.utils.keyframes.curves.TransformChannelSampler;
import mchorse.bbs_mod.utils.keyframes.curves.TransformCurveComponent;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.TransformKeyframeFactory;

import java.util.List;

/** Shows how the whole transform, or a quaternion, goes from each keyframe to the next one, without its values. */
public class UITransformKeyframeGraph extends UIKeyframeGraph
{
    private final String bone;
    /** What turns as a whole and has a curve of its own, or {@code null} for the curve of the whole keyframe. */
    private final TransformCurveComponent component;

    public static boolean supports(UIKeyframeSheet sheet)
    {
        return sheet.channel.getFactory() instanceof TransformKeyframeFactory
            || sheet.channel.getFactory() == KeyframeFactories.POSE_TRANSFORM
            || sheet.channel.getFactory() == KeyframeFactories.POSE;
    }

    public UITransformKeyframeGraph(UIKeyframes keyframes, UIKeyframeSheet sheet, String bone, TransformCurveComponent component)
    {
        super(keyframes, sheet);

        this.bone = bone;
        this.component = component;
    }

    /** The curve that is in use, or {@code null}. */
    private KeyframeTimingCurve curve(Keyframe frame)
    {
        if (this.component != null)
        {
            KeyframeTimingCurve curve = frame.curves.find(this.bone, this.component);

            if (curve != null && curve.enabled.get()) return curve;
            if (curve != null && curve.override.get()) return null;
        }

        return frame.curves.hasTiming() ? frame.curves.findTiming() : null;
    }

    @Override
    protected IInterp interpolationOf(Keyframe frame)
    {
        return this.component == null ? super.interpolationOf(frame) : TransformChannelSampler.interpolation(frame, this.bone, this.component).getInterp();
    }

    @Override
    protected double pointY(Keyframe frame)
    {
        int index = this.sheet.channel.getKeyframes().indexOf(frame);
        int intervals = Math.max(1, this.sheet.channel.getKeyframes().size() - 1);

        return Math.max(0, index) * 100D / intervals;
    }

    @Override
    protected double segmentY(KeyframeSegment segment)
    {
        double start = this.pointY(segment.a);
        double end = this.pointY(segment.b);
        KeyframeTimingCurve curve = this.curve(segment.a);
        double progress = curve != null ? curve.sample(segment.x) : this.interpolationOf(segment.a).interpolate(0D, 1D, segment.x);

        return start + (end - start) * progress;
    }

    private Keyframe next(Keyframe frame)
    {
        int index = this.sheet.channel.getKeyframes().indexOf(frame);

        return index >= 0 ? this.sheet.channel.get(index + 1) : null;
    }

    @Override
    protected boolean hasCustomCurve(Keyframe frame)
    {
        return this.curve(frame) != null;
    }

    @Override
    protected boolean hasHandle(Keyframe frame, boolean left)
    {
        Keyframe owner = left ? this.previous(frame) : frame;
        Keyframe end = left ? frame : this.next(frame);

        return owner != null && end != null && end.getTick() > owner.getTick()
            && (this.hasCustomCurve(owner) || this.interpolationOf(owner) == Interpolations.BEZIER);
    }

    private double duration(Keyframe start, Keyframe end)
    {
        return start.getDuration() > 0F ? start.getDuration() : end.getTick() - start.getTick();
    }

    @Override
    protected double handleX(Keyframe frame, boolean left)
    {
        Keyframe start = left ? this.previous(frame) : frame;
        Keyframe end = left ? frame : this.next(frame);

        if (start == null || end == null) return frame.getTick();

        KeyframeTimingCurve curve = this.curve(start);
        double x = curve != null ? (left ? curve.x2.get() : curve.x1.get()) : (left ? 2D / 3D : 1D / 3D);

        return start.getTick() + this.duration(start, end) * x;
    }

    @Override
    protected double handleY(Keyframe frame, boolean left)
    {
        Keyframe start = left ? this.previous(frame) : frame;
        Keyframe end = left ? frame : this.next(frame);

        if (start == null || end == null) return this.pointY(frame);

        KeyframeTimingCurve curve = this.curve(start);
        double progress = curve != null ? (left ? curve.y2.get() : curve.y1.get()) : (left ? 5D / 6D : 1D / 6D);
        double first = this.pointY(start);

        return first + (this.pointY(end) - first) * progress;
    }

    @Override
    public void resetViewY(UIKeyframeSheet current)
    {
        double min = 0D;
        double max = 100D;

        for (Keyframe frame : (List<Keyframe>) current.channel.getKeyframes())
        {
            for (boolean left : new boolean[] {false, true})
            {
                if (!this.hasHandle(frame, left)) continue;

                double value = this.handleY(frame, left);

                min = Math.min(min, value);
                max = Math.max(max, value);
            }
        }

        this.yAxis.viewOffset(min, max, this.keyframes.contentArea.h, 40);
    }

    @Override
    public boolean addKeyframe(int mouseX, int mouseY)
    {
        float tick = (float) this.keyframes.fromGraphX(mouseX);

        if (!Window.isShiftPressed()) tick = Math.round(tick);

        /* The original channel samples the entire pose; vertical input never writes a component. */
        this.addKeyframe(this.sheet, tick, null);

        return true;
    }

    @Override
    public void dragKeyframes(UIContext context, Pair<Keyframe, KeyframeType> type, int originalX, int originalY, float originalT, Object originalV)
    {
        if (type == null) return;

        if (type.b == KeyframeType.REGULAR)
        {
            float offset = (float) this.keyframes.fromGraphX(originalX) - originalT;
            float tick = (float) this.keyframes.fromGraphX(context.mouseX) - offset;

            if (!Window.isShiftPressed()) tick = Math.round(tick);

            this.setTick(tick, false);
        }
        else
        {
            boolean left = type.b == KeyframeType.LEFT_HANDLE;

            if (!this.hasHandle(type.a, left)) return;

            double x = this.keyframes.fromGraphX(context.mouseX);
            double y = this.fromGraphY(context.mouseY);

            this.editHandle(type.a, left, x, y);

            if (!Window.isShiftPressed() && this.hasHandle(type.a, !left))
            {
                this.editHandle(type.a, !left, 2D * type.a.getTick() - x, 2D * this.pointY(type.a) - y);
            }
        }

        this.keyframes.triggerChange();
    }

    private void editHandle(Keyframe frame, boolean left, double x, double y)
    {
        Keyframe start = left ? this.previous(frame) : frame;
        Keyframe end = left ? frame : this.next(frame);
        KeyframeTimingCurve used = this.curve(start);
        KeyframeTimingCurve curve = this.component == null ? start.curves.getOrCreateTiming() : start.curves.getOrCreate(this.bone, this.component);

        if (used == null) curve.preset(1F / 3F, 1F / 6F, 2F / 3F, 5F / 6F);
        else if (used != curve) curve.preset(used.x1.get(), used.y1.get(), used.x2.get(), used.y2.get());

        curve.absolute.set(false);
        curve.offset.set(false);
        curve.linked.set(false);
        curve.setHandle(left ? 1 : 0,
            (float) ((x - start.getTick()) / this.duration(start, end)),
            (float) Math.max(-2D, Math.min(3D, (y - this.pointY(start)) / (this.pointY(end) - this.pointY(start)))));
    }
}
