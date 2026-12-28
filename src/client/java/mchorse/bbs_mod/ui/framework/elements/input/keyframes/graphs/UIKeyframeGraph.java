package mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.line.LineBuilder;
import mchorse.bbs_mod.graphics.line.SolidColorLineRenderer;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.shapes.IKeyframeShapeRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scale;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Collections;
import java.util.List;

public class UIKeyframeGraph implements IUIKeyframeGraph
{
    protected UIKeyframes keyframes;

    protected UIKeyframeSheet sheet;

    protected final Scale yAxis;

    public UIKeyframeGraph(UIKeyframes keyframes, UIKeyframeSheet sheet)
    {
        this.keyframes = keyframes;
        this.sheet = sheet;

        this.yAxis = new Scale(this.keyframes.contentArea, ScrollDirection.VERTICAL).inverse();
    }

    @Override
    public UIKeyframes getKeyframesView()
    {
        return this.keyframes;
    }

    protected double valueY(Object value)
    {
        return this.sheet.channel.getFactory().getY(value);
    }

    protected double pointY(Keyframe frame)
    {
        return this.valueY(frame.getValue());
    }

    protected double segmentY(KeyframeSegment segment)
    {
        return this.valueY(segment.createInterpolated());
    }

    protected Object valueAt(double y, Object reference)
    {
        return this.sheet.channel.getFactory().yToValue(y);
    }

    protected double handleX(Keyframe frame, boolean left)
    {
        return frame.getTick() + (left ? -frame.lx : frame.rx);
    }

    protected double handleY(Keyframe frame, boolean left)
    {
        return this.pointY(frame) + (left ? frame.ly : frame.ry);
    }

    protected Keyframe previous(Keyframe frame)
    {
        int index = this.sheet.channel.getKeyframes().indexOf(frame);

        return index > 0 ? this.sheet.channel.get(index - 1) : null;
    }

    protected boolean hasHandle(Keyframe frame, boolean left)
    {
        Keyframe owner = left ? this.previous(frame) : frame;

        return owner != null && this.interpolationOf(owner) == Interpolations.BEZIER;
    }

    protected boolean hasCustomCurve(Keyframe frame)
    {
        return false;
    }

    protected IInterp interpolationOf(Keyframe frame)
    {
        return frame.getInterpolation().getInterp();
    }

    /** The keyframes that are on the graph, in order (see {@link #isShown}). */
    protected List<Keyframe> shownKeyframes()
    {
        return this.sheet.channel.getKeyframes();
    }

    /** @param index of the keyframe among the shown ones */
    protected boolean isSelected(Keyframe frame, int index)
    {
        return this.sheet.selection.has(index);
    }

    protected int curveColor()
    {
        return this.sheet.color;
    }

    /* Graphing */

    public int toGraphY(double value)
    {
        return (int) this.yAxis.to(value);
    }

    /** The height of a point of a curve, not rounded to a pixel: rounded, a gentle slope is drawn as steps. */
    protected float toCurveY(double value)
    {
        return (float) this.yAxis.to(value);
    }

    public double fromGraphY(int mouseY)
    {
        return this.yAxis.from(mouseY);
    }

    /**
     * Whether given mouse coordinates are near the given point?
     */
    protected boolean isNear(double x, double y, int mouseX, int mouseY)
    {
        return Math.pow(mouseX - x, 2) + Math.pow(mouseY - y, 2) < 25D;
    }

    public void resetViewY(UIKeyframeSheet current)
    {
        this.yAxis.set(0, 2);

        List<Keyframe> keyframes = this.shownKeyframes();
        int c = keyframes.size();

        double minY = Double.POSITIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;

        if (c > 1)
        {
            for (int i = 0; i < c; i++)
            {
                Keyframe frame = keyframes.get(i);

                minY = Math.min(minY, this.pointY(frame));
                maxY = Math.max(maxY, this.pointY(frame));
            }
        }
        else
        {
            minY = -10;
            maxY = 10;

            if (c == 1)
            {
                minY = maxY = this.pointY(keyframes.get(0));
            }
        }

        if (Math.abs(maxY - minY) < 0.01F)
        {
            /* Centerize */
            this.yAxis.setShift(minY);
            this.yAxis.anchor(0.5F);
        }
        else
        {
            /* Spread apart vertically */
            this.yAxis.viewOffset(minY, maxY, this.keyframes.contentArea.h, 30);
        }
    }

