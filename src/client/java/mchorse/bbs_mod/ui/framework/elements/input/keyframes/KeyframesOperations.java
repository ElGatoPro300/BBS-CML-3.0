package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.IUIKeyframeGraph;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.KeyframeType;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.curves.TransformChannelSampler;
import mchorse.bbs_mod.utils.keyframes.curves.TransformKeys;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.Vector3fKeyframeFactory;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Selection helpers and bulk tick/value operations (adjust, scale, stack, round, spread)
 * for {@link UIKeyframes}.
 */
final class KeyframesOperations
{
    private final UIKeyframes keyframes;

    private boolean scaling;
    private float scalingAnchor;
    private final Map<Keyframe, Float> scaleTicks = new HashMap<>();

    private boolean stacking;
    private boolean hinted;
    private float stackOffset;

    KeyframesOperations(UIKeyframes keyframes)
    {
        this.keyframes = keyframes;
    }

    boolean isScaling()
    {
        return this.scaling;
    }

    boolean isStacking()
    {
        return this.stacking;
    }

    float getStackOffset()
    {
        return this.stackOffset;
    }

    void adjustStackOffset(double mouseWheel)
    {
        this.stackOffset = (float) Math.max(0.05F, this.stackOffset + Math.copySign(Window.isShiftPressed() ? 0.05F : 1, mouseWheel));
    }

