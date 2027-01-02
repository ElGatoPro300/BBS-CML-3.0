package mchorse.bbs_mod.ui.input;

/**
 * Something a finger did.
 *
 * @param id tells the fingers apart while they touch
 * @param x in pixels of the window, same for {@code y}
 */
public record TouchEvent(int id, Phase phase, int x, int y)
{
    public enum Phase
    {
        DOWN, MOVE, UP, CANCEL
    }
}
