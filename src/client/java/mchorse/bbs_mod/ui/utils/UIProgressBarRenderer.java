package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.animation.UIAnimations;

/**
 * Shared progress / loading bar renderer with a seamless enter-and-exit
 * indeterminate wave loop (no reset jump) and a subtle sheen on determinate fills.
 */
public final class UIProgressBarRenderer
{
    public static final int DEFAULT_HEIGHT = 6;

    private static final int TRACK_BG = 0x5508101C;
    private static final int TRACK_BORDER = 0x33FFFFFF;
    private static final int FILL_START = 0xFF2B88F0;
    private static final int FILL_END = 0xFF66CCFF;
    private static final int SHEEN_PEAK = 0x66FFFFFF;
    private static final int SHEEN_EDGE = 0x00FFFFFF;

    private static final long INDETERMINATE_PERIOD_MS = 1400L;
    private static final long SHEEN_PERIOD_MS = 1800L;

    private UIProgressBarRenderer()
    {}

    public static void renderCentered(UIContext context, int centerX, int y, int width, float progress)
    {
        render(context, centerX - width / 2, y, width, DEFAULT_HEIGHT, progress);
    }

    public static void render(UIContext context, int x, int y, int width, float progress)
    {
        render(context, x, y, width, DEFAULT_HEIGHT, progress);
    }

    public static void render(UIContext context, int x, int y, int width, int height, float progress)
    {
        if (width <= 2 || height <= 0)
        {
            return;
        }

        /* Track background and subtle outline */
        context.batcher.box(x, y, x + width, y + height, TRACK_BG);
        context.batcher.outline(x, y, x + width, y + height, TRACK_BORDER);

        int innerX = x + 1;
        int innerY = y + 1;
        int innerW = Math.max(0, width - 2);
        int innerH = Math.max(1, height - 2);

        if (innerW <= 0)
        {
            return;
        }

        if (progress >= 0F)
        {
            renderDeterminate(context, innerX, innerY, innerW, innerH, Math.min(1F, progress));
        }
        else
        {
            renderIndeterminate(context, innerX, innerY, innerW, innerH);
        }
    }

    private static void renderDeterminate(UIContext context, int x, int y, int width, int height, float progress)
    {
        float fillW = width * progress;

        if (fillW < 0.5F)
        {
            return;
        }

        float fillEnd = x + fillW;

        context.batcher.gradientHBox(x, y, fillEnd, y + height, FILL_START, FILL_END);

        /* Subtle gliding sheen while in progress (stops at 100%) */
        if (progress < 0.999F && UIAnimations.isEnabled() && fillW > 12F)
        {
            float sheenW = Math.min(44F, width * 0.25F);
            float phase = (System.currentTimeMillis() % SHEEN_PERIOD_MS) / (float) SHEEN_PERIOD_MS;
            float center = x - sheenW + (fillW + sheenW * 2F) * phase;
            float left = Math.max(x, center - sheenW * 0.5F);
            float right = Math.min(fillEnd, center + sheenW * 0.5F);

            if (right - left > 1F)
            {
                float mid = Math.max(left, Math.min(right, center));

                if (mid > left)
                {
                    context.batcher.gradientHBox(left, y, mid, y + height, SHEEN_EDGE, SHEEN_PEAK);
                }

                if (right > mid)
                {
                    context.batcher.gradientHBox(mid, y, right, y + height, SHEEN_PEAK, SHEEN_EDGE);
                }
            }
        }
    }

    private static void renderIndeterminate(UIContext context, int x, int y, int width, int height)
    {
        if (!UIAnimations.isEnabled())
        {
            float staticW = width * 0.35F;
            float left = x + (width - staticW) * 0.5F;

            context.batcher.gradientHBox(left, y, left + staticW, y + height, FILL_START, FILL_END);

            return;
        }

        /*
         * Seamless enter-and-exit wave:
         * The glowing pill enters completely from off the left edge and exits
         * completely past the right edge with an ease-in-out curve and dynamic
         * mid-track expansion, so phase 0 and phase 1 are both empty (zero cut).
         */
        float raw = (System.currentTimeMillis() % INDETERMINATE_PERIOD_MS) / (float) INDETERMINATE_PERIOD_MS;
        float eased = raw < 0.5F
            ? 2F * raw * raw
            : 1F - (float) Math.pow(-2F * raw + 2F, 2D) * 0.5F;

        float baseW = Math.max(24F, width * 0.28F);
        float swell = (float) Math.sin(raw * Math.PI) * (width * 0.14F);
        float pillW = baseW + swell;

        float travelStart = x - pillW;
        float travelEnd = x + width;
        float pillLeft = travelStart + (travelEnd - travelStart) * eased;
        float pillRight = pillLeft + pillW;

        float visLeft = Math.max(x, pillLeft);
        float visRight = Math.min(x + width, pillRight);

        if (visRight - visLeft < 1F)
        {
            return;
        }

        float coreCenter = pillLeft + pillW * 0.55F;
        float clampedCenter = Math.max(visLeft, Math.min(visRight, coreCenter));
        int transparentFill = FILL_START & 0x00FFFFFF;

        if (clampedCenter > visLeft)
        {
            context.batcher.gradientHBox(visLeft, y, clampedCenter, y + height, transparentFill, FILL_END);
        }

        if (visRight > clampedCenter)
        {
            context.batcher.gradientHBox(clampedCenter, y, visRight, y + height, FILL_END, transparentFill);
        }
    }
}