    void adjustValues()
    {
        this.keyframes.getContext().replaceContextMenu((menu2) ->
        {
            menu2.autoKeys();
            menu2.action(Icons.ARROW_LEFT, UIKeys.KEYFRAMES_CONTEXT_ADJUST_VALUES_LEFT, () -> this.adjustValues(false));
            menu2.action(Icons.ARROW_RIGHT, UIKeys.KEYFRAMES_CONTEXT_ADJUST_VALUES_RIGHT, () -> this.adjustValues(true));
        });
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    void adjustValues(boolean last)
    {
        for (UIKeyframeSheet sheet : this.keyframes.getGraph().getSheets())
        {
            List<Keyframe> selected = sheet.selection.getSelected();
            IKeyframeFactory factory = sheet.channel.getFactory();

            if (selected.size() < 2 || !KeyframeFactories.isNumeric(factory))
            {
                continue;
            }

            sheet.channel.preNotify();

            int index = last ? selected.size() - 1 : 0;
            int previous = last ? selected.size() - 2 : 1;

            Keyframe kf = selected.get(index);
            Keyframe prevKf = selected.get(previous);

            if (factory instanceof Vector3fKeyframeFactory)
            {
                Vector3f v1 = (Vector3f) kf.getValue();
                Vector3f v2 = (Vector3f) prevKf.getValue();
                Vector3f diff = new Vector3f(v1).sub(v2);

                selected.remove(index);

                for (Keyframe keyframe : selected)
                {
                    keyframe.setValue(new Vector3f((Vector3f) keyframe.getValue()).add(diff));
                }
            }
            else
            {
                double difference = factory.getY(kf.getValue()) - factory.getY(prevKf.getValue());

                selected.remove(index);

                for (Keyframe keyframe : selected)
                {
                    keyframe.setValue(factory.yToValue(factory.getY(keyframe.getValue()) + difference));
                }
            }

            sheet.channel.postNotify();
        }
    }

    void selectAllOnTrackUnderCursor()
    {
        UIContext context = this.keyframes.getContext();
        IUIKeyframeGraph graph = this.keyframes.getGraph();
        UIKeyframeSheet sheet = graph.getSheet(context.mouseY);

        if (sheet != null)
        {
            graph.clearSelection();
            sheet.selection.all();
            graph.pickSelected();
        }
    }

    void selectTrackSideUnderCursor(int direction)
    {
        UIContext context = this.keyframes.getContext();
        IUIKeyframeGraph graph = this.keyframes.getGraph();
        UIKeyframeSheet sheet = graph.getSheet(context.mouseY);

        if (sheet != null)
        {
            float tick = (float) this.keyframes.fromGraphX(context.mouseX);

            graph.clearSelection();
            sheet.selection.after(tick, direction);
            graph.pickSelected();
        }
    }

    @SuppressWarnings("rawtypes")
    void selectNextKeyframe(int direction)
    {
        IUIKeyframeGraph graph = this.keyframes.getGraph();
        Keyframe keyframe = graph.getSelected();

        if (keyframe == null)
        {
            UIContext context = this.keyframes.getContext();

            keyframe = this.findNeighbor(graph.getSheet(context.mouseY), (float) this.keyframes.fromGraphX(context.mouseX), direction);

            if (keyframe != null)
            {
                graph.clearSelection();
                graph.selectKeyframe(keyframe);

                return;
            }
        }

        if (keyframe != null)
        {
            KeyframeChannel channel = (KeyframeChannel) keyframe.getParent();
            int existingIndex = channel.getKeyframes().indexOf(keyframe);
            int index = MathUtils.cycler(existingIndex + direction, channel.getAll());
            Keyframe nextKeyframe = channel.get(index);

            /* The ones that are not on the graph are passed over */
            for (int i = 0; i < channel.getKeyframes().size() && !graph.isShown(nextKeyframe); i++)
            {
                index = MathUtils.cycler(index + direction, channel.getAll());
                nextKeyframe = channel.get(index);
            }

            graph.clearSelection();
            graph.selectKeyframe(nextKeyframe);
        }
    }

    void selectAfter(int mouseX, int mouseY, int direction)
    {
        IUIKeyframeGraph graph = this.keyframes.getGraph();
        float tick = this.snapToKeyColumn((float) this.keyframes.fromGraphX(mouseX), (float) Math.abs(this.keyframes.fromGraphX(mouseX + 4) - this.keyframes.fromGraphX(mouseX)));

        if (!Window.isShiftPressed())
        {
            graph.selectAfter(tick, direction);
        }
        else
        {
            graph.getSheet(mouseY).selection.after(tick, direction);
            graph.pickSelected();
        }
    }

    @SuppressWarnings("rawtypes")
    private float snapToKeyColumn(float tick, float tolerance)
    {
        float best = tick;
        float distance = tolerance;

        for (UIKeyframeSheet sheet : this.keyframes.getGraph().getSheets())
        {
            for (Object object : sheet.channel.getKeyframes())
            {
                float keyTick = ((Keyframe) object).getTick();

                if (Math.abs(keyTick - tick) <= distance)
                {
                    distance = Math.abs(keyTick - tick);
                    best = keyTick;
                }
            }
        }

        return best;
    }

    @SuppressWarnings("rawtypes")
    Keyframe findNeighbor(UIKeyframeSheet sheet, float tick, int direction)
    {
        KeyframeSegment segment = sheet == null ? null : sheet.channel.find(tick);

        return segment == null ? null : direction < 0 ? segment.a : segment.b;
    }

    void selectSame()
    {
        UIContext context = this.keyframes.getContext();

        this.selectSame(context.mouseX, context.mouseY, false, Window.isShiftPressed());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    void selectSame(int mouseX, int mouseY, boolean trackOnly, boolean add)
    {
        IUIKeyframeGraph graph = this.keyframes.getGraph();
        Pair<Keyframe, KeyframeType> keyframe = graph.findKeyframe(mouseX, mouseY);

        if (keyframe == null)
        {
            return;
        }

        UIKeyframeSheet own = graph.getSheet(keyframe.a);

        if (!add)
        {
            graph.clearSelection();
        }

        for (UIKeyframeSheet sheet : graph.getSheets())
        {
            if (trackOnly && sheet != own)
            {
                continue;
            }

            List<Keyframe> list = sheet.channel.getList();

            for (int i = 0; i < list.size(); i++)
            {
                Keyframe other = list.get(i);

                if (other.getFactory() == keyframe.a.getFactory() && other.getFactory().compare(keyframe.a.getValue(), other.getValue()))
                {
                    sheet.selection.add(i);
                }
            }
        }

        graph.pickSelected();
    }

    /** From the first selected keyframe to the last one. */
    @SuppressWarnings("rawtypes")
    float getSelectionLength()
    {
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;

        for (UIKeyframeSheet sheet : this.keyframes.getGraph().getSheets())
        {
            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                min = Math.min(min, keyframe.getTick());
                max = Math.max(max, keyframe.getTick());
            }
        }

        return max < min ? 0F : max - min;
    }

    /** What the gesture started from outside asks for, or null. */
    IKey getHint()
    {
        if (!this.hinted)
        {
            return null;
        }

        return this.scaling ? UIKeys.TIMELINE_INTERACTION_SCALE_TIME : this.stacking ? UIKeys.TIMELINE_INTERACTION_STACK : null;
    }

    boolean isHinted()
    {
        return this.hinted;
    }

    @SuppressWarnings("rawtypes")
    void scaleTimeWithHint()
    {
        this.scaleTime();

        /* The drag is measured from the last selected keyframe, as the pointer is on a menu, away from the timeline */
        float last = this.scalingAnchor;

        for (Keyframe keyframe : this.scaleTicks.keySet())
        {
            last = Math.max(last, keyframe.getTick());
        }

        this.keyframes.setDragOrigin(this.keyframes.toGraphX(last), this.keyframes.area.my());
        this.hinted = true;
    }

    void stackWithHint()
    {
        this.stackKeyframes(false);
        this.hinted = true;
    }

    @SuppressWarnings("rawtypes")
    void scaleTime()
    {
        if (this.scaling)
        {
            this.finishScaling(false);

            return;
        }

        UIContext context = this.keyframes.getContext();

        this.keyframes.getInteractions().cancel();
        this.hinted = false;
        this.scaling = true;
        this.scaleTicks.clear();
        this.scalingAnchor = Integer.MAX_VALUE;
        this.keyframes.setDragOrigin(context.mouseX, context.mouseY);
        this.keyframes.cacheKeyframes();
        this.keyframes.getGraph().beginMove();

        for (UIKeyframeSheet sheet : this.keyframes.getGraph().getSheets())
        {
            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                this.scaleTicks.put(keyframe, keyframe.getTick());
                this.scalingAnchor = Math.min(this.scalingAnchor, keyframe.getTick());
            }
        }
    }

