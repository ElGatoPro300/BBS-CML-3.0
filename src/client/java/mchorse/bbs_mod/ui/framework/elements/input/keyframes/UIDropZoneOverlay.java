package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.variables.VariableDropZones.Zone;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Draws where a dragged row of a timeline would land (a {@link Zone}) over the whole timeline, after every row: the outline of the group
 * it would go into, or a line between two rows that starts at the indent of its container, in the primary colour of the UI. Shared by
 * the timelines with folders (variables, modifiers).
 */
public final class UIDropZoneOverlay
{
    /** The indent of the rows inside a group (the dope sheet shifts them by this much). */
    public static final int INDENT = 10;

    private UIDropZoneOverlay()
    {
    }

    /**
     * @param extraDepth levels the whole timeline is shifted by (the rows of a nested body-part region)
     */
    public static void render(UIContext context, Area area, Zone zone, double trackHeight, int extraDepth)
    {
        if (zone == null)
        {
            return;
        }

        int color = BBSSettings.primaryColor(Colors.A100);

        context.batcher.clip(area.x, area.y, area.ex(), area.ey(), context);

        if (zone.into())
        {
            int height = (int) trackHeight;

            context.batcher.box(area.x, zone.lineY(), area.ex(), zone.lineY() + height, Colors.setA(color, 0.25F));
            context.batcher.outline(area.x, zone.lineY(), area.ex(), zone.lineY() + height, color, 1);
        }
        else
        {
            int x = area.x + (zone.depth() + extraDepth) * INDENT;
            int y = zone.lineY();

            context.batcher.box(x, y - 1, area.ex(), y + 1, color);
            context.batcher.box(x, y - 4, x + 3, y + 4, color);
        }

        context.batcher.unclip(context);
    }
}
