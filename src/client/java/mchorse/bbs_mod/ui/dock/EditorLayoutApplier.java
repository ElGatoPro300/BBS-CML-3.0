package mchorse.bbs_mod.ui.dock;

import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.HashMap;
import java.util.Map;

/**
 * Client adapter: mounts a domain {@link EditorLayoutNode} tree onto widget flex.
 *
 * <p><b>Domain:</b> {@link EditorLayoutNode} in {@code src/main} owns splitter/panel/stack
 * structure, ratios, serialization, and {@link EditorLayoutNode#computeBounds}.</p>
 *
 * <p><b>Adapter:</b> this class only applies normalized cells (0..1) to
 * {@link UIElement} flex under a parent. Wave 7 chrome (splitter handles, stack tabs,
 * drop zones) lives in {@link FilmDockLayout}; editors implement {@link DockLayoutHost}.</p>
 */
public final class EditorLayoutApplier
{
    private EditorLayoutApplier()
    {}

    /**
     * Compute bounds from {@code root} and apply them to matching widgets under {@code parent}.
     */
    public static void apply(EditorLayoutNode root, UIElement parent, Map<String, ? extends UIElement> panels)
    {
        apply(root, parent, panels, null);
    }

    /**
     * Same as {@link #apply(EditorLayoutNode, UIElement, Map)} with optional top pixel
     * insets (e.g. stack tab strip). Height is reduced by the same inset.
     *
     * @param topInsetPxByPanel panel id → top inset in pixels; may be null or empty
     */
    public static void apply(EditorLayoutNode root, UIElement parent, Map<String, ? extends UIElement> panels,
        Map<String, Integer> topInsetPxByPanel)
    {
        apply(root, parent, panels, topInsetPxByPanel, 0);
    }

    /** Optional spacing at internal cell edges; outer workspace edges stay flush. */
    public static void apply(EditorLayoutNode root, UIElement parent, Map<String, ? extends UIElement> panels,
        Map<String, Integer> topInsetPxByPanel, int halfGap)
    {
        if (root == null || parent == null || panels == null || panels.isEmpty())
        {
            return;
        }

        Map<String, float[]> cells = new HashMap<>();

        root.computeBounds(0F, 0F, 1F, 1F, cells);
        applyCells(parent, panels, cells, topInsetPxByPanel, halfGap);
    }

    /**
     * Apply precomputed normalized cells ({@code x,y,w,h} in 0..1) to widgets.
     */
    public static void applyCells(UIElement parent, Map<String, ? extends UIElement> panels,
        Map<String, float[]> cells, Map<String, Integer> topInsetPxByPanel)
    {
        applyCells(parent, panels, cells, topInsetPxByPanel, 0);
    }

    private static void applyCells(UIElement parent, Map<String, ? extends UIElement> panels,
        Map<String, float[]> cells, Map<String, Integer> topInsetPxByPanel, int halfGap)
    {
        if (parent == null || panels == null || cells == null)
        {
            return;
        }

        for (Map.Entry<String, float[]> entry : cells.entrySet())
        {
            UIElement panel = panels.get(entry.getKey());
            float[] cell = entry.getValue();

            if (panel == null || cell == null || cell.length < 4)
            {
                continue;
            }

            int top = 0;

            if (topInsetPxByPanel != null)
            {
                Integer inset = topInsetPxByPanel.get(entry.getKey());

                if (inset != null)
                {
                    top = inset;
                }
            }

            applyCell(panel, parent, cell, top, halfGap);
        }
    }

    public static void applyCell(UIElement panel, UIElement parent, float[] cell, int top, int halfGap)
    {
        int left = cell[0] > 0.0001F ? halfGap : 0;
        int right = cell[0] + cell[2] < 0.9999F ? halfGap : 0;
        int upper = cell[1] > 0.0001F ? halfGap : 0;
        int lower = cell[1] + cell[3] < 0.9999F ? halfGap : 0;

        panel.relative(parent).x(cell[0], left).y(cell[1], upper + top)
            .w(cell[2], -left - right).h(cell[3], -upper - lower - top);
    }
}
