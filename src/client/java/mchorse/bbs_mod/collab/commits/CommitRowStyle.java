package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Shared row wash, left accent bar, and resting/lit text colour styling for commit rows and section headers.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
final class CommitRowStyle
{
    public static final int STRIPE = 2;

    private static final float HEADER_NEAR = 0.2F;
    private static final float HEADER_FAR = 0.04F;
    private static final float HOVER_NEAR = 0.22F;
    private static final float HOVER_FAR = 0.03F;
    private static final float PICK_NEAR = 0.5F;
    private static final float PICK_HOVER_NEAR = 0.62F;
    private static final float PICK_FAR = 0.08F;
    private static final float CARRIED_NEAR = 0.3F;
    private static final float CARRIED_FAR = 0.05F;
    private static final float REST_TEXT = 0.85F;

    static int textColor(boolean lit)
    {
        return lit ? Colors.WHITE : Colors.setA(Colors.WHITE, REST_TEXT);
    }

    static int textColor(boolean lit, int color)
    {
        return lit ? Colors.A100 | color : Colors.mulA(Colors.A100 | color, REST_TEXT);
    }

    static void row(Batcher2D batcher, int x, int y, int w, int h, int color, boolean header, boolean hover, boolean picked)
    {
        if (header)
        {
            wash(batcher, x, y, w, h, tint(color), HEADER_NEAR, HEADER_FAR);
        }

        if (picked)
        {
            wash(batcher, x, y, w, h, accent(), hover ? PICK_HOVER_NEAR : PICK_NEAR, PICK_FAR);
        }
        else if (hover)
        {
            wash(batcher, x, y, w, h, tint(color), HOVER_NEAR, HOVER_FAR);
        }

        int bar = color != 0 ? color : (picked ? accent() : 0);

        if (bar != 0)
        {
            bar(batcher, x, y, h, bar);
        }
    }

    static void carried(Batcher2D batcher, int x, int y, int w, int h)
    {
        wash(batcher, x, y, w, h, accent(), CARRIED_NEAR, CARRIED_FAR);
    }

    private static void bar(Batcher2D batcher, int x, int y, int h, int color)
    {
        batcher.box(x, y, x + STRIPE, y + h, Colors.A100 | color);
    }

    private static void wash(Batcher2D batcher, int x, int y, int w, int h, int color, float near, float far)
    {
        batcher.gradientHBox(x, y, x + w, y + h, Colors.setA(color, near), Colors.setA(color, far));
    }

    private static int tint(int color)
    {
        return color == 0 ? accent() : color;
    }

    private static int accent()
    {
        return BBSSettings.primaryColor.get() & Colors.RGB;
    }

    private CommitRowStyle()
    {}
}
