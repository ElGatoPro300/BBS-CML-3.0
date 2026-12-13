package mchorse.bbs_mod.ui.utils.renderers;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.line.LineBuilder;
import mchorse.bbs_mod.graphics.line.SolidColorLineRenderer;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.InterpolationUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.IInterp;

public class InterpolationRenderer
{
    private static Color color = new Color();

    public static void renderInterpolationPreview(IInterp interp, UIContext context, int x, int y, float anchorX, float anchorY, int duration)
    {
        if (interp == null)
        {
            return;
        }

        int w = 156;
        int h = 114;
        int pad = 8;

        x = MathUtils.clamp(x - (int) (w * anchorX), 5, context.menu.width - w - 5);
        y = MathUtils.clamp(y - (int) (h * anchorY), 5, context.menu.height - h - 5);

        Area.SHARED.set(x, y, w, h);

        int bg = BBSSettings.surfaceDark();

        context.batcher.dropShadow(x, y + 8, x + w, y + h, 8, Colors.A50, 0);

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, Area.SHARED);
        }
        else
        {
            Area.SHARED.render(context.batcher, bg);
        }

        context.batcher.outline(x, y, x + w, y + h, BBSSettings.outlineFor(bg));

        int accent = BBSSettings.primaryColor.get();
        FontRenderer font = context.batcher.getFont();
        int fh = font.getHeight();
        String name = font.limitToWidth(InterpolationUtils.getName(interp).get(), w - pad * 2 - 8);

        context.batcher.box(x + pad, y + pad + 1, x + pad + 3, y + pad + fh - 1, Colors.A100 | accent);
        context.batcher.textShadow(name, x + pad + 7, y + pad, Colors.WHITE);

        int graphY = y + pad + fh + 5;
        int graphH = h - (graphY - y) - pad;

        renderModernGraph(interp, context, accent, x + pad, graphY, w - pad * 2, graphH, duration, 12);
    }

    public static void renderInterpolationGraph(IInterp interp, UIContext context, Color fg, int fontColor, int x, int y, int w, int h, int duration, int padding)
    {
        if (interp == null)
        {
            return;
        }

        final float iterations = 40;

        LineBuilder grid = new LineBuilder(0.25F);

        /* Border */
        grid.add(x, y);
        grid.add(x, y + h);
        grid.add(x + w, y + h);
        grid.add(x + w, y);
        grid.add(x, y);

        /* Vertical middle */
        grid.push();
        grid.add(x + w / 2, y);
        grid.add(x + w / 2, y + h);

        /* Horizontal middle */
        grid.push();
        grid.add(x, y + h / 2);
        grid.add(x + w, y + h / 2);

        /* Padding */
        grid.push();
        grid.add(x, y + h - padding);
        grid.add(x + w, y + h - padding);

        grid.push();
        grid.add(x, y + padding);
        grid.add(x + w, y + padding);

        grid.render(context.batcher, SolidColorLineRenderer.get(fg));

        fg.a = 1F;

        context.batcher.clip(x - 1, y, w + 10, h, context);

        /* Render the interpolation graph */
        LineBuilder line = new LineBuilder(0.75F);

        for (int i = 0; i <= iterations; i++)
        {
            float factor = i / iterations;
            float value = 1 - interp.interpolate(0, 1, factor);

            float x1 = x + factor * w;
            float y1 = y + padding + value * (h - padding * 2F);

            line.add(x1, y1);
        }

        line.render(context.batcher, SolidColorLineRenderer.get(fg));

        context.batcher.text("A", x + 4, (y + h - padding) + 4, fontColor);
        context.batcher.text("B", x + w - 9, (y + padding) - context.batcher.getFont().getHeight() - 4, fontColor);

        float tick = context.getTickTransition() % (duration + 20);
        float factor = MathUtils.clamp(tick / (float) duration, 0, 1);
        int px = x + w + 5;
        int py = y + padding + (int) ((1 - interp.interpolate(0, 1, factor)) * (h - padding * 2F));

        context.batcher.box(px - 2, py - 2, px + 2, py + 2, Colors.A100 + fg.getRGBColor());
        context.batcher.unclip(context);
    }

    /**
     * Modern CML 3.0 interpolation graph with recessed canvas, 4x4 grid, diagonal linear guide,
     * high-resolution curve, live tracer dot along the curve, and right-side motion bar.
     */
    public static void renderModernGraph(IInterp interp, UIContext context, int accentRgb, int x, int y, int w, int h, int duration, int padding)
    {
        if (interp == null)
        {
            return;
        }

        int gaugeW = 10;
        int graphW = Math.max(20, w - gaugeW - 6);
        int innerH = Math.max(10, h - padding * 2);

        /* Recessed graph container */
        context.batcher.box(x, y, x + graphW, y + h, 0x88090c12);
        context.batcher.outline(x, y, x + graphW, y + h, 0x24ffffff);

        /* Subtle 4x4 grid + A/B baseline guides */
        Color gridColor = new Color().set(0x1affffff, true);
        LineBuilder grid = new LineBuilder(0.25F);

        for (int i = 1; i < 4; i++)
        {
            float gx = x + graphW * (i / 4F);
            float gy = y + padding + innerH * (i / 4F);

            grid.add(gx, y + 1);
            grid.add(gx, y + h - 1);
            grid.push();
            grid.add(x + 1, gy);
            grid.add(x + graphW - 1, gy);
            grid.push();
        }

        grid.add(x + 1, y + padding);
        grid.add(x + graphW - 1, y + padding);
        grid.push();
        grid.add(x + 1, y + h - padding);
        grid.add(x + graphW - 1, y + h - padding);
        grid.render(context.batcher, SolidColorLineRenderer.get(gridColor));

        /* Faint diagonal linear reference */
        Color refColor = new Color().set(0x28ffffff, true);
        LineBuilder ref = new LineBuilder(0.35F);

        ref.add(x, y + h - padding);
        ref.add(x + graphW, y + padding);
        ref.render(context.batcher, SolidColorLineRenderer.get(refColor));

        /* High-resolution curve */
        context.batcher.clip(x + 1, y + 1, graphW - 2, h - 2, context);

        final int iterations = 60;
        Color curveColor = new Color().set(accentRgb, false);
        curveColor.a = 1F;

        LineBuilder line = new LineBuilder(1.15F);

        for (int i = 0; i <= iterations; i++)
        {
            float factor = i / (float) iterations;
            float value = 1F - (float) interp.interpolate(0D, 1D, factor);
            float lx = x + factor * graphW;
            float ly = y + padding + value * innerH;

            line.add(lx, ly);
        }

        line.render(context.batcher, SolidColorLineRenderer.get(curveColor));

        /* Live tracer dot along the curve */
        float tick = context.getTickTransition() % (duration + 18);
        float factor = MathUtils.clamp(tick / (float) duration, 0F, 1F);
        float interpVal = (float) interp.interpolate(0D, 1D, factor);
        int dotX = x + Math.round(factor * graphW);
        int dotY = y + padding + Math.round((1F - interpVal) * innerH);
        int accentFull = Colors.A100 | (accentRgb & 0x00FFFFFF);

        context.batcher.box(dotX - 3, dotY - 3, dotX + 3, dotY + 3, Colors.setA(accentFull, 0.35F));
        context.batcher.box(dotX - 2, dotY - 2, dotX + 2, dotY + 2, Colors.WHITE);

        /* Subtle A / B labels clamped inside the graph canvas */
        int fh = context.batcher.getFont().getHeight();
        int labelAY = Math.min(y + h - fh - 1, y + h - padding + 2);
        int labelBY = Math.max(y + 2, y + padding - fh - 1);

        context.batcher.text("A", x + 4, labelAY, Colors.setA(Colors.WHITE, 0.45F));
        context.batcher.text("B", x + graphW - 9, labelBY, Colors.setA(Colors.WHITE, 0.45F));

        context.batcher.unclip(context);

        /* Right-side vertical motion bar */
        int barX = x + graphW + 6;
        int barCx = barX + gaugeW / 2;

        context.batcher.box(barX, y, barX + gaugeW, y + h, 0x88090c12);
        context.batcher.outline(barX, y, barX + gaugeW, y + h, 0x24ffffff);
        context.batcher.box(barCx, y + padding, barCx + 1, y + h - padding, 0x28ffffff);
        context.batcher.box(barX + 2, y + padding, barX + gaugeW - 2, y + padding + 1, 0x44ffffff);
        context.batcher.box(barX + 2, y + h - padding, barX + gaugeW - 2, y + h - padding + 1, 0x44ffffff);

        int clampedDotY = MathUtils.clamp(dotY, y + 3, y + h - 3);

        context.batcher.box(barX + 2, clampedDotY - 2, barX + gaugeW - 2, clampedDotY + 2, accentFull);
    }
}
