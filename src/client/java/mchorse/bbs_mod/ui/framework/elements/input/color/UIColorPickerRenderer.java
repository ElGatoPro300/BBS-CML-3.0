package mchorse.bbs_mod.ui.framework.elements.input.color;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.renderer.GameRenderer;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

/**
 * Low-level 2D/GL rendering adapter for {@link UIColorPicker}.
 * Keeps surface backdrop, HSV/RGB gradients, alpha checkerboard, and markers out of the UI orchestrator.
 */
public final class UIColorPickerRenderer
{
    private static final int DRAG_RGB_RED = 1;
    private static final int DRAG_RGB_GREEN = 2;
    private static final int DRAG_RGB_BLUE = 3;
    private static final int DRAG_RGB_ALPHA = 4;

    private final Color tempColor = new Color();
    private final Color tempColor2 = new Color();

    public static void renderPopupSurface(UIContext context, Area area)
    {
        int shadowColor = BBSSettings.surfaceColor();

        context.batcher.dropShadow(area.x, area.y, area.ex(), area.ey(), 10, Colors.A25 | shadowColor, shadowColor);

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, area);
        }
        else
        {
            area.render(context.batcher, BBSSettings.surfaceDark());
        }

        context.batcher.outline(area.x, area.y, area.ex(), area.ey(), Colors.A25);
    }

    public static void renderAlphaPreviewQuad(Batcher2D batcher, int x1, int y1, int x2, int y2, Color color)
    {
        Matrix4f matrix4f = batcher.getContext().pose().last().pose();
        BufferBuilder builder = Tesselator.getInstance().getBuilder();

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        builder.vertex(matrix4f, x1, y1, 0F).color(color.r, color.g, color.b, 1F).endVertex();
        builder.vertex(matrix4f, x1, y2, 0F).color(color.r, color.g, color.b, 1F).endVertex();
        builder.vertex(matrix4f, x2, y1, 0F).color(color.r, color.g, color.b, 1F).endVertex();
        builder.vertex(matrix4f, x2, y1, 0F).color(color.r, color.g, color.b, color.a).endVertex();
        builder.vertex(matrix4f, x1, y2, 0F).color(color.r, color.g, color.b, color.a).endVertex();
        builder.vertex(matrix4f, x2, y2, 0F).color(color.r, color.g, color.b, color.a).endVertex();

        BufferUploader.drawWithShader(builder.end());
    }

    public static void renderRect(Batcher2D batcher, Color color, boolean editAlpha, int x1, int y1, int x2, int y2)
    {
        if (editAlpha)
        {
            batcher.iconArea(Icons.CHECKBOARD, x1, y1, x2 - x1, y2 - y1);
            renderAlphaPreviewQuad(batcher, x1, y1, x2, y2, color);
        }
        else
        {
            batcher.box(x1, y1, x2, y2, color.getARGBColor());
        }
    }

    public void renderHsv(Batcher2D batcher, Area picker, Area hue, Area alpha, Color hsv, boolean editAlpha)
    {
        int hueColor = Colors.HSVtoRGB(this.tempColor, hsv.r, 1F, 1F).getARGBColor();

        batcher.gradientHBox(picker.x, picker.y, picker.ex(), picker.ey(), Colors.WHITE, hueColor);
        batcher.gradientVBox(picker.x, picker.y, picker.ex(), picker.ey(), 0x00000000, Colors.A100);
        this.renderHueSlider(batcher, hue);

        if (editAlpha && alpha.w > 0)
        {
            this.renderAlphaSlider(batcher, alpha, hsv);
        }

        batcher.outline(picker.x, picker.y, picker.ex(), picker.ey(), Colors.A25);
        batcher.outline(hue.x, hue.y, hue.ex(), hue.ey(), Colors.A25);

        if (editAlpha && alpha.w > 0)
        {
            batcher.outline(alpha.x, alpha.y, alpha.ex(), alpha.ey(), Colors.A25);
        }

        int markerX = picker.x + (int) ((picker.w - 1) * hsv.g);
        int markerY = picker.y + (int) ((picker.h - 1) * (1F - hsv.b));

        this.renderSquareMarker(batcher, markerX, markerY);
        this.renderVerticalBarMarker(batcher, hue, hue.y + (int) ((hue.h - 1) * hsv.r));

        if (editAlpha && alpha.w > 0)
        {
            this.renderVerticalBarMarker(batcher, alpha, alpha.y + (int) ((alpha.h - 1) * (1F - hsv.a)));
        }
    }

    public void renderRgb(Batcher2D batcher, Area red, Area green, Area blue, Area alpha, Color color, boolean editAlpha)
    {
        if (editAlpha)
        {
            batcher.iconArea(Icons.CHECKBOARD, alpha.x, red.y, alpha.w, alpha.ey() - red.y);
        }

        batcher.gradientHBox(red.x, red.y, red.ex(), red.ey(),
            this.tempColor.copy(color).set(0F, DRAG_RGB_RED).getARGBColor(),
            this.tempColor2.copy(color).set(1F, DRAG_RGB_RED).getARGBColor());
        batcher.gradientHBox(green.x, green.y, green.ex(), green.ey(),
            this.tempColor.copy(color).set(0F, DRAG_RGB_GREEN).getARGBColor(),
            this.tempColor2.copy(color).set(1F, DRAG_RGB_GREEN).getARGBColor());
        batcher.gradientHBox(blue.x, blue.y, blue.ex(), blue.ey(),
            this.tempColor.copy(color).set(0F, DRAG_RGB_BLUE).getARGBColor(),
            this.tempColor2.copy(color).set(1F, DRAG_RGB_BLUE).getARGBColor());

        if (editAlpha)
        {
            batcher.gradientHBox(alpha.x, alpha.y, alpha.ex(), alpha.ey(),
                this.tempColor.copy(color).set(0F, DRAG_RGB_ALPHA).getARGBColor(),
                this.tempColor2.copy(color).set(1F, DRAG_RGB_ALPHA).getARGBColor());
        }

        batcher.outline(red.x, red.y, red.ex(), editAlpha ? alpha.ey() : blue.ey(), Colors.A25);

        this.renderHorizontalMarker(batcher, red.x + 7 + (int) ((red.w - 14) * color.r), red.my());
        this.renderHorizontalMarker(batcher, green.x + 7 + (int) ((green.w - 14) * color.g), green.my());
        this.renderHorizontalMarker(batcher, blue.x + 7 + (int) ((blue.w - 14) * color.b), blue.my());

        if (editAlpha)
        {
            this.renderHorizontalMarker(batcher, alpha.x + 7 + (int) ((alpha.w - 14) * color.a), alpha.my());
        }
    }

    private void renderHueSlider(Batcher2D batcher, Area hue)
    {
        for (int i = 0; i < 6; i++)
        {
            float a = i / 6F;
            float b = (i + 1) / 6F;
            int top = Colors.HSVtoRGB(this.tempColor, a, 1F, 1F).getARGBColor();
            int bottom = Colors.HSVtoRGB(this.tempColor2, b, 1F, 1F).getARGBColor();

            batcher.gradientVBox(hue.x, hue.y + hue.h * a, hue.ex(), hue.y + hue.h * b, top, bottom);
        }
    }

    private void renderAlphaSlider(Batcher2D batcher, Area alpha, Color hsv)
    {
        int opaque = Colors.HSVtoRGB(this.tempColor, hsv.r, hsv.g, hsv.b).getARGBColor();

        this.tempColor2.copy(this.tempColor).a = 0F;

        batcher.iconArea(Icons.CHECKBOARD, alpha.x, alpha.y, alpha.w, alpha.h);
        batcher.gradientVBox(alpha.x, alpha.y, alpha.ex(), alpha.ey(), opaque, this.tempColor2.getARGBColor());
    }

    private void renderVerticalBarMarker(Batcher2D batcher, Area bar, int y)
    {
        int clampedY = Math.max(bar.y + 1, Math.min(bar.ey() - 2, y));

        batcher.box(bar.x - 1, clampedY - 2, bar.ex() + 1, clampedY + 3, Colors.A100);
        batcher.box(bar.x, clampedY - 1, bar.ex(), clampedY + 2, Colors.WHITE);
    }

    private void renderHorizontalMarker(Batcher2D batcher, int x, int y)
    {
        batcher.box(x - 3, y - 4, x + 3, y + 4, Colors.A100);
        batcher.box(x - 2, y - 3, x + 2, y + 3, Colors.WHITE);
    }

    private void renderSquareMarker(Batcher2D batcher, int x, int y)
    {
        batcher.outlineCenter(x, y, 4, Colors.A100);
        batcher.outlineCenter(x, y, 3, Colors.WHITE);
    }
}
