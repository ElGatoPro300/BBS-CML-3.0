package mchorse.bbs_mod.ui.utils.renderers;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.KeyCodes;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.Interpolations;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Mouse renderer
 * 
 * This class is responsible for rendering a mouse pointer on the screen 
 */
public class InputRenderer
{
    private static boolean disabledForFrame = false;

    private List<PressedKey> pressedKeys = new ArrayList<>();
    private float lastQX = 1;
    private float lastQY = 0;
    private float currentQX = 0;
    private float currentQY = 1;
    private long lastDWheelTime;
    private int lastDWheelScroll;
    private long lastGamepadScrollTime;
    private int lastGamepadScroll;
    private boolean suppressKeystroke;

    public static void disable()
    {
        disabledForFrame = true;
    }

    /* Shift -6 and -8 to get it into the center */
    public static void renderMouseButtons(Batcher2D batcher, int x, int y, int scroll, boolean left, boolean right, boolean middle, boolean isScrolling)
    {
        batcher.icon(Icons.MOUSE_BODY, x - 1, y);

        if (left)
        {
            batcher.icon(Icons.MOUSE_LMB, x, y + 1);
        }

        if (right)
        {
            batcher.icon(Icons.MOUSE_RMB, x + 6, y + 1);
        }

        if (middle || isScrolling)
        {
            int offset = 0;

            y += 1;

            if (isScrolling)
            {
                offset = scroll < 0 ? 1 : -1;
            }

            batcher.box(x + 4, y, x + 8, y + 6, 0x20000000);
            batcher.box(x + 5, y + 1 + offset, x + 7, y + 5 + offset, 0xff444444);
            batcher.box(x + 5, y + 4 + offset, x + 7, y + 5 + offset, 0xff333333);
        }
    }

    public static void renderMouseWheel(Batcher2D batcher, int x, int y, int scroll, long current)
    {
        int color = BBSSettings.primaryColor.get();

        batcher.dropShadow(x, y, x + 4, y + 16, 2, Colors.A50 | color, color);
        batcher.box(x, y, x + 4, y + 16, 0xff111111);
        batcher.box(x + 1, y, x + 3, y + 15, 0xff2a2a2a);

        int offset = (int) ((current % 1000 / 50) % 4);

        if (scroll >= 0)
        {
            offset = 3 - offset;
        }

        for (int i = 0; i < 4; i++)
        {
            batcher.box(x, y + offset, x + 4, y + offset + 1, 0x88555555);

            y += 4;
        }
    }

    public void render(UIBaseMenu menu, int mouseX, int mouseY)
    {
        if (disabledForFrame)
        {
            disabledForFrame = false;

            return;
        }

        this.renderMouse(menu.context.batcher, mouseX, mouseY);

        if (BBSSettings.enableKeystrokeRendering.get())
        {
            this.renderKeys(menu, mouseX, mouseY);
        }
    }

    /**
     * Draw mouse cursor
     */
    private void renderMouse(Batcher2D batcher, int x, int y)
    {
        if (BBSSettings.enableCursorRendering.get())
        {
            batcher.icon(Icons.CURSOR, x, y);
        }

        if (BBSSettings.enableMouseButtonRendering.get())
        {
            boolean left = Window.isMouseButtonPressed(0);
            boolean right = Window.isMouseButtonPressed(1);
            boolean middle = Window.isMouseButtonPressed(2);

            int scroll = Window.getVerticalScroll();
            long current = System.currentTimeMillis();
            boolean isScrolling = scroll != 0 || current - this.lastDWheelTime < 500;

            if (scroll != 0)
            {
                this.lastDWheelTime = current;
                this.lastDWheelScroll = scroll;
            }

            if (scroll == 0 && isScrolling)
            {
                scroll = this.lastDWheelScroll;
            }

            x += 16;
            y += 2;

            if (left || right || middle || isScrolling)
            {
                renderMouseButtons(batcher, x, y, scroll, left, right, middle, isScrolling);
            }

            if (isScrolling)
            {
                x += 16;

                renderMouseWheel(batcher, x, y, scroll, current);
            }
            else if (!left && !right && !middle && current - this.lastGamepadScrollTime < 500)
            {
                batcher.icon(Icons.RIGHT_STICK, Colors.WHITE, x, y);
                renderMouseWheel(batcher, x + 18, y, this.lastGamepadScroll, current);
            }
        }
    }

