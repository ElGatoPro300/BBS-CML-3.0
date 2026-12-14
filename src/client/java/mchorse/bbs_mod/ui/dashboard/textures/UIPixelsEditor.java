package mchorse.bbs_mod.ui.dashboard.textures;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.textures.PixelOperations;
import mchorse.bbs_mod.textures.PixelRegion;
import mchorse.bbs_mod.textures.TextureBrush;
import mchorse.bbs_mod.textures.TextureClipboard;
import mchorse.bbs_mod.textures.TextureLayerOperations;
import mchorse.bbs_mod.textures.TexturePixelActions;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.UICanvasEditor;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.resources.Pixels;

import org.joml.Vector2i;

import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Canvas adapter. Document operations and history live outside the widget tree. */
public class UIPixelsEditor extends UICanvasEditor
{
    private TextureEditSession session;
    private TextureBrush brush = new TextureBrush();
    private TextureClipboard clipboard = new TextureClipboard();
    private final TextureCanvasGesture gesture = new TextureCanvasGesture(this);
    private Supplier<Color> primary = Color::white;
    private Supplier<Color> secondary = Color::white;
    private Supplier<Float> background = () -> 0.7F;
    private Consumer<Integer> pick = (color) -> {};
    private Vector2i hovered;
    private long frameStartedAt;
    private boolean fitOnResize;

    public UIPixelsEditor()
    {
        this.keys().register(Keys.COPY, this::copySelection).inside().active(() -> this.session != null).category(UIKeys.TEXTURES_KEYS_CATEGORY);
        this.keys().register(Keys.CUT, () ->
        {
            this.copySelection();
            this.clearSelectionPixels();
        }).inside().active(() -> this.session != null);
        this.keys().register(Keys.PASTE, this::pasteSelection).inside().active(() -> this.clipboard.hasImage());
        this.keys().register(Keys.DELETE, this::clearSelectionPixels).inside().active(() -> this.session != null);
        this.keys().register(Keys.UNDO, this::undo).inside().active(this::canUndo);
        this.keys().register(Keys.REDO, this::redo).inside().active(this::canRedo);
    }

    public TextureEditSession session()
    {
        return this.session;
    }

    public TextureBrush brush()
    {
        return this.brush;
    }

    public void configure(TextureBrush brush, TextureClipboard clipboard, Consumer<Integer> pick)
    {
        this.brush = brush;
        this.clipboard = clipboard;
        this.pick = pick;
    }

    public UIPixelsEditor colorSupplier(Supplier<Color> supplier)
    {
        this.primary = supplier;
        return this;
    }

    public void secondaryColorSupplier(Supplier<Color> supplier)
    {
        this.secondary = supplier;
    }

    public UIPixelsEditor backgroundSupplier(Supplier<Float> supplier)
    {
        this.background = supplier;
        return this;
    }

    public int primaryColor()
    {
        return this.primary.get().getARGBColor();
    }

    public int secondaryColor()
    {
        return this.secondary.get().getARGBColor();
    }

    public Pixels getPixels()
    {
        return this.session == null ? null : this.session.pixels();
    }

    public int getBrushSize()
    {
        return this.brush.size;
    }

    public UIPixelsEditor setBrushSize(int size)
    {
        this.brush.size = Math.max(1, Math.min(256, size));
        return this;
    }

    protected void setSession(TextureEditSession session)
    {
        this.gesture.finish();
        if (this.session != null)
        {
            this.session.close();
        }
        this.session = session;
        this.fitOnResize = true;
        this.syncSize();
    }

    public void fitCanvas()
    {
        if (this.session != null)
        {
            PixelRegion visible = this.visibleRegion();
            this.setSize(visible.width(), visible.height());
            this.fitOnResize = false;
        }
    }

    @Override
    public void resize()
    {
        super.resize();
        if (this.fitOnResize && this.area.w > 60 && this.area.h > 60)
        {
            this.fitCanvas();
        }
    }

    public boolean isEditing()
    {
        return this.session != null;
    }

