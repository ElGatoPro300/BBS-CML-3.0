package mchorse.bbs_mod.ui.particles.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.math.molang.expressions.MolangExpression;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.framework.elements.input.text.highlighting.TextSegment;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Clickable field that opens the MoLang editor for a particle expression. Surfaces
 * the expression's content directly with an icon, color bar, and live syntax-highlighted preview.
 */
public class UIMolangExpression extends UIClickable<UIMolangExpression>
{
    private static final int BAR_WIDTH_PX = 1;
    private static final int BAR_INSET_PX = 1;
    private static final int CODE_GAP_PX = 4;

    private static final MolangSyntaxHighlighter HIGHLIGHTER = new MolangSyntaxHighlighter();

    public Icon icon = Icons.CODE;
    public Supplier<MolangExpression> expression;
    public int barColor;

    private String cachedCode;
    private List<TextSegment> cachedSegments;

    public UIMolangExpression(Supplier<MolangExpression> expression, Consumer<UIMolangExpression> callback)
    {
        super(callback);

        this.expression = expression;
        this.h(UIConstants.CONTROL_HEIGHT);
    }

    public UIMolangExpression icon(Icon icon)
    {
        this.icon = icon;

        return this;
    }

    public UIMolangExpression barColor(int color)
    {
        this.barColor = color | Colors.A100;

        return this;
    }

    @Override
    protected UIMolangExpression get()
    {
        return this;
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        int bg = this.hover ? 0xFF202028 : 0xFF141418;
        int outline = this.hover ? 0xFF555566 : 0xFF282830;

        this.area.render(context.batcher, bg);
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), outline);

        int gutter = this.area.h;
        int barX = this.area.x + gutter + 2;
        int bar = this.barColor == 0 ? BBSSettings.primaryColor(Colors.A100) : this.barColor;

        context.batcher.box(barX, this.area.y + BAR_INSET_PX, barX + BAR_WIDTH_PX, this.area.ey() - BAR_INSET_PX, bar);

        context.batcher.icon(this.icon, this.hover ? Colors.LIGHTEST_GRAY : Colors.WHITE, this.area.x + gutter / 2, this.area.my(), 0.5F, 0.5F);

        MolangExpression expression = this.expression == null ? null : this.expression.get();
        String code = expression == null ? "" : expression.toString();

        FontRenderer font = context.batcher.getFont();
        int textX = barX + BAR_WIDTH_PX + CODE_GAP_PX;

        this.renderCode(context, font, this.segments(code, font), textX);
        this.renderLockedArea(context);
    }

    private List<TextSegment> segments(String code, FontRenderer font)
    {
        if (!code.equals(this.cachedCode))
        {
            this.cachedCode = code;
            this.cachedSegments = HIGHLIGHTER.parse(font, Collections.emptyList(), code, 0);

            for (TextSegment segment : this.cachedSegments)
            {
                segment.width = font.getWidth(segment.text);
            }
        }

        return this.cachedSegments;
    }

    private void renderCode(UIContext context, FontRenderer font, List<TextSegment> segments, int textX)
    {
        boolean shadow = HIGHLIGHTER.getStyle().shadow;
        int maxX = this.area.ex() - CODE_GAP_PX;
        int y = this.area.my(font.getHeight());
        int x = textX;

        for (TextSegment segment : segments)
        {
            if (x >= maxX)
            {
                break;
            }

            int color = segment.color | Colors.A100;

            if (x + segment.width <= maxX)
            {
                context.batcher.text(segment.text, x, y, color, shadow);
                x += segment.width;
            }
            else
            {
                context.batcher.text(font.limitToWidth(segment.text, maxX - x), x, y, color, shadow);

                break;
            }
        }
    }
}
