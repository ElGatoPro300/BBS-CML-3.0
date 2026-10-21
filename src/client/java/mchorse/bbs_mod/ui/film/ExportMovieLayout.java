package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;

import java.util.List;

/** Measures the export card once for drawing and input, independently of the movie's aspect ratio. */
record ExportMovieLayout(TextBlock title, TextBlock subtitle, Area preview, TextBlock remaining,
                         TextBlock progress, Area bar, Area cancel, int lineHeight)
{
    record TextBlock(List<String> lines, Area area) {}

    static ExportMovieLayout measure(Area bounds, FontRenderer font, int textureWidth, int textureHeight,
        String title, String subtitle, String remaining, String progress)
    {
        int width = Math.max(1, Math.min(420, bounds.w - 32));
        int lineHeight = Math.max(14, font.getHeight() + 5);
        List<String> titleLines = font.wrap(title, width);
        List<String> subtitleLines = font.wrap(subtitle, width);
        List<String> remainingLines = font.wrap(remaining, width);
        List<String> progressLines = font.wrap(progress, width);
        int textHeight = (titleLines.size() + subtitleLines.size() + remainingLines.size() + progressLines.size()) * lineHeight;
        int fixedHeight = textHeight + 12 + 12 + 8 + 6 + 14 + 20;
        int maxPreviewHeight = Math.max(0, Math.min(236, bounds.h - 32 - fixedHeight));
        float aspect = textureWidth > 0 && textureHeight > 0 ? textureWidth / (float) textureHeight : 16F / 9F;
        int previewWidth = Math.min(width, Math.round(maxPreviewHeight * aspect));
        int previewHeight = Math.min(maxPreviewHeight, Math.round(previewWidth / aspect));
        int x = bounds.mx() - width / 2;
        int y = bounds.y + Math.max(16, (bounds.h - fixedHeight - previewHeight) / 2);

        TextBlock titleBlock = block(titleLines, x, y, width, lineHeight);
        TextBlock subtitleBlock = block(subtitleLines, x, titleBlock.area().ey(), width, lineHeight);
        Area preview = new Area(bounds.mx() - previewWidth / 2, subtitleBlock.area().ey() + 12, previewWidth, previewHeight);
        TextBlock remainingBlock = block(remainingLines, x, preview.ey() + 12, width, lineHeight);
        TextBlock progressBlock = block(progressLines, x, remainingBlock.area().ey(), width, lineHeight);
        Area bar = new Area(x, progressBlock.area().ey() + 8, width, 6);
        int buttonWidth = Math.min(80, width);
        Area cancel = new Area(bounds.mx() - buttonWidth / 2, bar.ey() + 14, buttonWidth, 20);

        return new ExportMovieLayout(titleBlock, subtitleBlock, preview, remainingBlock, progressBlock, bar, cancel, lineHeight);
    }

    private static TextBlock block(List<String> lines, int x, int y, int width, int lineHeight)
    {
        return new TextBlock(lines, new Area(x, y, width, lines.size() * lineHeight));
    }
}
