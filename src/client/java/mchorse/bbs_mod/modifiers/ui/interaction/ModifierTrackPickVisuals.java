package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.Collections;
import java.util.List;

/**
 * Visuals for Replay track-pick mode, matching BBS CML 2.2
 * {@code TimelineInteractionHints} / {@code TimelineToolbarSettings} pulse + hint card.
 */
public final class ModifierTrackPickVisuals
{
    /** One full sine cycle for track washes (2.2 {@code INTERACTION_TRACK_PULSE_PERIOD_MS}). */
    public static final long PULSE_PERIOD_MS = 1200L;
    public static final float ELIGIBLE_MIN_ALPHA = 0F;
    public static final float ELIGIBLE_MAX_ALPHA = 0.25F;
    public static final float HOVER_MIN_ALPHA = 0.1F;
    public static final float HOVER_MAX_ALPHA = 0.5F;

    private static final int HINT_MARGIN = 6;
    private static final int HINT_PAD_X = 4;
    private static final int HINT_PAD_Y = 4;
    private static final int HINT_BOTTOM_TRIM = 1;
    private static final int HINT_BG = Colors.A90 | 0x1A1A1E;

    private ModifierTrackPickVisuals()
    {
    }

    public static float pulseAlpha(float minAlpha, float maxAlpha)
    {
        float t = (System.currentTimeMillis() % PULSE_PERIOD_MS) / (float) PULSE_PERIOD_MS;
        float wave = 0.5F + 0.5F * (float) Math.sin(t * (float) (Math.PI * 2D));

        return MathUtils.clamp(minAlpha + wave * (maxAlpha - minAlpha), minAlpha, maxAlpha);
    }

    public static float eligibleTrackAlpha()
    {
        return pulseAlpha(ELIGIBLE_MIN_ALPHA, ELIGIBLE_MAX_ALPHA);
    }

    public static float hoveredTrackAlpha()
    {
        return pulseAlpha(HOVER_MIN_ALPHA, HOVER_MAX_ALPHA);
    }

    public static float trackAlpha(boolean hover)
    {
        return hover ? hoveredTrackAlpha() : eligibleTrackAlpha();
    }

    /**
     * 2.2-style hint card at the bottom-left of {@code bounds}.
     */
    public static void renderHint(UIContext context, Area bounds, IKey hint)
    {
        if (context == null || bounds == null || hint == null || bounds.w < 8 || bounds.h < 8)
        {
            return;
        }

        FontRenderer font = context.batcher.getFont();
        int maxTextW = Math.max(8, bounds.w - HINT_MARGIN * 2 - HINT_PAD_X * 2);
        List<String> lines = font.wrap(hint.get(), maxTextW);

        if (lines == null || lines.isEmpty())
        {
            lines = Collections.singletonList(hint.get());
        }

        int contentW = 0;

        for (String line : lines)
        {
            contentW = Math.max(contentW, font.getWidth(line));
        }

        int lineHeight = font.getRenderer().fontHeight;
        int textBlockH = lines.size() <= 1 ? lineHeight : lines.size() * lineHeight;
        int cardW = contentW + HINT_PAD_X * 2;
        int cardH = textBlockH + HINT_PAD_Y * 2 - HINT_BOTTOM_TRIM;
        int cardX = bounds.x + HINT_MARGIN;
        int cardY = bounds.ey() - cardH - HINT_MARGIN;
        int textX = cardX + HINT_PAD_X;
        int textY = cardY + HINT_PAD_Y;

        context.batcher.box(cardX, cardY, cardX + cardW, cardY + cardH, HINT_BG);

        int lineY = textY;

        for (String line : lines)
        {
            context.batcher.text(line, textX, lineY, Colors.WHITE, false);
            lineY += lineHeight;
        }
    }
}
