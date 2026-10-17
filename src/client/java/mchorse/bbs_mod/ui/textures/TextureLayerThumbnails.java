package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.textures.PixelRegion;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.ui.dashboard.textures.TextureCanvasSurface;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.UIContext;

/** One small atlas owns all layer previews, refreshed only when the document or frame changes. */
public final class TextureLayerThumbnails
{
    private static final int SIZE = 20;
    private final TextureCanvasSurface surface = new TextureCanvasSurface();
    private UITextureEditor seen;
    private long generation = -1L;
    private long revision = -1L;
    private PixelRegion region;

    public void update(UITextureEditor editor)
    {
        editor.session().pixels();
        PixelRegion visible = editor.visibleRegion();
        long version = editor.session().surface.generation();
        long currentRevision = editor.session().history.revision();
        if (this.seen == editor && this.generation == version && this.revision == currentRevision && visible.equals(this.region))
        {
            return;
        }
        TextureProject project = editor.session().project;
        int count = project.layers.getList().size();
        int[] pixels = new int[SIZE * SIZE * count];
        float scale = Math.min(SIZE / (float) visible.width(), SIZE / (float) visible.height());
        int width = Math.max(1, Math.round(visible.width() * scale));
        int height = Math.max(1, Math.round(visible.height() * scale));
        for (int layer = 0; layer < count; layer++)
        {
            int[] source = project.layers.getList().get(layer).pixels.get();
            for (int y = 0; y < height; y++)
            {
                for (int x = 0; x < width; x++)
                {
                    int sx = visible.x() + x * visible.width() / width;
                    int sy = visible.y() + y * visible.height() / height;
                    int target = x + (SIZE - width) / 2 + (layer * SIZE + y + (SIZE - height) / 2) * SIZE;
                    pixels[target] = source[sx + sy * project.width.get()];
                }
            }
        }
        TextureProject atlas = new TextureProject();
        atlas.initialize(SIZE, SIZE * count, pixels, "");
        this.surface.invalidate(new PixelRegion(0, 0, SIZE, SIZE * count));
        this.surface.update(atlas);
        this.seen = editor;
        this.generation = version;
        this.revision = currentRevision;
        this.region = visible;
    }

    public void render(UIContext context, int index, int x, int y)
    {
        if (this.surface.texture() != null)
        {
            context.batcher.texturedBox(this.surface.texture(), 0xffffffff, x, y, SIZE, SIZE,
                0, index * SIZE, SIZE, (index + 1) * SIZE, SIZE, this.surface.texture().height);
        }
    }

    public void close()
    {
        this.surface.close();
        this.seen = null;
    }
}
