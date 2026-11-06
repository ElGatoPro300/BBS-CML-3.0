package mchorse.bbs_mod.ui.framework.elements.utils;

import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scale;
import mchorse.bbs_mod.utils.colors.Colors;

/** Fixed timeline bands shared by clips and film keyframes. */
public final class TimelineChrome
{
    public static final int HEADER_HEIGHT = 20;
    public static final int FOOTER_HEIGHT = 16;
    private static final int LABEL_GAP = 12;

    private TimelineChrome()
    {}

    public static void content(Area bounds, Area target)
    {
        int header = Math.min(HEADER_HEIGHT, bounds.h);
        int footer = Math.min(FOOTER_HEIGHT, bounds.h - header);

        target.set(bounds.x, bounds.y + header, bounds.w, Math.max(0, bounds.h - header - footer));
    }

    /** Smallest 1/2/5 multiple of the tick interval whose spacing fits the widest visible label. */
    private static int labelInterval(Batcher2D batcher, Scale scale, int interval, long end)
    {
        int needed = batcher.getFont().getWidth(TimeUtils.formatTime((int) end)) + LABEL_GAP;
        double zoom = Math.abs(scale.getZoom());
        long decade = 1L;
        long factor = 1L;
        int step = 0;

        while (interval * factor * zoom < needed && interval * factor < Integer.MAX_VALUE / 10L)
        {
            step = (step + 1) % 3;
            factor = decade * (step == 1 ? 2L : step == 2 ? 5L : 10L);

            if (step == 0)
            {
                decade *= 10L;
            }
        }

        return (int) (interval * factor);
    }

    public static void render(UIContext context, Area bounds, Area graph, Scale scale, int step)
    {
        Batcher2D batcher = context.batcher;
        int top = Math.min(bounds.ey(), bounds.y + HEADER_HEIGHT);
        int bottom = Math.max(top, bounds.ey() - FOOTER_HEIGHT);

        batcher.clip(bounds, context);
        batcher.box(bounds.x, bounds.y, bounds.ex(), top, 0xff10151e);
        batcher.box(bounds.x, bottom, bounds.ex(), bounds.ey(), 0xff10151e);
        batcher.box(bounds.x, top - 1, bounds.ex(), top, 0xff202731);
        batcher.box(bounds.x, bottom, bounds.ex(), bottom + 1, 0xff202731);
        batcher.clip(graph.x, bounds.y, graph.w, top - bounds.y, context);

        int interval = Math.max(1, step);
        long start = Math.max(0L, (long) Math.floor(scale.getMinValue() / interval) * interval);
        long end = Math.min(Integer.MAX_VALUE, (long) Math.ceil(scale.getMaxValue()));
        int labelInterval = labelInterval(batcher, scale, interval, end);

        for (long tick = start; tick <= end; tick += interval)
        {
            int x = (int) scale.to(tick);
            String label = TimeUtils.formatTime((int) tick);

            batcher.box(x, top - 4, x + 1, top, Colors.setA(Colors.WHITE, 0.5F));

            /* Labels sit on a fixed grid so the same ticks stay labelled while panning */
            if (tick % labelInterval == 0L)
            {
                batcher.textShadow(label, x + 4, bounds.y + 5, Colors.WHITE);
            }
        }

        batcher.unclip(context);
        batcher.unclip(context);
    }
}