    @Override
    public void resetView()
    {
        this.keyframes.resetViewX();
        this.resetViewY(this.sheet);
    }

    @Override
    public UIKeyframeSheet getLastSheet()
    {
        return this.sheet;
    }

    @Override
    public List<UIKeyframeSheet> getSheets()
    {
        return Collections.singletonList(this.sheet);
    }

    @Override
    public void selectByX(int mouseX)
    {
        List keyframes = this.sheet.channel.getKeyframes();

        for (int i = 0; i < keyframes.size(); i++)
        {
            Keyframe keyframe = (Keyframe) keyframes.get(i);
            int x = this.keyframes.toGraphX(keyframe.getTick());
            int y = this.toGraphY(this.pointY(keyframe));

            if (this.isShown(keyframe) && this.isNear(x, y, mouseX, 0))
            {
                this.sheet.selection.add(i);
            }
        }

        this.pickSelected();
    }

    @Override
    public void selectInArea(Area area)
    {
        List keyframes = this.sheet.channel.getKeyframes();

        for (int i = 0; i < keyframes.size(); i++)
        {
            Keyframe keyframe = (Keyframe) keyframes.get(i);
            int x = this.keyframes.toGraphX(keyframe.getTick());
            int y = this.toGraphY(this.pointY(keyframe));

            if (this.isShown(keyframe) && area.isInside(x, y))
            {
                this.sheet.selection.add(i);
            }
        }

        this.pickSelected();
    }

    @Override
    public UIKeyframeSheet getSheet(int mouseY)
    {
        return this.sheet;
    }

    @Override
    public boolean addKeyframe(int mouseX, int mouseY)
    {
        float tick = (float) this.keyframes.fromGraphX(mouseX);
        UIKeyframeSheet sheet = this.sheet;

        if (!Window.isShiftPressed())
        {
            tick = Math.round(tick);
        }

        if (sheet != null)
        {
            /* A track that says what its keys take (a capture of the pose) is not given the value under the mouse */
            this.addKeyframe(sheet, tick, sheet.insertValue != null ? null : this.valueAt(this.fromGraphY(mouseY), sheet.channel.getFactory().createEmpty()));
        }

        return sheet != null;
    }

    @Override
    public void afterKeyframeInserted(UIKeyframeSheet sheet, Keyframe keyframe)
    {
        if (this.keyframes != null && keyframe != null)
        {
            this.keyframes.notifyKeyframeInserted(sheet, keyframe.getTick());
        }
    }

