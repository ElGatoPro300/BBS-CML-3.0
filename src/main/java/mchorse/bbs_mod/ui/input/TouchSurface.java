package mchorse.bbs_mod.ui.input;

/** What is under a finger, which decides what dragging it does. */
public enum TouchSurface
{
    /** Nothing that takes a click. */
    EMPTY,
    /** Something that is dragged itself. */
    CONTROL,
    /** Something in a surface that scrolls, or the surface itself. */
    SCROLL,
    /** Something that is dragged sideways in a surface that scrolls up and down, such as a slider in a panel. */
    SCROLL_VERTICAL
}