    public void finishStroke()
    {
        this.gesture.finish();
        this.dragging = false;
    }

    public void undo()
    {
        this.finishStroke();
        if (this.session != null && this.session.history.undo())
        {
            this.session.selection = null;
            this.session.invalidate();
            this.syncSize();
        }
    }

    public void redo()
    {
        this.finishStroke();
        if (this.session != null && this.session.history.redo())
        {
            this.session.selection = null;
            this.session.invalidate();
            this.syncSize();
        }
    }

    public boolean canUndo()
    {
        return this.session != null && this.session.history.canUndo();
    }

    public boolean canRedo()
    {
        return this.session != null && this.session.history.canRedo();
    }

    public void closeDocument()
    {
        this.gesture.finish();
        if (this.session != null)
        {
            this.session.close();
            this.session = null;
        }
    }

    public void deleteTexture()
    {
        this.closeDocument();
    }

    public PixelRegion visibleRegion()
    {
        TextureProject project = this.session.project;
        int width = project.width.get();
        int height = project.height.get();
        if (!project.animated.get())
        {
            return new PixelRegion(0, 0, width, height);
        }
        int fw = Math.min(width, project.frameWidth.get());
        int fh = Math.min(height, project.frameHeight.get());
        int columns = Math.max(1, width / fw);
        int[] order = project.frameOrder.get();
        int index = order.length == 0 ? 0 : order[Math.floorMod(this.session.frame, order.length)];
        return new PixelRegion(index % columns * fw, index / columns * fh, fw, fh);
    }

    public Vector2i documentPixel(int x, int y)
    {
        Vector2i pixel = super.getHoverPixel(x, y);
        if (this.session != null)
        {
            PixelRegion visible = this.visibleRegion();
            pixel.add(visible.x(), visible.y());
        }
        return pixel;
    }

    @Override
    public Vector2i getHoverPixel(int x, int y)
    {
        return this.documentPixel(x, y);
    }

    public void pickColor(Vector2i pixel)
    {
        if (this.session != null && this.visibleRegion().contains(pixel.x, pixel.y))
        {
            this.pick.accept(this.session.project.composite(pixel.x + pixel.y * this.session.project.width.get()));
        }
    }

    public void fillAt(Vector2i pixel, int color, boolean replace)
    {
        this.finishStroke();
        if (this.session != null)
        {
            PixelRegion region = this.session.selection == null ? this.visibleRegion() : this.session.selection;
            this.session.edit(() -> TexturePixelActions.fill(this.session.project, region, pixel.x, pixel.y, color, replace, this.brush));
        }
    }

    public void selectAll()
    {
        if (this.session != null)
        {
            this.session.selection = this.visibleRegion();
        }
    }

    public void deselect()
    {
        if (this.session != null)
        {
            this.session.selection = null;
        }
    }

    public void clearPixels(PixelRegion region)
    {
        TextureProject project = this.session.project;
        if (project.layer().locked.get()) return;
        int[] pixels = project.layer().pixels.get();
        for (int y = region.y(); y < region.y() + region.height(); y++)
        {
            Arrays.fill(pixels, region.x() + y * project.width.get(), region.x() + region.width() + y * project.width.get(), 0);
        }
    }

    public void clearSelectionPixels()
    {
        this.finishStroke();
        if (this.session != null)
        {
            PixelRegion region = this.session.selection == null ? this.visibleRegion() : this.session.selection;
            this.session.edit(() -> this.clearPixels(region));
        }
    }

    public void copySelection()
    {
        this.finishStroke();
        if (this.session != null)
        {
            PixelRegion region = this.session.selection == null ? this.visibleRegion() : this.session.selection;
            this.clipboard.set(region.width(), region.height(), PixelOperations.crop(this.session.project.flatten(), this.session.project.width.get(), region));
        }
    }

