package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

/** Rows and sortable details columns use the same selection and resources as the mosaic. */
public final class TextureGridRenderer
{
    private static final float[] COLUMNS = {0F, 0.35F, 0.53F, 0.65F, 0.77F, 1F};

    private TextureGridRenderer()
    {}

    public static String size(long bytes)
    {
        if (bytes < 1024L)
        {
            return bytes + " B";
        }

        return bytes < 1048576L ? String.format(Locale.ROOT, "%.1f KiB", bytes / 1024D)
            : String.format(Locale.ROOT, "%.1f MiB", bytes / 1048576D);
    }

    public static void row(UITextureBrowser browser, UIContext context, TextureEntry entry, int x, int y, int width,
        boolean hover, boolean selected, boolean details)
    {
        if (selected)
        {
            TextureEditorStyle.selectionGradient(context.batcher, x, y, x + width, y + 24);
        }
        else if (hover)
        {
            context.batcher.box(x, y, x + width, y + 24, TextureEditorStyle.hover());
        }

        Texture texture = entry.folder() ? null : browser.images.get(entry.link());

        if (texture == null)
        {
            context.batcher.icon(entry.folder() ? Icons.FOLDER : Icons.IMAGE, Colors.LIGHTEST_GRAY, x + 2, y + 4);
        }
        else
        {
            float scale = Math.min(18F / texture.width, 18F / texture.height);
            context.batcher.fullTexturedBox(texture, x + 2, y + 3, Math.max(1, Math.round(texture.width * scale)), Math.max(1, Math.round(texture.height * scale)));
        }

        int nameWidth = details ? (int) (width * COLUMNS[1]) : width;
        text(context, entry.caption(), x + 24, y + 8, Math.max(1, nameWidth - 28), Colors.WHITE);

        if (!details)
        {
            return;
        }

        TextureBrowserListing.Metadata metadata = browser.listing.metadata(entry.link());
        String dimensions = metadata.width() > 0 ? metadata.width() + " × " + metadata.height() : "";
        int dot = entry.name().lastIndexOf('.');
        String extension = !entry.folder() && dot >= 0 ? entry.name().substring(dot + 1).toUpperCase(Locale.ROOT) : "";
        String date = metadata.modified() > 0L ? DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(metadata.modified())) : "";
        String[] values = {dimensions, extension, entry.folder() ? "" : size(metadata.size()), date};

        for (int i = 0; i < values.length; i++)
        {
            int left = x + (int) (width * COLUMNS[i + 1]);
            int right = x + (int) (width * COLUMNS[i + 2]);
            text(context, values[i], left + 4, y + 8, Math.max(1, right - left - 8), Colors.LIGHTER_GRAY);
        }
    }

    private static void text(UIContext context, String text, int x, int y, int width, int color)
    {
        context.batcher.textShadow(context.batcher.getFont().limitToWidth(text, width), x, y, color);
    }

    public static void header(UITextureBrowser browser, UIContext context, int x, int y, int width)
    {
        context.batcher.box(x, y, x + width, y + 24, BBSSettings.surfaceDark());
        String[] captions = {UIKeys.TEXTURES_BROWSER_SORT_NAME.get(), UIKeys.TEXTURES_BROWSER_DIMENSIONS.get(),
            UIKeys.TEXTURES_BROWSER_FORMAT.get(), UIKeys.TEXTURES_BROWSER_SORT_SIZE.get(), UIKeys.TEXTURES_BROWSER_SORT_DATE.get()};

        for (int i = 0; i < captions.length; i++)
        {
            int left = x + (int) (width * COLUMNS[i]);
            int right = x + (int) (width * COLUMNS[i + 1]);
            text(context, captions[i], left + 4, y + 8, Math.max(1, right - left - 8), Colors.LIGHTEST_GRAY);
            context.batcher.box(right - 1, y + 4, right, y + 20, TextureEditorStyle.outline());
        }
    }

    public static void sortHeader(UITextureBrowser browser, int mouseX, int width)
    {
        TextureSort sort = mouseX < width * COLUMNS[1] ? TextureSort.NAME
            : mouseX < width * COLUMNS[2] ? TextureSort.DIMENSIONS
            : mouseX < width * COLUMNS[3] ? TextureSort.FORMAT
            : mouseX < width * COLUMNS[4] ? TextureSort.SIZE : TextureSort.DATE;

        if (browser.preferences().sort.get().equals(sort.id))
        {
            browser.preferences().descending.set(!browser.preferences().descending.get());
        }

        browser.setSort(sort);
    }
}
