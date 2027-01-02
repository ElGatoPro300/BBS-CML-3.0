package mchorse.bbs_mod.ui.framework;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.windows.DetachedPanelMenu;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.PreeditEvent;

/**
 * Text that is still being composed, as in Chinese, Japanese or Korean.
 *
 * <p>The game tells the system that it draws that text on its own, so nobody else does it. It is drawn
 * over the caret of the focused field, and the system is told where that is to put its list of
 * candidates there.</p>
 */
public final class TextComposition
{
    private static final int PADDING = 2;

    private final UIContext context;
    /** What is being composed, or {@code null}. */
    private PreeditEvent text;
    private int caretX;
    private int caretY;
    /** Whether the focused field told where its caret is in this frame. */
    private boolean placed;

    TextComposition(UIContext context)
    {
        this.context = context;
    }

    public void set(PreeditEvent text)
    {
        this.text = this.context.isFocused() ? text : null;
    }

    /** Only while there is something to type in, as otherwise the system would compose the shortcuts. */
    void setTyping(boolean typing)
    {
        this.text = null;

        if (this.context.menu instanceof DetachedPanelMenu detached)
        {
            detached.getWindow().getSurface().setTextInput(typing);
        }
        else
        {
            /* Since 26.3 the SDL window only delivers typed text while text input is started. */
            Minecraft.getInstance().textInputManager().onTextInputFocusChange(this.context, typing);
        }
    }

    /**
     * Called by the focused field while it renders.
     *
     * @param x left of the caret, in the coordinates the field renders with; same for the top of its text
     */
    public void place(int x, int y)
    {
        this.caretX = this.context.globalX(x);
        this.caretY = this.context.globalY(y);
        this.placed = true;
    }

    void render(int width)
    {
        if (!this.placed)
        {
            return;
        }

        this.placed = false;

        FontRenderer font = this.context.batcher.getFont();
        int w = this.text == null ? 0 : font.getWidth(this.text.fullText());
        int x = Math.max(PADDING, Math.min(this.caretX, width - w - PADDING));

        this.setArea(x, this.caretY, x + Math.max(1, w), this.caretY + font.getHeight());

        if (this.text != null)
        {
            this.renderText(font, x, this.caretY, w);
        }
    }

    private void renderText(FontRenderer font, int x, int y, int w)
    {
        int bottom = y + font.getHeight() + PADDING;
        int accent = BBSSettings.primaryColor(Colors.A100);
        int blockX = x;

        this.context.batcher.box(x - PADDING, y - PADDING, x + w + PADDING, bottom + 1, Colors.A100);
        this.context.batcher.textShadow(this.text.fullText(), x, y);

        for (int i = 0; i < this.text.blocks().size(); i++)
        {
            int blockW = font.getWidth(this.text.blocks().get(i));
            boolean focused = i == this.text.focusedBlock();

            /* The part that the list of candidates changes stands out from the rest */
            this.context.batcher.box(blockX, bottom - (focused ? 1 : 0), blockX + blockW, bottom + 1, focused ? accent : Colors.WHITE);
            blockX += blockW;
        }

        int caret = x + font.getWidth(this.text.fullText().substring(0, this.text.caretPosition()));

        this.context.batcher.box(caret, y - 1, caret + 1, bottom - 1, Colors.WHITE);
    }

    private void setArea(int x1, int y1, int x2, int y2)
    {
        if (this.context.menu instanceof DetachedPanelMenu detached)
        {
            detached.getWindow().setTextInputArea(x1, y1, x2, y2);
        }
        else
        {
            Minecraft.getInstance().textInputManager().setTextInputArea(x1, y1, x2, y2);
        }
    }
}
