package mchorse.bbs_mod.ui.framework.input;

/**
 * An element with places of its own for the directional pad of a gamepad to go to, such as the rows
 * of a list. Buttons and text fields don't need it.
 */
public interface IGamepadTargets
{
    public void collectGamepadTargets(Sink sink);

    public interface Sink
    {
        /**
         * Coordinates are those of the area of the element.
         *
         * @param index tells the places of an element apart
         * @param reveal scrolls to the place when it is out of sight, {@code null} if it never is
         */
        public void accept(int index, int x, int y, int w, int h, Runnable reveal);
    }
}
