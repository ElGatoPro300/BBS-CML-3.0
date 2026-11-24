package mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.collab.presence.CollabTimelineCursorRenderer;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.shapes.IKeyframeShapeRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Renders the time grid, placement previews, track lanes, keyframe handles,
 * and collaborative presence overlay for {@link UIKeyframeDopeSheet}.
 */
final class DopeSheetGraphRenderer
{
    private final UIKeyframeDopeSheet owner;
    private final DopeSheetHierarchy hierarchy;

    DopeSheetGraphRenderer(UIKeyframeDopeSheet owner, DopeSheetHierarchy hierarchy)
    {
        this.owner = owner;
        this.hierarchy = hierarchy;
    }

    void renderGrid(UIContext context)
    {
        UIKeyframes keyframes = this.owner.getKeyframes();
        Area area = keyframes.graphArea;
        int mult = keyframes.getXAxis().getMult();
        int hx = keyframes.getDuration() / mult;
        int ht = (int) keyframes.fromGraphX(area.x);

        context.batcher.clip(area, context);

        for (int j = Math.max(ht / mult, 0); j <= hx; j++)
        {
            int x = keyframes.toGraphX(j * mult);

            if (x >= area.ex())
            {
                break;
            }

            String label = TimeUtils.formatTime(j * mult);

            context.batcher.box(x, area.y, x + 1, area.ey(), Colors.setA(Colors.WHITE, 0.25F));
            context.batcher.text(label, x + 4, area.y + 4);
        }

        context.batcher.unclip(context);

        if (!area.isInside(context))
        {
            return;
        }

        this.renderPlacementPreviews(context);
    }

    @SuppressWarnings({"rawtypes", "IntegerDivisionInFloatingPointContext"})
    void renderGraph(UIContext context)
    {
        List<UIKeyframeElement> elements = this.owner.getElements();

        if (elements.isEmpty())
        {
            return;
        }

        this.owner.updateScrollSize();

        Area area = this.owner.getKeyframes().graphArea;
        Matrix4f matrix = context.batcher.getContext().getMatrices().peek().getPositionMatrix();

        context.batcher.clip(area, context);
        this.renderElements(context, matrix, area, elements, 0, this.owner.getDopeSheetY());
        context.batcher.unclip(context);
    }

    void renderCollabPresence(UIContext context)
    {
        UIKeyframes keyframes = this.owner.getKeyframes();
        UIFilmPanel filmPanel = keyframes == null ? null : keyframes.getParent(UIFilmPanel.class);

        if (filmPanel == null)
        {
            return;
        }

        CollabTimelineCursorRenderer.renderKeyframeSheetPresence(this.owner, filmPanel, context);

        if (CollabFilmClientNetwork.isConnected() && filmPanel.getData() != null && keyframes.area.isInside(context))
        {
            int editorType = CollabTimelineCursorRenderer.resolveEditorType(filmPanel);

            if (editorType >= 0)
            {
                float tick = (float) keyframes.fromGraphX(context.mouseX);
                float row = (context.mouseY - this.owner.getDopeSheetY()) / (float) Math.max(1D, this.owner.getTrackHeight());
                List<Integer> selected = new ArrayList<>();
                List<UIKeyframeSheet> sheets = this.owner.getSheets();

                for (int s = 0; s < sheets.size(); s++)
                {
                    UIKeyframeSheet sheet = sheets.get(s);
                    int count = sheet.channel.getKeyframes().size();

                    for (int k = 0; k < count; k++)
                    {
                        if (sheet.selection.has(k))
                        {
                            selected.add((s << 16) | (k & 0xFFFF));
                        }
                    }
                }

                CollabPresenceClient.sendCursorThrottled(
                    filmPanel.getData().getId(),
                    editorType,
                    tick,
                    row,
                    selected,
                    filmPanel.getCursor()
                );
            }
        }
    }

