package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.sync.OversizedRowPainter;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Renders individual cells/cards in the texture browser mosaic grid.
 */
public class TextureCellRenderer
{
    public static final int PADDING = 4;
    public static final int CAPTION_HEIGHT = 16;
    public static final int NAME_THRESHOLD = 60;

    public static void render(UIContext context, TextureEntry entry, TextureBrowserImages images, int x, int y, int w, int h, boolean hover, boolean selected)
    {
        Batcher2D batcher = context.batcher;
        int outline = selected ? TextureEditorStyle.accent() : (hover ? TextureEditorStyle.accentSoft() : BBSSettings.outlineFor(BBSSettings.surfaceRecessed()));
        int bg = hover ? TextureEditorStyle.hover() : TextureEditorStyle.recessed();

        batcher.clip(x, y, w, h, context);

        /* Card background & outline */
        if (selected)
        {
            batcher.box(x, y, x + w, y + h, TextureEditorStyle.recessed());
            TextureEditorStyle.selectionGradient(batcher, x, y, x + w, y + h);
        }
        else
        {
            batcher.box(x, y, x + w, y + h, bg);
        }
        batcher.outline(x, y, x + w, y + h, outline, selected ? 2 : 1);

        if (entry.folder())
        {
            renderFolder(context, entry, x, y, w, h, hover);
        }
        else
        {
            renderTexture(context, entry, images, x, y, w, h, hover);
        }

        /* Render caption / filename at the bottom */
        if (w >= NAME_THRESHOLD)
        {
            renderCaption(context, entry, x, y, w, h, selected || hover);
        }

        /* Render pinned mark bookmark in top-left */
        if (TexturePins.isPinned(entry.link()))
        {
            batcher.icon(Icons.BOOKMARK, Colors.YELLOW, x + 2, y + 2);
        }

        OversizedRowPainter.paintTextureCell(context, entry, x, y, w, h);

        batcher.unclip(context);
    }

    private static void renderFolder(UIContext context, TextureEntry entry, int x, int y, int w, int h, boolean hover)
    {
        int room = h - CAPTION_HEIGHT;
        int iconSize = Math.max(20, Math.min(64, Math.round(room * 0.55F)));
        int cx = x + (w - iconSize) / 2;
        int cy = y + (room - iconSize) / 2;

        context.batcher.sizedIcon(Icons.FOLDER, hover ? Colors.WHITE : Colors.LIGHTEST_GRAY, cx, cy, iconSize, iconSize);
    }

    private static void renderTexture(UIContext context, TextureEntry entry, TextureBrowserImages images, int x, int y, int w, int h, boolean hover)
    {
        Batcher2D batcher = context.batcher;
        Texture texture = images.get(entry.link());
        int pw = w - PADDING * 2;
        int ph = h - PADDING * 2 - CAPTION_HEIGHT;

        if (texture == null)
        {
            int room = h - CAPTION_HEIGHT;
            int iconSize = Math.max(20, Math.min(64, Math.round(room * 0.50F)));
            int cx = x + (w - iconSize) / 2;
            int cy = y + (room - iconSize) / 2;

            batcher.sizedIcon(Icons.IMAGE, Colors.GRAY, cx, cy, iconSize, iconSize);
        }
        else
        {
            int tw = Math.max(1, texture.width);
            int th = Math.max(1, texture.height);
            float scale = Math.min(pw / (float) tw, ph / (float) th);
            int fw = Math.max(1, Math.round(tw * scale));
            int fh = Math.max(1, Math.round(th * scale));
            int fx = x + PADDING + (pw - fw) / 2;
            int fy = y + PADDING + (ph - fh) / 2;

            batcher.iconArea(Icons.CHECKBOARD, fx, fy, fw, fh);
            batcher.fullTexturedBox(texture, fx, fy, fw, fh);
        }
    }

    private static void renderCaption(UIContext context, TextureEntry entry, int x, int y, int w, int h, boolean active)
    {
        FontRenderer font = context.batcher.getFont();
        String caption = entry.caption();

        if (caption == null)
        {
            caption = entry.name();
        }

        int textY = y + h - CAPTION_HEIGHT + (CAPTION_HEIGHT - font.getHeight()) / 2;
        int maxW = w - PADDING * 2;
        String trimmed = font.limitToWidth(caption, maxW);
        int textX = x + (w - font.getWidth(trimmed)) / 2;

        context.batcher.textShadow(trimmed, textX, textY, active ? Colors.WHITE : Colors.LIGHTEST_GRAY);
    }
}
