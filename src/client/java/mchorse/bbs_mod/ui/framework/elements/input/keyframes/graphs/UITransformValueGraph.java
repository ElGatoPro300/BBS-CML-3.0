package mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs;

import mchorse.bbs_mod.graphics.line.LineBuilder;
import mchorse.bbs_mod.graphics.line.SolidColorLineRenderer;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.curves.KeyframeTimingCurve;
import mchorse.bbs_mod.utils.keyframes.curves.TransformChannelSampler;
import mchorse.bbs_mod.utils.keyframes.curves.TransformCurveComponent;
import mchorse.bbs_mod.utils.keyframes.curves.TransformKeys;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Graph of one number of a track of transforms or poses, with its keys, its curve and its handles apart from the ones of the
 * other numbers.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class UITransformValueGraph extends UIKeyframeGraph
{
    private static final int SIBLING_STEP = 4;

    private final String bone;
    private final TransformCurveComponent component;
    private final Set<Keyframe> selected = Collections.newSetFromMap(new IdentityHashMap<>());

    /** The height of the key that is being added, or null. */
    private Double inserting;
    private boolean moving;

    public UITransformValueGraph(UIKeyframes keyframes, UIKeyframeSheet sheet, String bone, TransformCurveComponent component)
    {
        super(keyframes, sheet);

        this.bone = bone;
        this.component = component;
    }

    /* Values */

    private float number(Keyframe frame)
    {
        return this.component.get(TransformChannelSampler.transformOf(frame, this.bone));
    }

    @Override
    protected double pointY(Keyframe frame)
    {
        return this.component.toDisplay(this.number(frame));
    }

    @Override
    protected double segmentY(KeyframeSegment segment)
    {
        return this.component.toDisplay(this.sample(this.component, segment.a.getTick() + segment.offset));
    }

    private float sample(TransformCurveComponent component, float tick)
    {
        return TransformChannelSampler.sample(this.sheet.channel, this.bone, component, tick);
    }

    @Override
    public boolean isShown(Keyframe frame)
    {
        return TransformChannelSampler.holds(frame, this.bone, this.component);
    }

    @Override
    protected List<Keyframe> shownKeyframes()
    {
        List<Keyframe> shown = new ArrayList<>(this.sheet.channel.getKeyframes());

        shown.removeIf((frame) -> !this.isShown(frame));

        return shown;
    }

    @Override
    protected Keyframe previous(Keyframe frame)
    {
        return this.neighbor(frame, -1);
    }

    private Keyframe neighbor(Keyframe frame, int step)
    {
        List<Keyframe> frames = this.sheet.channel.getKeyframes();
        int index = 0;

        while (index < frames.size() && frames.get(index) != frame) index += 1;

        for (int i = index + step; i >= 0 && i < frames.size(); i += step)
        {
            if (this.isShown(frames.get(i)))
            {
                return frames.get(i);
            }
        }

        return null;
    }

    /* Curves */

    private KeyframeTimingCurve curve(Keyframe frame)
    {
        return frame.curves.find(this.bone, this.component);
    }

    private boolean overrides(Keyframe frame)
    {
        KeyframeTimingCurve curve = this.curve(frame);

        return curve != null && curve.override.get();
    }

    @Override
    protected boolean hasCustomCurve(Keyframe frame)
    {
        KeyframeTimingCurve curve = this.curve(frame);

        return curve != null && curve.enabled.get() || !this.overrides(frame) && frame.curves.hasTiming();
    }

    @Override
    protected IInterp interpolationOf(Keyframe frame)
    {
        return TransformChannelSampler.interpolation(frame, this.bone, this.component).getInterp();
    }

    @Override
    protected boolean hasHandle(Keyframe frame, boolean left)
    {
        Keyframe start = left ? this.previous(frame) : frame;
        Keyframe end = left ? frame : this.neighbor(frame, 1);

        return start != null && end != null && this.duration(start, end) > 0F
            && (this.hasCustomCurve(start) || this.interpolationOf(start) == Interpolations.BEZIER);
    }

    private float duration(Keyframe start, Keyframe end)
    {
        return start.getDuration() > 0F ? start.getDuration() : end.getTick() - start.getTick();
    }

    /** Where the handles of the segment are: fractions of its length, and distances to the values of its ends. */
    private float[] handles(Keyframe start, Keyframe end)
    {
        float a = this.number(start);
        float b = this.number(end);

        if (!this.hasCustomCurve(start))
        {
            /* The handles that draw the curve the interpolation has while nobody moved them */
            Keyframe before = this.previous(start);
            Keyframe after = this.neighbor(end, 1);
            float preA = before == null ? a : this.number(before);
            float postB = after == null ? b : this.number(after);

            return new float[] {1F / 3F, (b - preA) / 6F, 2F / 3F, (a - postB) / 6F};
        }

        KeyframeTimingCurve curve = this.curve(start);

        if (curve == null || !curve.enabled.get()) curve = start.curves.findTiming();

        float x1 = curve.x1.get();
        float x2 = curve.x2.get();

        if (curve.offset.get()) return new float[] {x1, curve.y1.get(), x2, curve.y2.get()};
        if (curve.absolute.get()) return new float[] {x1, curve.y1.get() - a, x2, curve.y2.get() - b};

        return new float[] {x1, curve.y1.get() * (b - a), x2, (curve.y2.get() - 1F) * (b - a)};
    }

    @Override
    protected double handleX(Keyframe frame, boolean left)
    {
        if (!this.hasHandle(frame, left)) return frame.getTick();

        Keyframe start = left ? this.previous(frame) : frame;
        Keyframe end = left ? frame : this.neighbor(frame, 1);

        return start.getTick() + this.duration(start, end) * this.handles(start, end)[left ? 2 : 0];
    }

    @Override
    protected double handleY(Keyframe frame, boolean left)
    {
        if (!this.hasHandle(frame, left)) return this.pointY(frame);

        Keyframe start = left ? this.previous(frame) : frame;
        Keyframe end = left ? frame : this.neighbor(frame, 1);

        return this.component.toDisplay(this.number(frame) + this.handles(start, end)[left ? 3 : 1]);
    }

    private void editHandle(Keyframe frame, boolean left, double x, double y)
    {
        Keyframe start = left ? this.previous(frame) : frame;
        Keyframe end = left ? frame : this.neighbor(frame, 1);
        float[] handles = this.handles(start, end);

        handles[left ? 2 : 0] = MathUtils.clamp((float) ((x - start.getTick()) / this.duration(start, end)), 0F, 1F);
        handles[left ? 3 : 1] = (float) this.component.fromDisplay(y) - this.number(frame);

        start.curves.getOrCreate(this.bone, this.component).setOffset(handles[0], handles[1], handles[2], handles[3]);
    }

    @Override
    public void setInterpolation(Interpolation interpolation)
    {
        this.sheet.channel.preNotify();

        for (Keyframe frame : this.sheet.selection.getSelected())
        {
            TransformKeys.setInterpolation(frame, this.bone, this.component, interpolation);
        }

        this.sheet.channel.postNotify();
    }

    /* Selection */

    @Override
    public void pickSelected()
    {
        this.dropHidden();
        super.pickSelected();
    }

    /** A keyframe without a key of this number is not on the graph, so it can't be picked on it. */
    private void dropHidden()
    {
        List<Keyframe> frames = this.sheet.selection.getSelected();

        if (frames.removeIf((frame) -> !this.isShown(frame)))
        {
            this.sheet.rebindSelection(frames);
        }
    }

    @Override
    protected boolean isSelected(Keyframe frame, int index)
    {
        return this.selected.contains(frame);
    }

    /* Keys */

    @Override
    public boolean addKeyframe(int mouseX, int mouseY)
    {
        float tick = (float) this.keyframes.fromGraphX(mouseX);

        if (!Window.isShiftPressed()) tick = Math.round(tick);

        for (Keyframe frame : (List<Keyframe>) this.sheet.channel.getKeyframes())
        {
            if (frame.getTick() == tick)
            {
                this.addKey(frame, this.fromGraphY(mouseY));

                return true;
            }
        }

        this.inserting = this.fromGraphY(mouseY);
        this.addKeyframe(this.sheet, tick, null);
        this.inserting = null;

        return true;
    }

    /** Adds a key of the number to a keyframe that already is there for others. */
    private void addKey(Keyframe frame, double y)
    {
        int index = this.sheet.channel.getKeyframes().indexOf(frame);

        this.sheet.selection.clear();
        this.sheet.selection.add(index);
        this.keyframes.cacheKeyframes();

        if (this.previous(frame) != null)
        {
            TransformKeys.copyCurve(this.previous(frame), frame, this.bone, this.component);
        }

        this.setKey(frame, y);
        this.keyframes.submitKeyframes();
        this.pickSelected();
        this.keyframes.triggerChange();
    }

    private void setKey(Keyframe frame, double y)
    {
        frame.keys.set(this.bone, this.component, true);

        if (this.isShown(frame))
        {
            TransformKeys.set(frame, this.bone, this.component, (float) this.component.fromDisplay(y));
        }
    }

    @Override
    public void afterKeyframeInserted(UIKeyframeSheet sheet, Keyframe keyframe)
    {
        if (this.inserting != null)
        {
            Keyframe previous = this.previous(keyframe);

            keyframe.keys.setOnly(this.bone, this.component);

            /* The curve goes on as it did, whatever the other numbers do around here */
            if (previous != null)
            {
                keyframe.curves.removeAll();
                keyframe.getInterpolation().copy(previous.getInterpolation());
                TransformKeys.copyCurve(previous, keyframe, this.bone, this.component);
            }

            this.setKey(keyframe, this.inserting);
        }

        super.afterKeyframeInserted(sheet, keyframe);
    }

    @Override
    public void removeKeyframe(Keyframe keyframe)
    {
        if (keyframe != null)
        {
            this.removeKeys(List.of(keyframe));
        }
    }

    @Override
    public void removeSelected()
    {
        this.dropHidden();
        this.removeKeys(this.sheet.selection.getSelected());
    }

    /** Takes the keys of the number away; a keyframe that is left without any goes with them. */
    private void removeKeys(List<Keyframe> frames)
    {
        if (frames.isEmpty())
        {
            return;
        }

        List<UIKeyframeSheet> sheets = new ArrayList<>();
        List<Keyframe> removed = new ArrayList<>();

        this.keyframes.cacheKeyframes();
        this.keyframes.ensureCachedSheet(this.sheet);
        this.sheet.selection.clear();

        for (Keyframe frame : frames)
        {
            frame.keys.set(this.bone, this.component, false);

            if (frame.keys.isNone())
            {
                sheets.add(this.sheet);
                removed.add(frame);
            }
        }

        for (Keyframe frame : removed)
        {
            this.sheet.remove(frame, false);
        }

        this.notifySelectedTickRemoves(sheets, removed);
        this.keyframes.submitKeyframes();
        this.pickKeyframe(null);
        this.keyframes.triggerChange();
    }

    @Override
    public Keyframe toCopy(Keyframe keyframe)
    {
        return TransformKeys.only(keyframe, this.bone, this.component);
    }

    /* Moving */

    @Override
    public void beginMove()
    {
        List<Keyframe> own = new ArrayList<>();

        this.dropHidden();

        for (Keyframe frame : this.sheet.selection.getSelected())
        {
            own.add(TransformKeys.detach(this.sheet.channel, frame, this.bone, this.component));
        }

        this.sheet.rebindSelection(own);
        this.sheet.sort();
        this.moving = true;
    }

    @Override
    public void finishMove()
    {
        if (this.moving)
        {
            this.moving = false;
            this.sheet.rebindSelection(TransformKeys.mergeSameTick(this.sheet.channel, (List) this.sheet.selection.getSelected()));
        }
    }

    @Override
    public void dragKeyframes(UIContext context, Pair<Keyframe, KeyframeType> type, int originalX, int originalY, float originalT, Object originalV)
    {
        if (type == null)
        {
            return;
        }

        double x = this.keyframes.fromGraphX(context.mouseX);
        double y = this.fromGraphY(context.mouseY);

        if (type.b == KeyframeType.REGULAR)
        {
            float tick = (float) (x - this.keyframes.fromGraphX(originalX) + originalT);

            if (!Window.isShiftPressed()) tick = Math.round(tick);

            if (tick != this.getSelected().getTick())
            {
                this.beginMove();
                this.setTick(tick, false);
            }

            float original = this.component.get(TransformChannelSampler.transformOf(originalV, this.bone));
            float diff = original + (float) this.component.fromDisplay(y - this.fromGraphY(originalY)) - this.number(this.getSelected());

            for (Keyframe frame : this.sheet.selection.getSelected())
            {
                TransformKeys.set(frame, this.bone, this.component, this.number(frame) + diff);
            }
        }
        else
        {
            boolean left = type.b == KeyframeType.LEFT_HANDLE;

            if (!this.hasHandle(type.a, left))
            {
                return;
            }

            this.editHandle(type.a, left, x, y);

            if (!Window.isShiftPressed() && this.hasHandle(type.a, !left))
            {
                this.editHandle(type.a, !left, 2D * type.a.getTick() - x, 2D * this.pointY(type.a) - y);
            }
        }

        this.keyframes.triggerChange();
    }

    /* Input */

    @Override
    public void mouseReleased(UIContext context)
    {
        this.finishMove();
    }

    /* Rendering */

    @Override
    protected int curveColor()
    {
        return TransformGraphChannels.color(this.component);
    }

    @Override
    protected void renderGraph(UIContext context)
    {
        /* The numbers are looked up by tick, so the keyframes stay in order while they are moved too */
        if (this.moving)
        {
            this.sheet.sort();
        }

        this.selected.clear();
        this.selected.addAll(this.sheet.selection.getSelected());

        for (TransformCurveComponent sibling : TransformGraphChannels.siblings(this.component))
        {
            this.renderSibling(context, sibling);
        }

        super.renderGraph(context);
    }

    /** The other axes are drawn faint, to compare. */
    private void renderSibling(UIContext context, TransformCurveComponent sibling)
    {
        LineBuilder line = new LineBuilder(0.5F);

        for (int x = this.keyframes.area.x; x <= this.keyframes.area.ex() + SIBLING_STEP; x += SIBLING_STEP)
        {
            float value = this.sample(sibling, (float) this.keyframes.fromGraphX(x));

            if (Float.isNaN(value))
            {
                return;
            }

            line.add(x, this.toCurveY(sibling.toDisplay(value)));
        }

        line.render(context.batcher, SolidColorLineRenderer.get(Colors.COLOR.set(Colors.setA(TransformGraphChannels.color(sibling), 0.35F))));
    }

    /** The number of the picked keyframe, or nothing. */
    public String getValueLabel()
    {
        Keyframe frame = this.getSelected();

        return frame == null || !this.isShown(frame) ? "" : String.format(Locale.ROOT, this.component.isAngle() ? "%.2f\u00b0" : "%.3f", this.pointY(frame));
    }
}