    private void renderPlacementPreviews(UIContext context)
    {
        UIKeyframes keyframes = this.owner.getKeyframes();

        if (keyframes.isStacking())
        {
            List<UIKeyframeSheet> sheets = new ArrayList<>();
            float currentTick = (float) keyframes.fromGraphX(context.mouseX);

            for (UIKeyframeSheet sheet : this.owner.getInteractiveSheets())
            {
                if (sheet.selection.hasAny())
                {
                    sheets.add(sheet);
                }
            }

            for (UIKeyframeSheet current : sheets)
            {
                List<Keyframe> selected = current.selection.getSelected();
                float mmin = Integer.MAX_VALUE;
                float mmax = Integer.MIN_VALUE;

                for (Keyframe keyframe : selected)
                {
                    mmin = Math.min(keyframe.getTick(), mmin);
                    mmax = Math.max(keyframe.getTick(), mmax);
                }

                float length = mmax - mmin + keyframes.getStackOffset();
                int times = (int) Math.max(1, Math.ceil((currentTick - mmax) / length));
                float x = 0;

                for (int i = 0; i < times; i++)
                {
                    for (Keyframe keyframe : selected)
                    {
                        float tick = mmax + keyframes.getStackOffset() + (keyframe.getTick() - mmin) + x;

                        this.renderPreviewKeyframe(context, current, tick, Colors.YELLOW);
                    }

                    x += length;
                }
            }
        }
        else if (Window.isCtrlPressed())
        {
            UIKeyframeSheet sheet = this.owner.getSheet(context.mouseY);

            if (sheet != null)
            {
                float tick = (float) keyframes.fromGraphX(context.mouseX);

                if (!Window.isShiftPressed())
                {
                    tick = Math.round(tick);
                }

                this.renderPreviewKeyframe(context, sheet, tick, Colors.WHITE);
            }
        }
        else if (Window.isAltPressed() && !Window.isShiftPressed())
        {
            List<UIKeyframeSheet> sheets = new ArrayList<>();

            for (UIKeyframeSheet sheet : this.owner.getInteractiveSheets())
            {
                if (sheet.selection.hasAny())
                {
                    sheets.add(sheet);
                }
            }

            if (sheets.size() == 1)
            {
                UIKeyframeSheet current = sheets.get(0);
                UIKeyframeSheet hovered = this.owner.getSheet(context.mouseY);

                if (hovered == null || current.channel.getFactory() != hovered.channel.getFactory())
                {
                    return;
                }

                List<Keyframe> selected = current.selection.getSelected();

                for (int i = 0; i < selected.size(); i++)
                {
                    Keyframe first = selected.get(0);
                    Keyframe keyframe = selected.get(i);

                    this.renderPreviewKeyframe(context, hovered, Math.round(keyframes.fromGraphX(context.mouseX)) + (keyframe.getTick() - first.getTick()), Colors.YELLOW);
                }
            }
            else
            {
                float min = Float.MAX_VALUE;

                for (UIKeyframeSheet sheet : sheets)
                {
                    List<Keyframe> selected = sheet.selection.getSelected();

                    for (Keyframe keyframe : selected)
                    {
                        min = Math.min(min, keyframe.getTick());
                    }
                }

                for (UIKeyframeSheet sheet : sheets)
                {
                    List<Keyframe> selected = sheet.selection.getSelected();

                    for (int i = 0; i < selected.size(); i++)
                    {
                        Keyframe keyframe = selected.get(i);

                        this.renderPreviewKeyframe(context, sheet, Math.round(keyframes.fromGraphX(context.mouseX)) + (keyframe.getTick() - min), Colors.YELLOW);
                    }
                }
            }
        }
    }

    private void renderPreviewKeyframe(UIContext context, UIKeyframeSheet sheet, double tick, int color)
    {
        int x = this.owner.getKeyframes().toGraphX(tick);
        int y = this.owner.getDopeSheetY(sheet) + (int) this.owner.getTrackHeight() / 2;
        float a = (float) Math.sin(context.getTickTransition() / 2D) * 0.1F + 0.5F;
        int r = 4;

        context.batcher.box(x - r, y - r, x + r, y + r, Colors.setA(color, a));
    }

    private int renderElements(UIContext context, Matrix4f matrix, Area area, List<UIKeyframeElement> elements, int offset, int y)
    {
        int th = (int) this.owner.getTrackHeight();

        for (UIKeyframeElement element : elements)
        {
            if (element instanceof UIKeyframeSheet sheet)
            {
                if (this.hierarchy.isVisible(sheet))
                {
                    this.renderSheet(context, matrix, area, sheet, offset, y);
                }
            }
            else if (element instanceof UIKeyframeGroup group)
            {
                this.renderGroup(context, matrix, area, group, offset, y);
            }

            if (element instanceof UIKeyframeGroup group)
            {
                this.renderElements(context, matrix, area, group.getVisibleChildren(), offset + 10, y + th);
            }

            y += this.hierarchy.getElementHeight(element);
        }

        return y;
    }

