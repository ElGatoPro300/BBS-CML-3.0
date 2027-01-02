package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UIBaseTextbox;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.UIViewportStack;
import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadStyle;
import mchorse.bbs_mod.ui.input.KeyRepeat;
import mchorse.bbs_mod.ui.input.ScreenKeyboard;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Keyboard on the screen for the text field that has the focus. It isn't an element of the menu, as
 * clicking one would take the focus from the field: while it is open it gets all of the gamepad.
 */
final class GamepadKeyboard
{
    private static final int KEY = 20;
    private static final int GAP = 2;
    private static final int PADDING = 6;
    private static final int LEGEND = 18;
    private static final float STICK_THRESHOLD = 0.5F;

    /** What each button does, written with symbols so there is nothing to translate. */
    private static final GamepadButton[] LEGEND_BUTTONS = {GamepadButton.X, GamepadButton.Y, GamepadButton.LB, GamepadButton.RB, GamepadButton.MENU, GamepadButton.B};
    private static final String[] LEGEND_LABELS = {"⌫", "␣", "⇧", "?ñж", "↵", "✕"};

    private final ScreenKeyboard keyboard = new ScreenKeyboard();
    private final KeyRepeat stick = new KeyRepeat();
    private int stickX;
    private int stickY;
    private boolean open;

    boolean isOpen()
    {
        return this.open;
    }

    /** Opens it if the menu has a text field with the focus. */
    void open(UIBaseMenu menu)
    {
        if (this.hasField(menu))
        {
            this.open = true;
            this.keyboard.open(menu.context.activeElement instanceof UITrackpad);
            this.stickX = this.stickY = 0;
        }
    }

    void close()
    {
        this.open = false;
    }

    /** @param x shaped position of the stick that moves through the keys */
    void update(UIBaseMenu menu, float x, float y, long now)
    {
        if (!this.hasField(menu))
        {
            this.close();

            return;
        }

        int dx = Math.abs(x) >= Math.abs(y) && Math.abs(x) > STICK_THRESHOLD ? (int) Math.signum(x) : 0;
        int dy = dx == 0 && Math.abs(y) > STICK_THRESHOLD ? (int) Math.signum(y) : 0;

        if (dx != this.stickX || dy != this.stickY)
        {
            this.stickX = dx;
            this.stickY = dy;
            this.stick.start(now);
            this.keyboard.move(dx, dy);
        }
        else if ((dx != 0 || dy != 0) && this.stick.poll(now))
        {
            this.keyboard.move(dx, dy);
        }
    }

    /** @param repeated whether the button is being held, which most of them ignore */
    void press(UIBaseMenu menu, GamepadActionDispatcher dispatcher, GamepadButton button, boolean repeated)
    {
        switch (button)
        {
            case A -> menu.handleTextInput(this.keyboard.type());
            case Y -> menu.handleTextInput(' ');
            case X -> dispatcher.tap(menu, InputCodes.KEY_BACKSPACE);
            case LT -> dispatcher.tap(menu, InputCodes.KEY_LEFT);
            case RT -> dispatcher.tap(menu, InputCodes.KEY_RIGHT);
            case DPAD_UP -> this.keyboard.move(0, -1);
            case DPAD_DOWN -> this.keyboard.move(0, 1);
            case DPAD_LEFT -> this.keyboard.move(-1, 0);
            case DPAD_RIGHT -> this.keyboard.move(1, 0);
            default ->
            {
                if (!repeated)
                {
                    this.pressOnce(menu, dispatcher, button);
                }
            }
        }
    }

    private void pressOnce(UIBaseMenu menu, GamepadActionDispatcher dispatcher, GamepadButton button)
    {
        switch (button)
        {
            case LB, L3 -> this.keyboard.toggleShift();
            case RB, VIEW -> this.keyboard.nextPage();
            case MENU ->
            {
                dispatcher.tap(menu, InputCodes.KEY_ENTER);

                /* A line break in the middle of a longer text isn't the end of it */
                if (!(menu.context.activeElement instanceof UITextarea<?>))
                {
                    this.close();
                }
            }
            case B -> this.close();
            default ->
            {}
        }
    }

    void render(UIBaseMenu menu, GamepadStyle style)
    {
        Batcher2D batcher = menu.context.batcher;
        int w = ScreenKeyboard.COLUMNS * (KEY + GAP) - GAP + PADDING * 2;
        int h = ScreenKeyboard.ROWS * (KEY + GAP) - GAP + PADDING * 2 + LEGEND;
        int x = (menu.width - w) / 2;
        int y = this.isFieldBelow(menu) ? 10 : menu.height - h - 10;

        batcher.box(x, y, x + w, y + h, 0xF0141418);
        batcher.outline(x, y, x + w, y + h, 0xFF383844);

        for (int row = 0; row < ScreenKeyboard.ROWS; row++)
        {
            for (int column = 0; column < ScreenKeyboard.COLUMNS; column++)
            {
                int keyX = x + PADDING + column * (KEY + GAP);
                int keyY = y + PADDING + row * (KEY + GAP);
                boolean picked = column == this.keyboard.getColumn() && row == this.keyboard.getRow();
                String key = String.valueOf(this.keyboard.getKey(column, row));

                batcher.box(keyX, keyY, keyX + KEY, keyY + KEY, picked ? BBSSettings.primaryColor(Colors.A100) : 0xFF26262E);
                batcher.text(key, keyX + (KEY - batcher.getFont().getWidth(key)) / 2 + 1, keyY + (KEY - batcher.getFont().getHeight()) / 2 + 1, Colors.WHITE);
            }
        }

        this.renderLegend(batcher, style, x + PADDING, y + h - LEGEND);
    }

    private void renderLegend(Batcher2D batcher, GamepadStyle style, int x, int y)
    {
        for (int i = 0; i < LEGEND_BUTTONS.length; i++)
        {
            GamepadGlyphs.render(batcher, style, LEGEND_BUTTONS[i], x, y);

            x += GamepadGlyphs.getWidth(batcher, style, LEGEND_BUTTONS[i]) + 3;

            batcher.text(LEGEND_LABELS[i], x, y + 2, LEGEND_BUTTONS[i] == GamepadButton.LB && this.keyboard.isShift() ? BBSSettings.primaryColor(Colors.A100) : Colors.LIGHTEST_GRAY);

            x += batcher.getFont().getWidth(LEGEND_LABELS[i]) + 8;
        }
    }

    private boolean isFieldBelow(UIBaseMenu menu)
    {
        if (menu.context.activeElement instanceof UIElement element)
        {
            return UIViewportStack.fromElement(element.getParent()).globalY(element.area.my()) > menu.height / 2;
        }

        return false;
    }

    private boolean hasField(UIBaseMenu menu)
    {
        return menu.context.activeElement instanceof UIBaseTextbox || menu.context.activeElement instanceof UITextarea<?>;
    }
}
