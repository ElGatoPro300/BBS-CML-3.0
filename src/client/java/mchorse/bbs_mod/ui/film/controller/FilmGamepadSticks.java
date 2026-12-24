package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/**
 * Sticks and triggers of a real gamepad while an actor is controlled, written all at once to the
 * variables the mouse fills one pair at a time.
 *
 * <p>The gamepad takes over with its first use and keeps the values, zeros included, until the
 * mouse moves again.</p>
 */
public class FilmGamepadSticks
{
    /** First variable of the extra pairs, after both sticks and the triggers. */
    private static final int EXTRA_OFFSET = 6;
    private static final int EXTRA_COUNT = 4;
    private static final int GUIDE_GAP = 20;

    /** Left stick, right stick and triggers, in the order of the variables. */
    private final float[] values = new float[EXTRA_OFFSET];
    private boolean used;

    public void set(float leftX, float leftY, float rightX, float rightY, float leftTrigger, float rightTrigger)
    {
        this.values[0] = leftX;
        this.values[1] = leftY;
        this.values[2] = rightX;
        this.values[3] = rightY;
        this.values[4] = leftTrigger;
        this.values[5] = rightTrigger;

        for (float value : this.values)
        {
            this.used = this.used || value != 0F;
        }
    }

    /** Leaves everything at rest, for when the gamepad is gone. */
    public void rest()
    {
        this.set(0F, 0F, 0F, 0F, 0F, 0F);
    }

    /** Gives the variables back to the mouse. */
    public void yield()
    {
        this.rest();
        this.used = false;
    }

    public boolean isUsed()
    {
        return this.used;
    }

    /** @param extra whether the sticks go to the extra pairs instead of their own */
    public void write(float[] variables, boolean extra)
    {
        if (extra)
        {
            System.arraycopy(this.values, 0, variables, EXTRA_OFFSET, EXTRA_COUNT);
        }
        else
        {
            System.arraycopy(this.values, 0, variables, 0, this.values.length);
        }
    }

    /** @return the groups of keyframes the gamepad fills */
    public static List<String> getGroups(boolean extra)
    {
        return extra
            ? List.of(ReplayKeyframes.GROUP_EXTRA1, ReplayKeyframes.GROUP_EXTRA2)
            : List.of(ReplayKeyframes.GROUP_LEFT_STICK, ReplayKeyframes.GROUP_RIGHT_STICK, ReplayKeyframes.GROUP_TRIGGERS);
    }

    public void renderGuides(UIContext context, Area area, boolean extra, int color)
    {
        int size = (int) Math.min(area.w * 0.3F, area.h * 0.5F);
        int y = area.y + (area.h - size) / 2;
        int left = area.mx() - GUIDE_GAP / 2 - size;
        int right = area.mx() + GUIDE_GAP / 2;

        this.renderStick(context, left, y, size, this.values[0], this.values[1], color);
        this.renderStick(context, right, y, size, this.values[2], this.values[3], color);

        if (!extra)
        {
            this.renderTrigger(context, left - 12, y, size, this.values[4], color);
            this.renderTrigger(context, right + size + 6, y, size, this.values[5], color);
        }
    }

    private void renderStick(UIContext context, int x, int y, int size, float stickX, float stickY, int color)
    {
        int px = x + (int) ((stickX + 1F) * size / 2F);
        int py = y + (int) ((stickY + 1F) * size / 2F);

        context.batcher.outline(x, y, x + size, y + size, color);
        context.batcher.box(px - 4, py - 4, px + 4, py + 4, color);
    }

    private void renderTrigger(UIContext context, int x, int y, int size, float value, int color)
    {
        context.batcher.box(x, y, x + 6, y + size, Colors.A25);
        context.batcher.box(x, y + size - (int) (size * value), x + 6, y + size, color);
    }
}