    /**
     * Render pressed key strokes
     */
    private void renderKeys(UIBaseMenu menu, int mouseX, int mouseY)
    {
        float lqx = Math.round(mouseX / (float) menu.width);
        float lqy = Math.round(mouseY / (float) menu.height);
        int mode = BBSSettings.keystrokeMode.get();

        if (lqx == this.currentQX && lqy == this.currentQY)
        {
            this.currentQX = this.lastQX;
            this.currentQY = this.lastQY;
        }

        if (mode == 1)
        {
            this.currentQX = 0;
            this.currentQY = 1;
        }
        else if (mode == 2)
        {
            this.currentQX = 1;
            this.currentQY = 1;
        }
        else if (mode == 3)
        {
            this.currentQX = 1;
            this.currentQY = 0;
        }
        else if (mode == 4)
        {
            this.currentQX = 0;
            this.currentQY = 0;
        }

        float qx = this.currentQX;
        float qy = this.currentQY;

        int fy = qy > 0.5F ? 1 : -1;
        int offset = BBSSettings.keystrokeOffset.get();
        int mx = offset + (int) (qx * (menu.width - offset * 2));
        int my = offset + (int) (qy * (menu.height - 20 - offset * 2));

        Iterator<PressedKey> it = this.pressedKeys.iterator();

        while (it.hasNext())
        {
            PressedKey key = it.next();

            if (key.hasExpired())
            {
                it.remove();
            }
            else
            {
                int x = mx + (qx < 0.5F ? key.x : -(key.x + key.width + 16));
                int y = my + (int) (Interpolations.EXP_INOUT.interpolate(0, 1, key.getFactor()) * 50 * fy);
                int fw = 16 + key.width;

                Batcher2D batcher = menu.context.batcher;

                if (key.gamepadButton != null)
                {
                    this.renderGamepadKey(batcher, key, x, y);
                }
                else
                {
                    batcher.icon(Icons.KEY_CAP_LEFT, x, y);
                    batcher.iconArea(Icons.KEY_CAP_REPEATABLE, x + 4, y, fw - 8, 20);
                    batcher.icon(Icons.KEY_CAP_RIGHT, x + fw, y, 1F, 0F);
                    batcher.text(key.getLabel(), x + 8, y + 5, Colors.A100);
                }
            }
        }

        this.lastQX = lqx;
        this.lastQY = lqy;
    }

    private void renderGamepadKey(Batcher2D batcher, PressedKey key, int x, int y)
    {
        GamepadButton button = key.gamepadButton;
        int tint = getGamepadTint(button);
        boolean face = tint != Colors.WHITE;
        String label = key.getLabel();
        int textColor = face ? Colors.WHITE : Colors.A100;

        if (face && key.times == 1)
        {
            batcher.icon(Icons.GAMEPAD_BTN_ROUND, tint, x, y + 1);
            int tw = batcher.getFont().getWidth(label);
            batcher.textShadow(label, x + (18 - tw) / 2 + 1, y + 6, textColor);
        }
        else
        {
            int fw = 16 + key.width;

            batcher.icon(Icons.GAMEPAD_PILL_LEFT, tint, x, y + 1);
            batcher.iconArea(Icons.GAMEPAD_PILL_REPEATABLE, tint, x + 6, y + 1, Math.max(1, fw - 12), 18);
            batcher.icon(Icons.GAMEPAD_PILL_RIGHT, tint, x + fw, y + 1, 1F, 0F);

            if (face)
            {
                batcher.textShadow(label, x + 8, y + 6, textColor);
            }
            else
            {
                batcher.text(label, x + 8, y + 6, textColor);
            }
        }
    }

    private static int getGamepadTint(GamepadButton button)
    {
        return switch (button)
        {
            case A -> 0xFF52C41A;
            case B -> 0xFFE53935;
            case X -> 0xFF1E88E5;
            case Y -> 0xFFFBC02D;
            default -> Colors.WHITE;
        };
    }

    private static String getGamepadLabel(GamepadButton button)
    {
        return switch (button)
        {
            case A -> "A";
            case B -> "B";
            case X -> "X";
            case Y -> "Y";
            case LB -> "LB";
            case RB -> "RB";
            case LT -> "LT";
            case RT -> "RT";
            case L3 -> "L3";
            case R3 -> "R3";
            case DPAD_UP -> "D-UP";
            case DPAD_DOWN -> "D-DOWN";
            case DPAD_LEFT -> "D-LEFT";
            case DPAD_RIGHT -> "D-RIGHT";
            case VIEW -> "VIEW";
            case MENU -> "MENU";
            case P1, P2, P3, P4, MISC, TOUCHPAD -> button.id.toUpperCase(Locale.ROOT);
        };
    }

