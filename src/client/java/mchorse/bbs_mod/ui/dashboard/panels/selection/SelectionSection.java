package mchorse.bbs_mod.ui.dashboard.panels.selection;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * A column heading. Drawn by hand because UILabel's background is a card hugging the
 * text, not the full width bar this needs. Spans its column edge to edge, so the
 * headings of both columns line up into one strip across the card.
 */
public class SelectionSection extends UIElement
{
    private final IKey label;
    private final SurfacePainter surface;
    private final SeamX seamX;

    public SelectionSection(IKey label, SurfacePainter surface, SeamX seamX)
    {
        this.label = label;
        this.surface = surface;
        this.seamX = seamX;

        /* Matches the margin the next heading puts above itself, so the rows in
         * between sit the same distance from the heading above and the one below */
        this.h(SelectionLayout.SECTION_H).marginBottom(SelectionLayout.HEADER_MARGIN);
    }

    @Override
    public void render(UIContext context)
    {
        int x = this.area.x;
        int ex = this.area.ex();
        int y = this.area.y;
        int ey = this.area.ey();
        int outline = BBSSettings.outlineFor(SelectionLayout.SECTION_BG);
        int seam = this.seamX.get();

        this.surface.paint(context, x, y, ex, ey, SelectionLayout.SECTION_BG);
        context.batcher.box(x, y, ex, y + 1, outline);
        context.batcher.box(x, ey - 1, ex, ey, outline);

        /* Every side except the one the column seam already owns: the seam is drawn
         * on the pixel just past that edge, so capping it too doubles the line. The
         * card's own frame sits under the outer edges, so those cost nothing. */
        if (x != seam)
        {
            context.batcher.box(x, y, x + 1, ey, outline);
        }

        if (ex != seam)
        {
            context.batcher.box(ex - 1, y, ex, ey, outline);
        }

        context.batcher.text(this.label.get(), x + SelectionLayout.CONTENT_X,
            this.area.my() - context.batcher.getFont().getHeight() / 2, Colors.WHITE);

        super.render(context);
    }

    @FunctionalInterface
    public interface SurfacePainter
    {
        void paint(UIContext context, int x1, int y1, int x2, int y2, int neutral);
    }

    @FunctionalInterface
    public interface SeamX
    {
        int get();
    }
}