    private void renderGroup(UIContext context, Matrix4f matrix, Area area, UIKeyframeGroup group, int offset, int y)
    {
        double trackHeight = this.owner.getTrackHeight();

        if (y + trackHeight < area.y || y > area.ey())
        {
            return;
        }

        if (group.packageSheet != null)
        {
            this.renderSheet(context, matrix, area, group.packageSheet, offset, y);

            return;
        }

        boolean hover = area.isInside(context) && context.mouseY >= y && context.mouseY < y + trackHeight;
        int th = (int) trackHeight;

        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        int rowIdx = Math.abs((y - this.owner.getDopeSheetY()) / Math.max(1, th));
        int laneBg = (rowIdx % 2 == 0) ? 0x05ffffff : 0x00000000;

        if (hover)
        {
            laneBg = Colors.setA(group.color, 0.12F);
        }

        if ((laneBg & Colors.A100) != 0)
        {
            context.batcher.fillRect(builder, matrix, area.x, y, area.w, th, laneBg, laneBg, laneBg, laneBg);
        }

        int dividerColor = 0x0cffffff;

        context.batcher.fillRect(builder, matrix, area.x, y + th - 1, area.w, 1, dividerColor, dividerColor, dividerColor, dividerColor);

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            RenderSystem.enableBlend();
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }

    @SuppressWarnings("rawtypes")
    private void renderSheet(UIContext context, Matrix4f matrix, Area area, UIKeyframeSheet sheet, int offset, int y)
    {
        double trackHeight = this.owner.getTrackHeight();

        if (!this.hierarchy.isVisible(sheet) || y + trackHeight < area.y || y > area.ey())
        {
            return;
        }

        UIKeyframes uiKeyframes = this.owner.getKeyframes();
        List keyframes = sheet.channel.getKeyframes();
        boolean hover = area.isInside(context) && context.mouseY >= y && context.mouseY < y + trackHeight;
        boolean pickPulse = uiKeyframes.shouldHighlightTrackPick(sheet);
        int my = y + (int) trackHeight / 2;
        int th = (int) trackHeight;
        int trackWidth = BBSSettings.editorTrackWidth.get();

        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        int rowIdx = Math.abs((y - this.owner.getDopeSheetY()) / Math.max(1, th));
        int laneBg = (rowIdx % 2 == 0) ? 0x05ffffff : 0x00000000;

        if (sheet.selection.hasAny())
        {
            laneBg = Colors.setA(sheet.color, 0.08F);
        }

        if (hover)
        {
            laneBg = Colors.setA(sheet.color, 0.14F);
        }

        if (pickPulse)
        {
            laneBg = Colors.setA(sheet.color, ModifierTrackPickVisuals.trackAlpha(hover));
        }

        if ((laneBg & Colors.A100) != 0)
        {
            context.batcher.fillRect(builder, matrix, area.x, y, area.w, th, laneBg, laneBg, laneBg, laneBg);
        }

        int dividerColor = 0x0cffffff;

        context.batcher.fillRect(builder, matrix, area.x, y + th - 1, area.w, 1, dividerColor, dividerColor, dividerColor, dividerColor);

        if (BBSSettings.editorTrackLines.get())
        {
            float lineAlpha = BBSSettings.editorTrackOpacity.get();

            if (hover)
            {
                lineAlpha += (1F - lineAlpha) * 0.8F;
            }
            else if (sheet.selection.hasAny())
            {
                lineAlpha += (1F - lineAlpha) * 0.4F;
            }

            int lineColor = Colors.setA(sheet.color, lineAlpha);
            int lineH = Math.max(1, trackWidth);

            context.batcher.fillRect(builder, matrix, area.x, my - lineH / 2, area.w, lineH, lineColor, lineColor, lineColor, lineColor);
        }

        /* Render bars indicating same values */
        for (int j = 1; j < keyframes.size(); j++)
        {
            Keyframe previous = (Keyframe) keyframes.get(j - 1);
            Keyframe frame = (Keyframe) keyframes.get(j);
            int kc = frame.getColor() != null ? frame.getColor().getRGBColor() : sheet.color;
            int c = Colors.setA(kc, BBSSettings.editorTrackOpacity.get());
            int xx = uiKeyframes.toGraphX(previous.getTick());
            int xxx = uiKeyframes.toGraphX(frame.getTick());

            if (previous.getFactory().compare(previous.getValue(), frame.getValue()))
            {
                int w = Math.max(3, trackWidth + 1);

                context.batcher.fillRect(builder, matrix, xx, my - w / 2, uiKeyframes.toGraphX(frame.getTick()) - xx, w, c, c, c, c);
            }

            if (Math.abs(xxx - xx) < 5)
            {
                int cc = Colors.setA(kc, 0.60F);

                context.batcher.fillRect(builder, matrix, xx - 2, my + 4, xxx - xx + 4, 2, cc, cc, cc, cc);
            }
        }

        if (uiKeyframes.posePending.shows(sheet))
        {
            int x = uiKeyframes.toGraphX(uiKeyframes.posePending.tick());
            float alpha = 0.35F + 0.55F * (0.5F + 0.5F * (float) Math.sin(context.getTickTransition() * 0.3D));
            int color = Colors.setA(sheet.color, alpha);

            context.batcher.fillRect(builder, matrix, x - 5, my - 5, 10, 1, color, color, color, color);
            context.batcher.fillRect(builder, matrix, x - 5, my + 4, 10, 1, color, color, color, color);
            context.batcher.fillRect(builder, matrix, x - 5, my - 4, 1, 8, color, color, color, color);
            context.batcher.fillRect(builder, matrix, x + 4, my - 4, 1, 8, color, color, color, color);
        }

        /* Draw keyframe handles (outer) */
        int forcedIndex = 0;
        Map<Integer, Integer> sheetHighlights = this.owner.getExternalHighlights().get(sheet.id);

        for (int j = 0; j < keyframes.size(); j++)
        {
            Keyframe frame = (Keyframe) keyframes.get(j);
            float tick = frame.getTick();
            int x1 = uiKeyframes.toGraphX(tick);
            int x2 = uiKeyframes.toGraphX(tick + frame.getDuration());

            if (x1 != x2)
            {
                int y1 = my - 8 + (forcedIndex % 2 == 1 ? -4 : 0);
                int color = sheet.selection.has(j) ? Colors.WHITE : Colors.setA(Colors.mulRGB(sheet.color, 0.9F), 0.75F);

                context.batcher.fillRect(builder, matrix, x1, y1 - 2, 1, 5, color, color, color, color);
                context.batcher.fillRect(builder, matrix, x2, y1 - 2, 1, 5, color, color, color, color);
                context.batcher.fillRect(builder, matrix, x1 + 1, y1, x2 - x1, 1, color, color, color, color);

                forcedIndex += 1;
            }

            boolean isPointHover = UIKeyframeDopeSheet.isNear(uiKeyframes.toGraphX(frame.getTick()), my, context.mouseX, context.mouseY, Window.isAltPressed() && Window.isShiftPressed());
            boolean toRemove = Window.isCtrlPressed() && isPointHover;

            if (uiKeyframes.isSelecting())
            {
                isPointHover = isPointHover || uiKeyframes.getGrabbingArea(context).isInside(x1, my);
            }

            int kc = frame.getColor() != null ? frame.getColor().getRGBColor() | Colors.A100 : sheet.color;
            int c = (sheet.selection.has(j) || isPointHover ? Colors.WHITE : kc) | Colors.A100;

            if (toRemove)
            {
                c = Colors.RED | Colors.A100;
            }

            if (sheetHighlights != null && sheetHighlights.containsKey(j))
            {
                int extColor = sheetHighlights.get(j) | Colors.A100;

                UIKeyframeDopeSheet.renderShape(frame, context, builder, matrix, x1, my, 5, extColor);
            }

            int pointOffset = toRemove ? 4 : 3;

            UIKeyframeDopeSheet.renderShape(frame, context, builder, matrix, x1, my, pointOffset, c);
        }

        /* Render keyframe handles (inner) */
        for (int j = 0; j < keyframes.size(); j++)
        {
            Keyframe frame = (Keyframe) keyframes.get(j);
            int c = sheet.selection.has(j) ? Colors.ACTIVE : 0;
            int mx = uiKeyframes.toGraphX(frame.getTick());
            int mc = c | Colors.A100;
            IKeyframeShapeRenderer shapeResult = UIKeyframeDopeSheet.renderShape(frame, context, builder, matrix, mx, my, 2, mc);

            shapeResult.renderKeyframeBackground(context, builder, matrix, mx, my, 2, mc);
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            RenderSystem.enableBlend();
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }
}