    public void pasteSelection()
    {
        this.finishStroke();
        if (this.session != null && this.clipboard.hasImage())
        {
            PixelRegion clip = this.visibleRegion();
            int x = this.session.selection == null ? clip.x() : this.session.selection.x();
            int y = this.session.selection == null ? clip.y() : this.session.selection.y();
            this.session.edit(() -> TexturePixelActions.paste(this.session.project, this.clipboard.pixels(), this.clipboard.width(), this.clipboard.height(), x, y, clip));
        }
    }

    /** Brightness and contrast, from -1 to 1, of the selection or of the whole visible frame, on the layer that is active. */
    public void adjustColors(float brightness, float contrast)
    {
        this.finishStroke();

        if (this.session != null && !this.session.project.layer().locked.get())
        {
            PixelRegion region = this.session.selection == null ? this.visibleRegion() : this.session.selection;

            this.session.edit(() -> PixelOperations.adjust(this.session.project.layer().pixels.get(), this.session.project.width.get(), region, brightness, contrast));
        }
    }

    /** Quarter turns clockwise of the whole image, every layer with it. */
    public void rotate(int turns)
    {
        this.finishStroke();

        if (this.session != null)
        {
            try
            {
                this.session.edit(() -> TextureLayerOperations.rotate(this.session.project, turns));
                this.deselect();
            }
            catch (RuntimeException e)
            {
                this.getContext().notifyError(UIKeys.GENERAL_ERROR);
            }
        }
    }

    /** Puts the colour of the pixel the cursor was last over on the clipboard as a hexadecimal number. */
    public void copyHoveredHex()
    {
        if (this.session != null && this.hovered != null && this.visibleRegion().contains(this.hovered.x, this.hovered.y))
        {
            int color = this.session.project.composite(this.hovered.x + this.hovered.y * this.session.project.width.get());

            Window.setClipboard(String.format("#%06X", color & 0xffffff));
        }
    }

    public void transform(int operation)
    {
        this.finishStroke();
        if (this.session != null && !this.session.project.layer().locked.get())
        {
            PixelRegion region = this.session.selection == null ? this.visibleRegion() : this.session.selection;
            this.session.edit(() -> PixelOperations.transform(this.session.project.layer().pixels.get(), this.session.project.width.get(), region, operation));
        }
    }

    protected void syncSize()
    {
        if (this.session != null)
        {
            PixelRegion visible = this.visibleRegion();
            if (visible.width() != this.w || visible.height() != this.h) this.setSize(visible.width(), visible.height());
        }
    }

    @Override
    protected boolean shouldDrawCanvas(UIContext context)
    {
        return this.session != null;
    }

    @Override
    protected boolean isMouseButtonAllowed(int mouseButton)
    {
        return super.isMouseButtonAllowed(mouseButton) || mouseButton == 1;
    }

