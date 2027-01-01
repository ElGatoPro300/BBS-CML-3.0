package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import java.util.ArrayList;
import java.util.List;

/**
 * The look of a model debug overlay, edited through the debug toggle's context menu.
 */
public class ValueModelDebug extends ValueGroup
{
    public final ValueBoolean enabled = new ValueBoolean("enabled", false);
    public final ValueBoolean xray = new ValueBoolean("xray", true);
    public final ValueBoolean dashed = new ValueBoolean("dashed", false);
    public final ValueFloat opacity;
    /** The dark border of the marks, or {@code null} when they are solids. */
    public final ValueBoolean outline;

    public final ValueDebugElement lines;
    public final ValueDebugElement joints;

    private final List<ValueDebugElement> elements = new ArrayList<>();
    /** The sizes are the ones on the screen, in pixels, and not a part of the model. */
    private final boolean pixels;

    protected ValueModelDebug(String id, boolean pixels, boolean linesVisible, int linesColor, float linesSize, boolean jointsVisible, int jointsColor, float jointsSize)
    {
        super(id);

        this.pixels = pixels;
        this.opacity = pixels ? new ValueFloat("alpha", 0.9F, 0.05F, 1F) : new ValueFloat("opacity", 0.5F, 0.05F, 1F);

        this.outline = pixels ? new ValueBoolean("outline", false) : null;

        this.add(this.enabled);
        this.add(this.xray);
        this.add(this.dashed);
        this.add(this.opacity);

        if (this.outline != null)
        {
            this.add(this.outline);
        }

        this.lines = this.line("lines", linesVisible, linesColor, linesSize, 0F, pixels ? 6F : 0.2F);
        this.joints = this.element("joints", jointsVisible, jointsColor, jointsSize, ValueDebugElement.SHAPE_SPHERE);
    }

    protected ValueDebugElement line(String id, boolean visible, int color, float size, float min, float max)
    {
        return this.register(new ValueDebugElement(id, visible, color, size, min, max, -1, this.pixels));
    }

    protected ValueDebugElement element(String id, int color, float size, int shape)
    {
        return this.element(id, true, color, size, shape);
    }

    protected ValueDebugElement element(String id, boolean visible, int color, float size, int shape)
    {
        return this.register(new ValueDebugElement(id, visible, color, size, this.pixels ? 1F : 0.01F, this.pixels ? 16F : 0.5F, shape, this.pixels));
    }

    private ValueDebugElement register(ValueDebugElement element)
    {
        this.add(element);
        this.elements.add(element);

        return element;
    }

    public List<ValueDebugElement> getElements()
    {
        return this.elements;
    }
}
