package mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.curves.KeyframeTimingCurve;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;

/** Displays grouped transition progress without projecting or editing transform values. */
public class UITransformKeyframeGraph extends UIKeyframeGraph
{
    public static boolean supports(UIKeyframeSheet sheet)
    {
        return sheet.channel.getFactory() == KeyframeFactories.TRANSFORM
            || sheet.channel.getFactory() == KeyframeFactories.POSE_TRANSFORM
            || sheet.channel.getFactory() == KeyframeFactories.POSE;
    }

    public UITransformKeyframeGraph(UIKeyframes keyframes, UIKeyframeSheet sheet)
    {
        super(keyframes, sheet);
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
        double progress = segment.a.curves.sampleTiming(segment.a.getInterpolation(), segment.x);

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
        return frame.curves.hasTiming();
    }

    @Override
    protected boolean hasHandle(Keyframe frame, boolean left)
    {
        Keyframe owner = left ? this.previous(frame) : frame;
        Keyframe end = left ? frame : this.next(frame);

        return owner != null && end != null && end.getTick() > owner.getTick()
            && (owner.curves.hasTiming() || owner.getInterpolation().getInterp() == Interpolations.BEZIER);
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

        KeyframeTimingCurve curve = start.curves.findTiming();
        double x = start.curves.hasTiming() ? (left ? curve.x2.get() : curve.x1.get()) : (left ? 2D / 3D : 1D / 3D);

        return start.getTick() + this.duration(start, end) * x;
    }

    @Override
    protected double handleY(Keyframe frame, boolean left)
    {
        Keyframe start = left ? this.previous(frame) : frame;
        Keyframe end = left ? frame : this.next(frame);

        if (start == null || end == null) return this.pointY(frame);

        KeyframeTimingCurve curve = start.curves.findTiming();
        double progress = start.curves.hasTiming() ? (left ? curve.y2.get() : curve.y1.get()) : (left ? 5D / 6D : 1D / 6D);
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

        this.yAxis.viewOffset(min, max, this.keyframes.area.h, 40);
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
        KeyframeTimingCurve curve = start.curves.getOrCreateTiming();

        if (!curve.enabled.get()) curve.preset(1F / 3F, 1F / 6F, 2F / 3F, 5F / 6F);

        curve.absolute.set(false);
        curve.linked.set(false);
        curve.setHandle(left ? 1 : 0,
            (float) ((x - start.getTick()) / this.duration(start, end)),
            (float) Math.max(-2D, Math.min(3D, (y - this.pointY(start)) / (this.pointY(end) - this.pointY(start)))));
    }

    @Override
    public void postRender(UIContext context)
    {
        IKey label = IKey.comp(List.of(UIKeys.CAMERA_PANELS_INTERPOLATION, IKey.raw(" (%)")));

        String text = label.get();
        int x = this.keyframes.contentArea.ex() - context.batcher.getFont().getWidth(text) - 4;

        context.batcher.text(text, x, this.keyframes.contentArea.ey() - 12);
    }
}
