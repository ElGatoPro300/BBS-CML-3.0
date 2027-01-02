package mchorse.bbs_mod.ui.framework.input;

/** A drawing pen, which GLFW only tells as a mouse: nothing is known of how hard it is pressed before 26.3. */
public final class PenInput
{
    /** @return whether a pen was ever used since the game was opened */
    public boolean isSeen()
    {
        return false;
    }

    /** @return whether what is being drawn is drawn with the pen */
    public boolean isDrawing()
    {
        return false;
    }

    public boolean isErasing()
    {
        return false;
    }

    /** @return from 0 to 1, always 1 with a mouse */
    public float getPressure()
    {
        return 1F;
    }
}
