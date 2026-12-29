package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.ui.film.clips.renderer.IUIClipRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.TimelineChrome;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector3i;

import java.util.List;

/**
 * Paints the clip timeline chrome (layers, clips, markers, loop, cursor, selection).
 */
public class ClipTimelineRenderer
{
    private final Area clipArea = new Area();

    private final ClipTimelineRenderHost host;

    public ClipTimelineRenderer(ClipTimelineRenderHost host)
    {
        this.host = host;
    }

    /**
     * Render cursor that displays tick position within a timeline area.
     */
    public static void renderCursor(UIContext context, String label, Area area, int x)
    {
        FontRenderer font = context.batcher.getFont();
        int width = font.getWidth(label) + 3;

        context.batcher.box(x, area.y, x + 2, area.ey(), Colors.CURSOR);

        int labelX = MathUtils.clamp(x + 4, area.x + 3, Math.max(area.x + 3, area.ex() - width - 3));

        context.batcher.textCard(label, labelX, area.ey() - 3 - font.getHeight(), Colors.WHITE, Colors.setA(Colors.CURSOR, 0.75F), 2);
    }

    public void paint(UIContext context)
    {
        Batcher2D batcher = context.batcher;
        Area area = this.host.getTimelineArea();
        int h = this.host.getLayerHeight();
        int leftEdge = this.host.toGraphX(0);

        if (leftEdge > area.x)
        {
            batcher.box(area.x, area.y, Math.min(leftEdge, area.ex()), area.ey(), Colors.A75);
        }

        area.render(batcher, Colors.A50);
        batcher.clip(this.host.getVerticalScroll().area, context);

        for (int i = 0; i < this.host.getLayerCount(); i++)
        {
            int ly = this.host.toLayerY(i);
            int stripeColor = (i % 2 == 0) ? 0x06ffffff : 0x00000000;

            if (stripeColor != 0)
            {
                batcher.box(leftEdge, ly, area.ex(), ly + h, stripeColor);
            }

            /* Subtle row divider */
            batcher.box(leftEdge, ly + h - 1, area.ex(), ly + h, 0x0cffffff);
        }

        batcher.unclip(context);
        batcher.clip(this.host.getVerticalScroll().area, context);

        this.renderTickMarkers(context, area.y, area.h);

        batcher.unclip(context);
        batcher.clip(this.host.getVerticalScroll().area, context);

        List<Clip> clips = this.host.getClips().get();

        for (int i = 0, c = clips.size(); i < c; i++)
        {
            Clip clip = clips.get(i);
            IUIClipRenderer renderer = this.host.getClipRenderers().get(clip);

            Area clipArea = this.host.fillClipArea(clip, this.clipArea, h);
            boolean selected = this.host.hasSelected(i);

            if (!this.host.hasEmbeddedView())
            {
                clipArea.y += 1;
                clipArea.h -= 2;
            }

            renderer.renderClip(context, this.host.getClipsElement(), clip, clipArea, selected, this.host.getDelegate().getClip() == clip);

            if (clip.locked.get())
            {
                if (clipArea.w >= 16)
                {
                    context.batcher.icon(Icons.LOCKED, Colors.A75, clipArea.ex() - 3, clipArea.my(), 1F, 0.5F);
                }

                continue;
            }

            int clipHandle = this.host.getClipHandle(clip, context, h);
            int color = this.host.getGrabMode() != 0 ? Colors.WHITE : Colors.A75;

            if (clipHandle == 1 || (selected && this.host.getGrabMode() == 1))
            {
                context.batcher.box(clipArea.x, clipArea.y, clipArea.x + 2, clipArea.ey(), Colors.WHITE);
                context.batcher.icon(Icons.CLIP_HANLDE_LEFT, color, clipArea.x, clipArea.y + 10, 0F, 0.5F);
            }
            else if (clipHandle == 2 || (selected && this.host.getGrabMode() == 2))
            {
                context.batcher.box(clipArea.ex() - 2, clipArea.y, clipArea.ex(), clipArea.ey(), Colors.WHITE);
                context.batcher.icon(Icons.CLIP_HANLDE_RIGHT, color, clipArea.ex(), clipArea.y + 10, 1F, 0.5F);
            }
        }

        this.renderAddPreview(context, h);
        this.renderLoopingRegion(context, area.y);
        this.renderSelection(context);

        batcher.unclip(context);
        batcher.clip(area, context);

        String label = TimeUtils.formatTime(this.host.getDelegate().getCursor()) + "/" + TimeUtils.formatTime(this.host.getClips().calculateDuration());

        TimelineChrome.render(context, area, area, this.host.getScale(), this.host.getScale().getMult() * 2);
        this.host.getMarkers().render(context);
        renderCursor(context, label, area, this.host.toGraphX(this.host.getDelegate().getCursor()));

        batcher.unclip(context);
        batcher.clip(this.host.getVerticalScroll().area, context);

        this.host.getVerticalScroll().renderScrollbar(batcher);

        batcher.unclip(context);
    }

    private void renderAddPreview(UIContext context, int h)
    {
        Vector3i addPreview = this.host.getAddPreview();

        if (addPreview == null)
        {
            return;
        }

        int x = this.host.toGraphX(addPreview.x);
        int y = this.host.toLayerY(addPreview.y);
        int d = this.host.toGraphX(addPreview.x + addPreview.z);

        context.batcher.outline(x, y, d, y + h, Colors.WHITE);
    }

    private void renderTickMarkers(UIContext context, int y, int h)
    {
        int mult = this.host.getScale().getMult() * 2;
        int start = (int) this.host.getScale().getMinValue();
        int end = (int) this.host.getScale().getMaxValue();
        int max = Integer.MAX_VALUE;

        start -= start % mult;
        end -= end % mult;

        start = MathUtils.clamp(start, 0, max);
        end = MathUtils.clamp(end, mult, max);

        for (int j = start; j <= end; j += mult)
        {
            int xx = this.host.toGraphX(j);

            context.batcher.box(xx, y, xx + 1, y + h, Colors.setA(Colors.WHITE, 0.2F));
        }
    }

    private void renderSelection(UIContext context)
    {
        if (this.host.isBoxSelecting())
        {
            context.batcher.normalizedBox(this.host.getBoxSelectLastX(), this.host.getBoxSelectLastY(), context.mouseX, context.mouseY, Colors.setA(Colors.ACTIVE, 0.25F));
        }
    }

    private void renderLoopingRegion(UIContext context, int y)
    {
        int loopMin = this.host.getLoopMin();
        int loopMax = this.host.getLoopMax();

        if (loopMin == loopMax)
        {
            return;
        }

        Area area = this.host.getTimelineArea();
        int min = Math.min(loopMin, loopMax);
        int max = Math.max(loopMin, loopMax);

        int minX = this.host.toGraphX(min);
        int maxX = this.host.toGraphX(max);

        if (maxX >= area.x + 1 && minX < area.ex() - 1)
        {
            minX = MathUtils.clamp(minX, area.x + 1, area.ex() - 1);
            maxX = MathUtils.clamp(maxX, area.x + 1, area.ex() - 1);

            float alpha = BBSSettings.editorLoop.get() ? 1 : 0.4F;
            int color = Colors.mulRGB(0xff88ffff, alpha);

            context.batcher.gradientVBox(minX, y, maxX, area.ey(), Colors.mulRGB(0x0000ffff, alpha), Colors.mulRGB(0xaa0088ff, alpha));
            context.batcher.box(minX, y, minX + 1, area.ey(), color);
            context.batcher.box(maxX - 1, y, maxX, area.ey(), color);
        }
    }
}