    @Override
    protected void startDragging(UIContext context)
    {
        super.startDragging(context);
        if (this.brush.tool == TextureBrush.Tool.MOVE && this.session == null) this.mouse = 2;
        this.session.playing = false;
        this.gesture.begin(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        this.gesture.update(context);
        this.finishStroke();
        return super.subMouseReleased(context);
    }

    @Override
    public void render(UIContext context)
    {
        if (this.session != null && this.session.playing && this.session.project.animated.get())
        {
            int[] times = this.session.project.frameTimes.get();
            long now = System.currentTimeMillis();
            int duration = times.length == 0 ? 100 : times[Math.floorMod(this.session.frame, times.length)] * 50;
            if (now - this.frameStartedAt >= duration)
            {
                this.session.frame = Math.floorMod(this.session.frame + 1, this.session.project.frameOrder.get().length);
                this.frameStartedAt = now;
            }
        }
        if (this.dragging && this.mouse != 2) this.gesture.update(context);
        this.syncSize();
        super.render(context);
    }

    @Override
    protected void renderCanvasFrame(UIContext context)
    {
        Texture texture = this.getRenderTexture(context);
        Area area = this.calculate(-this.w / 2, -this.h / 2, -this.w / 2 + this.w, -this.h / 2 + this.h);
        PixelRegion visible = this.visibleRegion();
        if (this.brush.onion && this.session.project.animated.get())
        {
            int[] order = this.session.project.frameOrder.get();
            int columns = texture.width / visible.width();
            for (int offset : new int[] {-1, 1})
            {
                int frame = this.session.frame + offset;
                if (frame >= 0 && frame < order.length)
                {
                    int index = order[frame];
                    int x = index % columns * visible.width();
                    int y = index / columns * visible.height();
                    context.batcher.texturedBox(texture, offset < 0 ? 0x4060a0ff : 0x40ff9060, area.x, area.y, area.w, area.h,
                        x, y, x + visible.width(), y + visible.height(), texture.width, texture.height);
                }
            }
        }
        context.batcher.texturedBox(texture, Colors.WHITE, area.x, area.y, area.w, area.h,
            visible.x(), visible.y(), visible.x() + visible.width(), visible.y() + visible.height(), texture.width, texture.height);
        this.renderReference(context, area);

        if (this.brush.grid && this.scaleX.getZoom() >= 6D)
        {
            for (int x = 0; x <= this.w; x++)
            {
                int screen = this.toX(x - this.w / 2);
                if (screen >= this.area.x && screen <= this.area.ex()) context.batcher.box(screen, area.y, screen + 1, area.ey(), 0x44808080);
            }
            for (int y = 0; y <= this.h; y++)
            {
                int screen = this.toY(y - this.h / 2);
                if (screen >= this.area.y && screen <= this.area.ey()) context.batcher.box(area.x, screen, area.ex(), screen + 1, 0x44808080);
            }
        }
        if (this.session.selection != null)
        {
            PixelRegion region = this.session.selection;
            Area selected = this.calculate(region.x() - visible.x() - this.w / 2, region.y() - visible.y() - this.h / 2,
                region.x() + region.width() - visible.x() - this.w / 2, region.y() + region.height() - visible.y() - this.h / 2);
            context.batcher.outline(selected.x, selected.y, selected.ex(), selected.ey(), Colors.WHITE);
        }
    }

    /** The image to draw after, over the frame that is shown, which it is stretched to. */
    private void renderReference(UIContext context, Area area)
    {
        if (this.brush.reference == null || !this.brush.referenceVisible)
        {
            return;
        }

        Texture reference = BBSModClient.getTextures().getTexture(this.brush.reference);

        if (reference != null)
        {
            int alpha = Math.round(Math.max(0F, Math.min(1F, this.brush.referenceOpacity)) * 255F);

            context.batcher.fullTexturedBox(reference, alpha << 24 | 0xffffff, area.x, area.y, area.w, area.h);
        }
    }

    @Override
    protected void renderForeground(UIContext context)
    {
        if (this.session != null && this.area.isInside(context))
        {
            this.hovered = this.documentPixel(context.mouseX, context.mouseY);
        }

        if (this.session != null && this.area.isInside(context)
            && (this.brush.tool == TextureBrush.Tool.BRUSH || this.brush.tool == TextureBrush.Tool.ERASER
                || this.brush.tool == TextureBrush.Tool.SHADE || this.brush.tool == TextureBrush.Tool.NOISE))
        {
            Vector2i pixel = super.getHoverPixel(context.mouseX, context.mouseY);
            int left = (this.brush.size - 1) / 2;
            Area cursor = this.calculate(pixel.x - left - this.w / 2, pixel.y - left - this.h / 2,
                pixel.x - left + this.brush.size - this.w / 2, pixel.y - left + this.brush.size - this.h / 2);
            context.batcher.outline(cursor.x, cursor.y, cursor.ex(), cursor.ey(), Colors.WHITE);
        }
    }

    protected Texture getRenderTexture(UIContext context)
    {
        this.session.pixels();
        return this.session.surface.texture();
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        this.area.render(context.batcher, 0x10000000);
    }

    @Override
    protected void renderCheckboard(UIContext context, Area area)
    {
        int level = Math.round(this.background.get() * 255F);
        context.batcher.iconArea(Icons.CHECKBOARD, 0xff000000 | level << 16 | level << 8 | level, area.x, area.y, area.w, area.h);
    }
}
