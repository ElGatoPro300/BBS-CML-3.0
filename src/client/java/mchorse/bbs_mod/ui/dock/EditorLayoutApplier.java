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
        if (root == null || parent == null || panels == null || panels.isEmpty())
        {
            return;
        }

        Map<String, float[]> cells = new HashMap<>();

        root.computeBounds(0F, 0F, 1F, 1F, cells);
        applyCells(parent, panels, cells, topInsetPxByPanel);
    }

    /**
     * Apply precomputed normalized cells ({@code x,y,w,h} in 0..1) to widgets.
     */
    public static void applyCells(UIElement parent, Map<String, ? extends UIElement> panels,
        Map<String, float[]> cells, Map<String, Integer> topInsetPxByPanel)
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

            panel.relative(parent).x(cell[0]).y(cell[1], top).w(cell[2]).h(cell[3], -top);
        }
    }
}