    void finishScaling(boolean cancel)
    {
        if (!this.scaling)
        {
            return;
        }

        this.scaling = false;

        if (cancel)
        {
            for (Map.Entry<Keyframe, Float> entry : this.scaleTicks.entrySet())
            {
                entry.getKey().setTick(entry.getValue(), false);
            }

            this.keyframes.getGraph().finishMove();
            this.keyframes.discardKeyframeCache();

            return;
        }

        this.keyframes.getGraph().finishMove();
        this.keyframes.notifyAfterBulkTickMutation();
        this.keyframes.submitKeyframes();
    }

    void updateScaling(UIContext context, int originalX)
    {
        float tick = (float) this.keyframes.fromGraphX(context.mouseX);
        float originalTick = (float) this.keyframes.fromGraphX(originalX);
        float ratio = (tick - this.scalingAnchor) / (originalTick - this.scalingAnchor);

        for (Map.Entry<Keyframe, Float> entry : this.scaleTicks.entrySet())
        {
            Keyframe keyframe = entry.getKey();
            float oldTick = entry.getValue();
            float newTick = this.scalingAnchor + (oldTick - this.scalingAnchor) * ratio;

            if (Window.isCtrlPressed())
            {
                newTick = Math.round(newTick);
            }

            keyframe.setTick(newTick, false);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    void stackKeyframes(boolean cancel)
    {
        if (this.stacking)
        {
            this.stacking = false;

            if (!cancel)
            {
                this.runBulkTickMutation(() ->
                {
                    UIContext context = this.keyframes.getContext();
                    List<UIKeyframeSheet> sheets = new ArrayList<>();
                    float currentTick = (float) this.keyframes.fromGraphX(context.mouseX);

                    for (UIKeyframeSheet sheet : this.keyframes.getGraph().getSheets())
                    {
                        if (sheet.selection.hasAny())
                        {
                            sheets.add(sheet);
                        }
                    }

                    for (UIKeyframeSheet current : sheets)
                    {
                        List<Keyframe> selected = current.selection.getSelected();
                        float mMin = Integer.MAX_VALUE;
                        float mMax = Integer.MIN_VALUE;

                        for (Keyframe keyframe : selected)
                        {
                            mMin = Math.min(keyframe.getTick(), mMin);
                            mMax = Math.max(keyframe.getTick(), mMax);
                        }

                        float length = mMax - mMin + this.stackOffset;
                        int times = (int) Math.max(1, Math.ceil((currentTick - mMax) / length));
                        float x = 0;

                        List<Keyframe> stacked = new ArrayList<>();

                        for (int i = 0; i < times; i++)
                        {
                            for (Keyframe keyframe : selected)
                            {
                                float tick = mMax + this.stackOffset + (keyframe.getTick() - mMin) + x;

                                stacked.add(TransformKeys.insertCopy(current.channel, this.keyframes.getGraph().toCopy(keyframe), tick));
                            }

                            x += length;
                        }

                        current.rebindSelection(stacked);
                    }
                });
            }

            return;
        }

        this.keyframes.getInteractions().cancel();
        this.hinted = false;
        this.stacking = true;
        this.stackOffset = 1;
    }

    @SuppressWarnings("rawtypes")
    void roundKeyframes()
    {
        this.runBulkTickMutation(() ->
        {
            this.keyframes.getGraph().beginMove();

            for (UIKeyframeSheet sheet : this.keyframes.getGraph().getSheets())
            {
                List<Keyframe> selected = sheet.selection.getSelected();

                if (selected.isEmpty())
                {
                    continue;
                }

                for (Keyframe kf : selected)
                {
                    kf.setTick(Math.round(kf.getTick()), false);
                }
            }
        });
    }

    @SuppressWarnings("rawtypes")
    void spreadKeyframes()
    {
        this.runBulkTickMutation(() ->
        {
            for (UIKeyframeSheet sheet : this.keyframes.getGraph().getSheets())
            {
                List<Keyframe> selected = sheet.selection.getSelected();

                if (selected.isEmpty())
                {
                    continue;
                }

                int min = Integer.MAX_VALUE;
                int max = Integer.MIN_VALUE;

                for (Keyframe keyframe : selected)
                {
                    int index = sheet.channel.getKeyframes().indexOf(keyframe);

                    min = Math.min(min, index);
                    max = Math.max(max, index);
                }

                Keyframe minKf = sheet.channel.get(min);
                Keyframe maxKf = sheet.channel.get(max);
                int count = max - min;
                float distance = (maxKf.getTick() - minKf.getTick()) / count;

                for (int i = 1; i < count; i++)
                {
                    int index = i + min;
                    Keyframe kf = sheet.channel.get(index);

                    kf.setTick(minKf.getTick() + i * distance, false);
                }

                sheet.selection.clear();

                for (int i = min; i <= max; i++)
                {
                    sheet.selection.add(i);
                }
            }

            this.keyframes.getGraph().pickSelected();
        });
    }

    /** Whether the selection has two keyframes or more of a track with rotations. */
    @SuppressWarnings("rawtypes")
    boolean canShortenRotations()
    {
        for (UIKeyframeSheet sheet : this.keyframes.getGraph().getSheets())
        {
            List<Keyframe> selected = sheet.selection.getSelected();

            if (selected.size() >= 2 && TransformChannelSampler.isTransform(selected.get(0)))
            {
                return true;
            }
        }

        return false;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    void shortenRotations()
    {
        this.keyframes.cacheKeyframes();

        for (UIKeyframeSheet sheet : this.keyframes.getGraph().getSheets())
        {
            List<Keyframe> selected = sheet.selection.getSelected();

            if (selected.size() >= 2 && TransformChannelSampler.isTransform(selected.get(0)))
            {
                selected.sort((a, b) -> Float.compare(a.getTick(), b.getTick()));
                TransformKeys.shortenRotations((List) selected);
            }
        }

        this.keyframes.submitKeyframes();
        this.keyframes.getGraph().pickSelected();
        this.keyframes.triggerChange();
    }

    private void runBulkTickMutation(Runnable mutation)
    {
        this.keyframes.cacheKeyframes();

        if (mutation != null)
        {
            mutation.run();
        }

        this.keyframes.getGraph().finishMove();

        this.keyframes.notifyAfterBulkTickMutation();
        this.keyframes.submitKeyframes();
    }
}
