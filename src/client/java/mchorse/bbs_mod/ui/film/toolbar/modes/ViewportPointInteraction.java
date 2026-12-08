package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector3d;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Asks for a point of the world, clicked in the viewport, whose edges pulse meanwhile. */
public class ViewportPointInteraction implements TimelineInteraction
{
    private static final int EDGE = 48;

    private final IKey hint;
    private final Supplier<Area> viewport;
    private final Function<UIContext, Vector3d> trace;
    private final Consumer<Vector3d> action;

    /** @param trace the point of the world under the pointer, or null when there is only sky */
    public ViewportPointInteraction(IKey hint, Supplier<Area> viewport, Function<UIContext, Vector3d> trace, Consumer<Vector3d> action)
    {
        this.hint = hint;
        this.viewport = viewport;
        this.trace = trace;
        this.action = action;
    }

    @Override
    public IKey getHint()
    {
        return this.hint;
    }

    @Override
    public void renderPreview(UIContext context)
    {
        Area area = this.viewport.get();
        int primary = BBSSettings.primaryColor.get();
        int edge = Colors.setA(primary, ModifierTrackPickVisuals.pulseAlpha(0.1F, 1F));
        int clear = Colors.setA(primary, 0F);

        context.batcher.gradientVBox(area.x, area.y, area.ex(), area.y + EDGE, edge, clear);
        context.batcher.gradientVBox(area.x, area.ey() - EDGE, area.ex(), area.ey(), clear, edge);
        context.batcher.gradientHBox(area.x, area.y, area.x + EDGE, area.ey(), edge, clear);
        context.batcher.gradientHBox(area.ex() - EDGE, area.y, area.ex(), area.ey(), clear, edge);
    }

    @Override
    public boolean confirm(UIContext context)
    {
        Vector3d point = this.trace.apply(context);

        if (point == null)
        {
            return false;
        }

        this.action.accept(point);

        return true;
    }
}