    public void runSuppressed(Runnable action)
    {
        boolean prev = this.suppressKeystroke;

        this.suppressKeystroke = true;

        try
        {
            action.run();
        }
        finally
        {
            this.suppressKeystroke = prev;
        }
    }

    public void setGamepadScroll(int scroll)
    {
        if (scroll != 0)
        {
            this.lastGamepadScrollTime = System.currentTimeMillis();
            this.lastGamepadScroll = scroll;
        }
    }

    public void gamepadButtonPressed(UIContext context, GamepadButton button)
    {
        if (context == null || button == null)
        {
            return;
        }

        int syntheticKey = -1000 - button.ordinal();
        PressedKey last = null;
        int offset = -1000;

        for (PressedKey pressed : this.pressedKeys)
        {
            if (pressed.key == syntheticKey)
            {
                offset = pressed.increment(Batcher2D.getDefaultTextRenderer());
            }
            else if (offset != -1000)
            {
                pressed.x += offset;
            }

            last = pressed;
        }

        if (offset != -1000)
        {
            return;
        }

        int margin = BBSSettings.keystrokeOffset.get();
        int x = last == null ? 0 : last.x + last.width + 18;
        PressedKey newKey = new PressedKey(syntheticKey, x, button);

        newKey.setupName(Minecraft.getInstance().font);

        if (newKey.x + newKey.width + margin > context.menu.width - margin * 2)
        {
            newKey.x = 0;
        }

        this.pressedKeys.add(newKey);
    }

    public void keyPressed(UIContext context, int key)
    {
        if (this.suppressKeystroke || key < 0 || context == null)
        {
            return;
        }

        boolean inputUnfocused = context.activeElement == null;

        if (inputUnfocused)
        {
            PressedKey last = null;
            int offset = -1000;

            for (PressedKey pressed : this.pressedKeys)
            {
                if (pressed.key == key)
                {
                    offset = pressed.increment(Batcher2D.getDefaultTextRenderer());
                }
                else if (offset != -1000)
                {
                    pressed.x += offset;
                }

                last = pressed;
            }

            if (offset != -1000)
            {
                return;
            }

            offset = BBSSettings.keystrokeOffset.get();
            int x = last == null ? 0 : last.x + last.width + 18;
            PressedKey newKey = new PressedKey(key, x);

            newKey.setupName(Minecraft.getInstance().font);

            if (newKey.x + newKey.width + offset > context.menu.width - offset * 2)
            {
                newKey.x = 0;
            }

            this.pressedKeys.add(newKey);
        }
    }

    /**
     * Information about pressed key strokes
     */
    public static class PressedKey
    {
        public static int INDEX = 0;

        public int key;
        public GamepadButton gamepadButton;
        public long time;
        public int x;

        public String name;
        public int width;
        public int i;
        public int times = 1;

        public PressedKey(int key, int x)
        {
            this(key, x, null);
        }

        public PressedKey(int key, int x, GamepadButton gamepadButton)
        {
            this.key = key;
            this.gamepadButton = gamepadButton;
            this.time = System.currentTimeMillis();
            this.x = x;

            this.i = INDEX ++;
        }

        public void setupName(Font font)
        {
            this.name = this.gamepadButton != null ? getGamepadLabel(this.gamepadButton) : KeyCodes.getName(this.key);
            this.width = font.width(this.name) - 1;
        }

        public float getFactor()
        {
            return (System.currentTimeMillis() - this.time - 500) / 1000F;
        }

        public boolean hasExpired()
        {
            if (this.key >= 0 && Window.isKeyPressed(this.key))
            {
                this.time = System.currentTimeMillis();
            }

            return System.currentTimeMillis() - this.time > 1500;
        }

        public String getLabel()
        {
            if (this.times > 1)
            {
                return this.name + " (" + this.times + ")";
            }

            return this.name;
        }

        public int increment(FontRenderer font)
        {
            int lastWidth = this.width;

            this.times ++;
            this.width = font.getWidth(this.getLabel());

            return this.width - lastWidth;
        }
    }
}
