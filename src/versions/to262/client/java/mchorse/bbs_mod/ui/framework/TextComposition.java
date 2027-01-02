package mchorse.bbs_mod.ui.framework;

/** The text that the input method of the system is composing. Before 26.3 the system shows it by itself, so there is nothing to do here. */
public final class TextComposition
{
    TextComposition(UIContext context)
    {}

    void setTyping(boolean typing)
    {}

    /**
     * Called by the focused field while it renders.
     *
     * @param x left of the caret, in the coordinates the field renders with; same for the top of its text
     */
    public void place(int x, int y)
    {}

    void render(int width)
    {}
}