    @Override
    public void notifySelectedTickMoves(float diff)
    {
        if (this.keyframes == null || Math.abs(diff) <= 1.0E-4F)
        {
            return;
        }

        for (UIKeyframeSheet sheet : this.getSheets())
        {
            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                float fromTick = keyframe.getTick();

                this.keyframes.notifyKeyframeMoved(sheet, fromTick, fromTick + diff);
            }
        }
    }

    @Override
    public void notifySelectedTickMovesCommitted(float diff, boolean dirty)
    {
        if (this.keyframes == null || Math.abs(diff) <= 1.0E-4F)
        {
            return;
        }

        for (UIKeyframeSheet sheet : this.getSheets())
        {
            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                float toTick = keyframe.getTick();

                this.keyframes.notifyKeyframeMovedCommitted(sheet, toTick - diff, toTick, dirty);
            }
        }
    }

    @Override
    public void notifySelectedTickRemoves(List<UIKeyframeSheet> sheets, List<Keyframe> keyframes)
    {
        if (this.keyframes == null || sheets == null || keyframes == null)
        {
            return;
        }

        int n = Math.min(sheets.size(), keyframes.size());

        for (int i = 0; i < n; i++)
        {
            Keyframe keyframe = keyframes.get(i);

            if (keyframe != null)
            {
                this.keyframes.notifyKeyframeRemoved(sheets.get(i), keyframe.getTick());
            }
        }
    }

    @Override
    public Pair<Keyframe, KeyframeType> findKeyframe(int mouseX, int mouseY)
    {
        List keyframes = this.sheet.channel.getKeyframes();

        for (int i = 0; i < keyframes.size(); i++)
        {
            Keyframe keyframe = (Keyframe) keyframes.get(i);

            if (!this.isShown(keyframe))
            {
                continue;
            }

            int x = this.keyframes.toGraphX(keyframe.getTick());
            int y = this.toGraphY(this.pointY(keyframe));

            if (this.isNear(x, y, mouseX, mouseY))
            {
                return new Pair<>(keyframe, KeyframeType.REGULAR);
            }

            int lx = this.keyframes.toGraphX(this.handleX(keyframe, true));
            int ly = this.toGraphY(this.handleY(keyframe, true));

            if (this.hasHandle(keyframe, true) && this.isNear(lx, ly, mouseX, mouseY))
            {
                return new Pair<>(keyframe, KeyframeType.LEFT_HANDLE);
            }

            int rx = this.keyframes.toGraphX(this.handleX(keyframe, false));
            int ry = this.toGraphY(this.handleY(keyframe, false));

            if (this.hasHandle(keyframe, false) && this.isNear(rx, ry, mouseX, mouseY))
            {
                return new Pair<>(keyframe, KeyframeType.RIGHT_HANDLE);
            }
        }

        return null;
    }

    @Override
    public void pickKeyframe(Keyframe keyframe)
    {
        this.keyframes.pickKeyframe(keyframe);
    }

    @Override
    public void selectKeyframe(Keyframe keyframe)
    {
        this.clearSelection();

        UIKeyframeSheet sheet = this.getSheet(keyframe);

        if (sheet != null)
        {
            sheet.selection.add(keyframe);
            this.pickKeyframe(keyframe);

            double x = keyframe.getTick();
            int y = this.toGraphY(this.pointY(keyframe));

            this.keyframes.getXAxis().shiftIntoMiddle(x);
            this.yAxis.shiftIntoMiddle(y);
        }
    }

    @Override
    public void resize()
    {}

    @Override
    public boolean mouseClicked(UIContext context)
    {
        return false;
    }

    @Override
    public void mouseReleased(UIContext context)
    {}

    @Override
    public void mouseScrolled(UIContext context)
    {
        if (context.mouseWheelHorizontal != 0)
        {
            double offsetX = (25F * BBSSettings.scrollingSensitivityHorizontal.get() * context.mouseWheelHorizontal) / this.keyframes.getXAxis().getZoom();

            this.keyframes.getXAxis().setShift(this.keyframes.getXAxis().getShift() - offsetX);
        }
        else if (Window.isAltPressed() && context.mouseWheel != 0D && this.getSelected() != null)
        {
            float delta = (float) (context.mouseWheel * 1F);
            this.moveSelectedBy(delta, true);
        }
        else
        {
            boolean x = Window.isShiftPressed();
            boolean y = Window.isCtrlPressed();
            boolean none = !x && !y;

            /* Scaling X */
            if (x && !y || none)
            {
                if (context.mouseWheel != 0D)
                {
                    this.keyframes.getXAxis().zoomAnchor(Scale.getAnchorX(context, this.keyframes.area), Math.copySign(this.keyframes.getXAxis().getZoomFactor(), context.mouseWheel));
                }
            }

            /* Scaling Y */
            if (y && !x || none)
            {
                if (context.mouseWheel != 0D)
                {
                    this.yAxis.zoomAnchor(Scale.getAnchorY(context, this.keyframes.contentArea), Math.copySign(this.yAxis.getZoomFactor(), context.mouseWheel));
                }
            }
        }
    }

    @Override
    public void handleMouse(UIContext context, int lastX, int lastY)
    {
        if (this.keyframes.isNavigating())
        {
            int mouseX = context.mouseX;
            int mouseY = context.mouseY;
            double offsetX = (mouseX - lastX) / this.keyframes.getXAxis().getZoom();
            double offsetY = -(mouseY - lastY) / this.yAxis.getZoom();

            this.keyframes.getXAxis().setShift(this.keyframes.getXAxis().getShift() - offsetX);
            this.yAxis.setShift(this.yAxis.getShift() - offsetY);
        }
    }

    @Override
    public void dragKeyframes(UIContext context, Pair<Keyframe, KeyframeType> type, int originalX, int originalY, float originalT, Object originalV)
    {
        if (type == null)
        {
            return;
        }

        Keyframe keyframe = type.a;

        if (type.b == KeyframeType.REGULAR)
        {
            float offsetX = (float) this.keyframes.fromGraphX(originalX) - originalT;
            double offsetY = this.fromGraphY(originalY) - this.valueY(originalV);

            float fx = (float) this.keyframes.fromGraphX(context.mouseX) - offsetX;
            Object fy = this.valueAt(this.fromGraphY(context.mouseY) - offsetY, originalV);

            if (!Window.isShiftPressed())
            {
                fx = Math.round(this.keyframes.fromGraphX(context.mouseX) - offsetX);
            }

            this.setTick(fx, false);
            this.setValue(fy, false);
        }
        else if (type.b == KeyframeType.LEFT_HANDLE)
        {
            keyframe.lx = -(float) ((this.keyframes.fromGraphX(context.mouseX)) - keyframe.getTick());
            keyframe.ly = (float) (this.fromGraphY(context.mouseY) - this.valueY(originalV));

            if (!Window.isShiftPressed())
            {
                keyframe.rx = keyframe.lx;
                keyframe.ry = -keyframe.ly;
            }
        }
        else if (type.b == KeyframeType.RIGHT_HANDLE)
        {
            keyframe.rx = (float) ((this.keyframes.fromGraphX(context.mouseX)) - keyframe.getTick());
            keyframe.ry = (float) (this.fromGraphY(context.mouseY) - this.valueY(originalV));

            if (!Window.isShiftPressed())
            {
                keyframe.lx = keyframe.rx;
                keyframe.ly = -keyframe.ry;
            }
        }

        this.keyframes.triggerChange();
    }

    @Override
    public void render(UIContext context)
    {
        this.renderGrid(context);
        this.renderGraph(context);
    }

    /**
     * Render grid that allows easier to see where are specific ticks
     */
    protected void renderGrid(UIContext context)
    {
        /* Draw horizontal grid */
        Area area = this.keyframes.area;
        int mult = this.keyframes.getXAxis().getMult();
        int hx = this.keyframes.getDuration() / mult;
        int ht = (int) this.keyframes.fromGraphX(area.x);

        for (int j = Math.max(ht / mult, 0); j <= hx; j++)
        {
            int x = this.keyframes.toGraphX(j * mult);

            if (x >= area.ex())
            {
                break;
            }

            String label = TimeUtils.formatTime(j * mult);

            context.batcher.box(x, area.y, x + 1, area.ey(), Colors.setA(Colors.WHITE, 0.25F));
            context.batcher.text(label, x + 4, area.y + 4);
        }

        /* Draw vertical grid */
        int ty = (int) this.fromGraphY(area.ey());
        int by = (int) this.fromGraphY(area.y - 12);

        int min = Math.min(ty, by) - 1;
        int max = Math.max(ty, by) + 1;
        mult = this.yAxis.getMult();

        min -= min % mult + mult;
        max -= max % mult - mult;

        for (int j = 0, c = (max - min) / mult; j < c; j++)
        {
            int y = this.toGraphY(min + j * mult);

            if (y > area.ey())
            {
                continue;
            }

            context.batcher.box(area.x, y, area.ex(), y + 1, Colors.setA(Colors.WHITE, 0.25F));
            context.batcher.text(String.valueOf(min + j * mult), area.x + 4, y + 4);
        }

        /* Render where the keyframe will be duplicated or added */
        if (!area.isInside(context))
        {
            return;
        }

        float currentTick = (float) this.keyframes.fromGraphX(context.mouseX);

        if (this.keyframes.isStacking())
        {
            UIKeyframeSheet current = this.sheet;
            List<Keyframe> selected = current.selection.getSelected();
            float mMin = Integer.MAX_VALUE;
            float mMax = Integer.MIN_VALUE;

            for (Keyframe keyframe : selected)
            {
                mMin = Math.min(keyframe.getTick(), mMin);
                mMax = Math.max(keyframe.getTick(), mMax);
            }

            float length = mMax - mMin + this.keyframes.getStackOffset();
            int times = (int) Math.max(1, Math.ceil((currentTick - mMax) / length));
            float x = 0;

            for (int i = 0; i < times; i++)
            {
                for (Keyframe keyframe : selected)
                {
                    int y = (int) this.yAxis.to(this.pointY(keyframe));
                    float tick = mMax + this.keyframes.getStackOffset() + (keyframe.getTick() - mMin) + x;

                    this.renderPreviewKeyframe(context, current, tick, y, Colors.YELLOW);
                }

                x += length;
            }
        }
        else if (Window.isCtrlPressed())
        {
            UIKeyframeSheet sheet = this.getSheet(context.mouseY);

            if (sheet != null)
            {
                float tick = currentTick;

                if (!Window.isShiftPressed())
                {
                    tick = Math.round(tick);
                }

                this.renderPreviewKeyframe(context, sheet, tick, context.mouseY, Colors.WHITE);
            }
        }
        else if (Window.isAltPressed())
        {
            UIKeyframeSheet current = this.sheet;
            List<Keyframe> selected = current.selection.getSelected();

            for (int i = 0; i < selected.size(); i++)
            {
                Keyframe first = selected.get(0);
                Keyframe keyframe = selected.get(i);
                int y = (int) this.yAxis.to(this.pointY(keyframe));

                this.renderPreviewKeyframe(context, current, currentTick + (keyframe.getTick() - first.getTick()), y, Colors.YELLOW);
            }
        }
    }

    private void renderPreviewKeyframe(UIContext context, UIKeyframeSheet sheet, double tick, int y, int color)
    {
        int x = this.keyframes.toGraphX(tick);
        float pulse = (float) Math.sin(context.getTickTransition() / 2D) * 0.1F;

        context.batcher.box(x - 4, y - 4, x + 4, y + 4, color == Colors.WHITE ? BBSSettings.keyframePreviewHighlight(pulse) : Colors.setA(color, pulse + 0.5F));
    }

    /**
     * Render the graph
     */
    @SuppressWarnings({"rawtypes", "IntegerDivisionInFloatingPointContext"})
    protected void renderGraph(UIContext context)
    {
        UIKeyframeSheet sheet = this.sheet;

        if (sheet == null || sheet.channel == null || sheet.channel.isEmpty())
        {
            return;
        }

        List keyframes = this.shownKeyframes();

        if (keyframes.isEmpty())
        {
            return;
        }

        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        Matrix4f matrix = context.batcher.getContext().getMatrices().peek().getPositionMatrix();

        KeyframeSegment segment = new KeyframeSegment();

        /* Render graph */
        LineBuilder lineBuilder = new LineBuilder(0.7F);

        for (int i = 0; i < keyframes.size(); i++)
        {
            Keyframe frame = (Keyframe) keyframes.get(i);
            Keyframe prev = i > 0 ? (Keyframe) keyframes.get(i - 1) : null;
            int x = this.keyframes.toGraphX(frame.getTick());
            int y = this.toGraphY(this.pointY(frame));

            if (i == 0 && x > this.keyframes.area.x)
            {
                lineBuilder.add(this.keyframes.area.x, y);
            }

            if (prev != null)
            {
                IInterp interp = this.interpolationOf(prev);
                int px = this.keyframes.toGraphX(prev.getTick());
                int py = this.toGraphY(this.pointY(prev));

                if (interp == Interpolations.CONST && !this.hasCustomCurve(prev))
                {
                    lineBuilder.add(x, py);
                    lineBuilder.push();
                }
                else if (interp != Interpolations.LINEAR || this.hasCustomCurve(prev))
                {
                    float steps = 50F;

                    for (int j = 1; j <= steps; j++)
                    {
                        float a = j / steps;

                        segment.setup(prev, frame, prev.getTick() + a * (frame.getTick() - prev.getTick()));

                        float interpolate = this.toCurveY(this.segmentY(segment));

                        lineBuilder.add(Lerps.lerp(px, x, a), interpolate);
                    }
                }
            }

            lineBuilder.add(x, y);

            if (i == keyframes.size() - 1 && x < this.keyframes.area.ex())
            {
                lineBuilder.add(this.keyframes.area.ex(), y);
            }

            boolean add = false;

            if (this.hasHandle(frame, false))
            {
                int rx = this.keyframes.toGraphX(this.handleX(frame, false));
                int ry = this.toGraphY(this.handleY(frame, false));

                lineBuilder.push();
                lineBuilder.add(x, y);
                lineBuilder.add(rx, ry);

                add = true;
            }

            if (this.hasHandle(frame, true))
            {
                int lx = this.keyframes.toGraphX(this.handleX(frame, true));
                int ly = this.toGraphY(this.handleY(frame, true));

                lineBuilder.push();
                lineBuilder.add(x, y);
                lineBuilder.add(lx, ly);

                add = true;
            }

            if (add)
            {
                lineBuilder.push();
                lineBuilder.add(x, y);
            }
        }

        lineBuilder.render(context.batcher, SolidColorLineRenderer.get(Colors.COLOR.set(Colors.setA(this.curveColor(), 1F))));

        /* Render track bars (horizontal lines) */
        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        /* Draw keyframe handles (outer) */
        int forcedIndex = 0;

        for (int i = 0; i < keyframes.size(); i++)
        {
            Keyframe frame = (Keyframe) keyframes.get(i);
            Keyframe prev = i > 0 ? (Keyframe) keyframes.get(i - 1) : null;
            float tick = frame.getTick();
            int x1 = this.keyframes.toGraphX(tick);
            int x2 = this.keyframes.toGraphX(tick + frame.getDuration());
            int y = this.toGraphY(this.pointY(frame));

            /* Render custom duration markers */
            if (x1 != x2)
            {
                int y1 = y - 8 + (forcedIndex % 2 == 1 ? -4 : 0);
                int color = this.isSelected(frame, i) ? Colors.WHITE :  Colors.setA(Colors.mulRGB(this.curveColor(), 0.9F), 0.75F);

                context.batcher.fillRect(builder, matrix, x1, y1 - 2, 1, 5, color, color, color, color);
                context.batcher.fillRect(builder, matrix, x2, y1 - 2, 1, 5, color, color, color, color);
                context.batcher.fillRect(builder, matrix, x1 + 1, y1, x2 - x1, 1, color, color, color, color);

                forcedIndex += 1;
            }

            boolean isPointHover = this.isNear(this.keyframes.toGraphX(frame.getTick()), y, context.mouseX, context.mouseY);
            boolean toRemove = Window.isCtrlPressed() && isPointHover;

            if (this.keyframes.isSelecting())
            {
                isPointHover = isPointHover || this.keyframes.getGrabbingArea(context).isInside(x1, y);
            }

            int kc = frame.getColor() != null ? frame.getColor().getRGBColor() | Colors.A100 : this.curveColor();
            int c = (this.isSelected(frame, i) || isPointHover ? Colors.WHITE : kc) | Colors.A100;

            if (toRemove)
            {
                c = Colors.RED | Colors.A100;
            }

            int offset = toRemove ? 4 : 3;

            UIKeyframeDopeSheet.renderShape(frame, context, builder, matrix, x1, y, offset, c);

            if (this.hasHandle(frame, false))
            {
                int rx = this.keyframes.toGraphX(this.handleX(frame, false));
                int ry = this.toGraphY(this.handleY(frame, false));

                UIKeyframeDopeSheet.renderShape(frame, context, builder, matrix, rx, ry, 3, c);
            }

            if (this.hasHandle(frame, true))
            {
                int lx = this.keyframes.toGraphX(this.handleX(frame, true));
                int ly = this.toGraphY(this.handleY(frame, true));

                UIKeyframeDopeSheet.renderShape(frame, context, builder, matrix, lx, ly, 3, c);
            }
        }

        /* Render keyframe handles (inner) */
        for (int j = 0; j < keyframes.size(); j++)
        {
            Keyframe frame = (Keyframe) keyframes.get(j);
            Keyframe prev = j > 0 ? (Keyframe) keyframes.get(j - 1) : null;
            int y = this.toGraphY(this.pointY(frame));

            int c = this.isSelected(frame, j) ? Colors.ACTIVE : 0;
            int mx = this.keyframes.toGraphX(frame.getTick());
            int mc = c | Colors.A100;
            IKeyframeShapeRenderer shapeResult = UIKeyframeDopeSheet.renderShape(frame, context, builder, matrix, mx, y, 2, mc);

            shapeResult.renderKeyframeBackground(context, builder, matrix, mx, y, 2, mc);

            if (this.hasHandle(frame, false))
            {
                int rx = this.keyframes.toGraphX(this.handleX(frame, false));
                int ry = this.toGraphY(this.handleY(frame, false));

                shapeResult = UIKeyframeDopeSheet.renderShape(frame, context, builder, matrix, rx, ry, 2, c | Colors.A100);
                shapeResult.renderKeyframeBackground(context, builder, matrix, rx, ry, 2, c | Colors.A100);
            }

            if (this.hasHandle(frame, true))
            {
                int lx = this.keyframes.toGraphX(this.handleX(frame, true));
                int ly = this.toGraphY(this.handleY(frame, true));

                shapeResult = UIKeyframeDopeSheet.renderShape(frame, context, builder, matrix, lx, ly, 2, c | Colors.A100);
                shapeResult.renderKeyframeBackground(context, builder, matrix, lx, ly, 2, c | Colors.A100);
            }
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            RenderSystem.enableBlend();
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }

    @Override
    public void postRender(UIContext context)
    {}

    @Override
    public void revealAt(UIKeyframeSheet sheet, float tick)
    {
        this.keyframes.getXAxis().centerIfOutside(tick);

        Keyframe closest = null;

        for (Object object : sheet.channel.getKeyframes())
        {
            Keyframe frame = (Keyframe) object;

            if (closest == null || Math.abs(frame.getTick() - tick) < Math.abs(closest.getTick() - tick))
            {
                closest = frame;
            }
        }

        if (closest != null)
        {
            this.yAxis.centerIfOutside(this.pointY(closest));
        }
    }

    @Override
    public void revealSelection()
    {
        Keyframe selected = this.getSelected();

        if (selected != null)
        {
            this.keyframes.getXAxis().centerIfOutside(selected.getTick());
            this.yAxis.centerIfOutside(this.pointY(selected));
        }
    }

    @Override
    public void saveState(MapType extra)
    {
        extra.putDouble("y_min", this.yAxis.getMinValue());
        extra.putDouble("y_max", this.yAxis.getMaxValue());
    }

    @Override
    public void restoreState(MapType extra)
    {
        this.yAxis.view(extra.getDouble("y_min"), extra.getDouble("y_max"));
    }
}
