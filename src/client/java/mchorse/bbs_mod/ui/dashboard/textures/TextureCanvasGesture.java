package mchorse.bbs_mod.ui.dashboard.textures;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.textures.PixelOperations;
import mchorse.bbs_mod.textures.PixelRegion;
import mchorse.bbs_mod.textures.TextureBrush;
import mchorse.bbs_mod.textures.TexturePixelActions;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.input.PenInput;

import org.joml.Vector2i;

/** A gesture captures its tool and colors so switching controls cannot change an active stroke. */
public final class TextureCanvasGesture
{
    private final UIPixelsEditor editor;
    private Vector2i start;
    private Vector2i last;
    private int color;
    private int secondary;
    private boolean erase;
    private int[] original;
    private PixelRegion region;
    private TextureBrush.Tool tool;
    private float pressure;

    public TextureCanvasGesture(UIPixelsEditor editor)
    {
        this.editor = editor;
    }

    public void begin(UIContext context)
    {
        TextureEditSession session = this.editor.session();

        if (session == null || this.editor.mouse == 2)
        {
            return;
        }

        this.start = this.editor.documentPixel(context.mouseX, context.mouseY);
        this.last = this.start;
        this.tool = this.editor.brush().tool;

        PenInput pen = BBSModClient.getPen();

        if (pen.isErasing() && this.tool != TextureBrush.Tool.SELECT && this.tool != TextureBrush.Tool.MOVE)
        {
            this.tool = TextureBrush.Tool.ERASER;
        }

        this.region = session.selection == null ? this.editor.visibleRegion() : session.selection;
        this.color = this.editor.primaryColor();
        this.secondary = this.editor.secondaryColor();
        this.erase = this.tool == TextureBrush.Tool.ERASER || this.editor.mouse == 1;

        if (!this.editor.visibleRegion().contains(this.start.x, this.start.y))
        {
            this.start = null;
            return;
        }

        if (this.tool == TextureBrush.Tool.PICK)
        {
            this.editor.pickColor(this.start);
            this.start = null;
        }
        else if (this.tool == TextureBrush.Tool.FILL)
        {
            this.editor.fillAt(this.start, this.color, Window.isShiftPressed());
            this.start = null;
        }
        else if (this.tool == TextureBrush.Tool.SELECT)
        {
            session.selection = new PixelRegion(this.start.x, this.start.y, 1, 1);
        }
        else if (!session.project.layer().locked.get() && session.project.layer().visible.get())
        {
            session.history.begin();

            if (!this.freehand())
            {
                this.original = session.project.layer().pixels.get().clone();
            }
            else
            {
                this.editor.brush().beginStroke(session.project, this.tool);
            }

            /* A pen tells its pressure right after it goes down, so its first point waits for the next update */
            if (!pen.isDrawing())
            {
                this.update(context);
            }
        }
        else
        {
            this.start = null;
        }
    }

    public void update(UIContext context)
    {
        if (this.start == null)
        {
            return;
        }

        TextureEditSession session = this.editor.session();
        TextureProject project = session.project;
        Vector2i pixel = this.editor.documentPixel(context.mouseX, context.mouseY);
        PixelRegion visible = this.editor.visibleRegion();
        pixel.x = Math.max(visible.x(), Math.min(visible.x() + visible.width() - 1, pixel.x));
        pixel.y = Math.max(visible.y(), Math.min(visible.y() + visible.height() - 1, pixel.y));

        if (this.tool == TextureBrush.Tool.SELECT)
        {
            session.selection = PixelRegion.between(this.start.x, this.start.y, pixel.x, pixel.y, project.width.get(), project.height.get());
        }
        else if (this.freehand())
        {
            if (this.last.equals(pixel) && this.last != this.start)
            {
                return;
            }

            boolean first = this.last == this.start;
            float pressure = BBSModClient.getPen().getPressure();

            TexturePixelActions.stroke(project, this.editor.brush(), this.region, this.last.x, this.last.y, pixel.x, pixel.y,
                this.color, this.erase, first, first ? pressure : this.pressure, pressure);
            this.pressure = pressure;

            int margin = this.editor.brush().size;
            PixelRegion dirty = PixelRegion.between(Math.min(this.last.x, pixel.x) - margin, Math.min(this.last.y, pixel.y) - margin,
                Math.max(this.last.x, pixel.x) + margin, Math.max(this.last.y, pixel.y) + margin, project.width.get(), project.height.get());

            if (this.editor.brush().mirrorX || this.editor.brush().mirrorY)
            {
                session.invalidate();
            }
            else
            {
                session.surface.invalidate(dirty);
            }
        }
        else
        {
            System.arraycopy(this.original, 0, project.layer().pixels.get(), 0, this.original.length);

            if (this.tool == TextureBrush.Tool.MOVE)
            {
                int[] moved = PixelOperations.crop(this.original, project.width.get(), this.region);
                this.editor.clearPixels(this.region);
                TexturePixelActions.paste(project, moved, this.region.width(), this.region.height(),
                    this.region.x() + pixel.x - this.start.x, this.region.y() + pixel.y - this.start.y, visible);
            }
            else if (this.tool == TextureBrush.Tool.LINE)
            {
                TexturePixelActions.line(project, this.editor.brush(), this.region, this.start.x, this.start.y, pixel.x, pixel.y, this.color, false);
            }
            else
            {
                PixelRegion bounds = PixelRegion.between(this.start.x, this.start.y, pixel.x, pixel.y, project.width.get(), project.height.get());
                TexturePixelActions.shape(project, this.editor.brush(), this.region, bounds, this.color, this.secondary);
            }

            session.invalidate();
        }

        this.last = pixel;
    }

    /** Whether the tool paints along the path of the mouse, instead of drawing one thing between where it went down and where it is. */
    private boolean freehand()
    {
        return this.tool == TextureBrush.Tool.BRUSH || this.tool == TextureBrush.Tool.ERASER
            || this.tool == TextureBrush.Tool.SHADE || this.tool == TextureBrush.Tool.NOISE;
    }

    public void finish()
    {
        TextureEditSession session = this.editor.session();

        this.editor.brush().endStroke();

        if (session != null)
        {
            session.history.commit();
        }

        this.start = null;
        this.last = null;
        this.original = null;
    }
}
