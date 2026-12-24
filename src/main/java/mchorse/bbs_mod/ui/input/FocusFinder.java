package mchorse.bbs_mod.ui.input;

import java.util.List;

/**
 * Picks the control that a press of the directional pad goes to.
 */
public final class FocusFinder
{
    /** Being out of line weighs more than being far, so a row or a column is followed to its end. */
    private static final float MISALIGNED_WEIGHT = 3F;
    private static final float CENTER_WEIGHT = 0.1F;

    private FocusFinder()
    {}

    public record Box(int x, int y, int w, int h)
    {
        public float centerX()
        {
            return this.x + this.w / 2F;
        }

        public float centerY()
        {
            return this.y + this.h / 2F;
        }

        /** @return the closest coordinate that is inside */
        public int clampX(int px)
        {
            return Math.max(this.x, Math.min(this.x + this.w - 1, px));
        }

        public int clampY(int py)
        {
            return Math.max(this.y, Math.min(this.y + this.h - 1, py));
        }

        public boolean contains(float px, float py)
        {
            return px >= this.x && py >= this.y && px < this.x + this.w && py < this.y + this.h;
        }
    }

    /**
     * @param dx direction to go, only one of {@code dx} and {@code dy} isn't zero
     * @return index of the closest box that way, or -1
     */
    public static int find(Box from, List<Box> boxes, int dx, int dy)
    {
        int best = -1;
        float bestScore = Float.MAX_VALUE;

        for (int i = 0; i < boxes.size(); i++)
        {
            Box box = boxes.get(i);
            float ahead = (box.centerX() - from.centerX()) * dx + (box.centerY() - from.centerY()) * dy;

            if (ahead < 1F)
            {
                continue;
            }

            float gapX = getGap(from.x, from.w, box.x, box.w);
            float gapY = getGap(from.y, from.h, box.y, box.h);
            float along = dx != 0 ? gapX : gapY;
            float across = dx != 0 ? gapY : gapX;
            float offset = dx != 0 ? Math.abs(box.centerY() - from.centerY()) : Math.abs(box.centerX() - from.centerX());

            /* Boxes that overlap along the way are beside, not ahead */
            if (along == 0F && across > 0F)
            {
                continue;
            }

            float score = along + across * MISALIGNED_WEIGHT + (ahead + offset) * CENTER_WEIGHT;

            if (score < bestScore)
            {
                best = i;
                bestScore = score;
            }
        }

        return best;
    }

    /** @return the smallest box that has the point, or -1 */
    public static int findAt(List<Box> boxes, float x, float y)
    {
        int best = -1;

        for (int i = 0; i < boxes.size(); i++)
        {
            Box box = boxes.get(i);

            if (box.contains(x, y) && (best < 0 || box.w * box.h < boxes.get(best).w * boxes.get(best).h))
            {
                best = i;
            }
        }

        return best;
    }

    /** @return the box at the point or else the closest one that isn't farther than the reach, or -1 */
    public static int findNear(List<Box> boxes, int x, int y, int reach)
    {
        int best = findAt(boxes, x, y);

        if (best >= 0)
        {
            return best;
        }

        double bestDistance = reach;

        for (int i = 0; i < boxes.size(); i++)
        {
            Box box = boxes.get(i);
            double distance = Math.hypot(box.clampX(x) - x, box.clampY(y) - y);

            if (distance <= bestDistance)
            {
                best = i;
                bestDistance = distance;
            }
        }

        return best;
    }

    private static float getGap(int a, int sizeA, int b, int sizeB)
    {
        return Math.max(0, Math.max(b - (a + sizeA), a - (b + sizeB)));
    }
}
