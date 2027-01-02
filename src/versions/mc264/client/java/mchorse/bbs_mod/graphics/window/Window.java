package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.mixin.client.MouseAccessor;
import mchorse.bbs_mod.ui.framework.input.GamepadPointer;
import mchorse.bbs_mod.ui.input.VirtualInputState;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.utils.keys.SdlInput;
import mchorse.bbs_mod.ui.windows.DetachedWindow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.util.Util;

import com.mojang.blaze3d.platform.InputConstants;

import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;

public class Window
{
    /** Data copied while the in-memory clipboard is on; it is never written to the system clipboard. */
    private static MapType inMemoryClipboard;

    private static int verticalScroll;
    private static long lastScroll;

    public static long getWindow()
    {
        long handle = BBSModClient.getWindows().inputHandle();

        if (handle != 0L)
        {
            return handle;
        }

        return Minecraft.getInstance().getWindow().handle();
    }

    public static void setVerticalScroll(int scroll)
    {
        verticalScroll = scroll;
        lastScroll = System.currentTimeMillis();
    }

    public static int getVerticalScroll()
    {
        if (lastScroll + 5 < System.currentTimeMillis())
        {
            return 0;
        }

        return verticalScroll;
    }

    public static boolean isMouseButtonPressed(int mouse)
    {
        if (BBSModClient.getGamepad().getState().isButtonHeld(mouse))
        {
            return true;
        }

        DetachedWindow window = BBSModClient.getWindows().getInputWindow();

        if (window != null)
        {
            return window.isMouseButtonPressed(mouse);
        }

        if (mouse < 0 || mouse > InputCodes.MOUSE_BUTTON_LAST)
        {
            return false;
        }

        /* Minecraft's gameplay flags are not updated while a screen consumes mouse events. */
        int mask = 1 << (SdlInput.toSdlButton(mouse) - 1);

        return (SDLMouse.SDL_GetMouseState(null, null) & mask) != 0;
    }

    public static boolean isCtrlPressed()
    {
        if (isHeldByGamepad(InputCodes.KEY_LEFT_CONTROL, InputCodes.KEY_RIGHT_CONTROL))
        {
            return true;
        }

        /* The Control that AltGr leaves behind is not one: only the right one counts then */
        if (AltGrControl.isFake() && BBSModClient.getWindows().getInputWindow() == null)
        {
            return InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
        }

        boolean mac = Util.getPlatform() == Util.OS.OSX;

        return isKeyPressed(mac ? InputCodes.KEY_LEFT_SUPER : InputCodes.KEY_LEFT_CONTROL)
            || isKeyPressed(mac ? InputCodes.KEY_RIGHT_SUPER : InputCodes.KEY_RIGHT_CONTROL);
    }

    public static boolean isShiftPressed()
    {
        return isKeyPressed(InputCodes.KEY_LEFT_SHIFT) || isKeyPressed(InputCodes.KEY_RIGHT_SHIFT);
    }

    public static boolean isAltPressed()
    {
        return isKeyPressed(InputCodes.KEY_LEFT_ALT) || isKeyPressed(InputCodes.KEY_RIGHT_ALT);
    }

    private static boolean isHeldByGamepad(int left, int right)
    {
        VirtualInputState state = BBSModClient.getGamepad().getState();

        return state.isKeyHeld(left) || state.isKeyHeld(right);
    }

    /** @param key a BBS key code, see InputCodes */
    public static boolean isKeyPressed(int key)
    {
        if (BBSModClient.getGamepad().getState().isKeyHeld(key))
        {
            return true;
        }

        DetachedWindow window = BBSModClient.getWindows().getInputWindow();

        if (window != null)
        {
            return window.isKeyPressed(key);
        }

        int scancode = SdlInput.toScancode(key);

        return scancode != 0 && InputConstants.isKeyDown(scancode);
    }

    public static String getClipboard()
    {
        try
        {
            String string = Minecraft.getInstance().keyboardHandler.getClipboard();

            return string == null ? "" : string;
        }
        catch (Exception e)
        {}

        return "";
    }

    public static MapType getClipboardMap()
    {
        BaseType data = getClipboardData();

        return data instanceof MapType ? (MapType) data : null;
    }

    /**
     * Get a data map from clipboard with verification key.
     */
    public static MapType getClipboardMap(String verificationKey)
    {
        /* With the in-memory clipboard on, what was copied never reached the system clipboard, so only the session copy can be pasted */
        if (BBSSettings.usingInMemoryClipboard.get())
        {
            return inMemoryClipboard != null && inMemoryClipboard.getBool(verificationKey) ? inMemoryClipboard : null;
        }

        MapType data = getClipboardMap();

        return data != null && data.getBool(verificationKey) ? data : null;
    }

    public static ListType getClipboardList()
    {
        BaseType data = getClipboardData();

        return data instanceof ListType ? (ListType) data : null;
    }

    private static BaseType getClipboardData()
    {
        try
        {
            return DataParser.parse(getClipboard());
        }
        catch (Exception invalid)
        {
            /* Unrelated or malformed clipboard text is normal while checking paste availability. */
            return null;
        }
    }

    public static void setClipboard(String string)
    {
        Minecraft.getInstance().keyboardHandler.setClipboard(string == null ? "" : string);
    }

    public static void setClipboard(BaseType data)
    {
        if (data != null)
        {
            setClipboard(DataToString.toString(data, true));
        }
    }

    /**
     * Save given data to clipboard with a verification key that could be
     * used in {@link #getClipboardMap(String)} to decode data.
     */
    public static void setClipboard(MapType data, String verificationKey)
    {
        if (data != null)
        {
            data.putBool(verificationKey, true);
        }

        /* The session copy only exists while the setting is on, so a stale one never wins over the system clipboard */
        inMemoryClipboard = BBSSettings.usingInMemoryClipboard.get() ? data : null;

        if (inMemoryClipboard == null)
        {
            setClipboard(data);
        }
    }

    /** Horizontal position of the cursor in window coordinates, be it the one of the system or of the gamepad. */
    public static double getCursorX()
    {
        GamepadPointer pointer = getPointer();

        if (pointer != null)
        {
            return pointer.getWindowX();
        }

        DetachedWindow window = BBSModClient.getWindows().getInputWindow();

        return window != null ? window.getCursorX() : ((MouseAccessor) Minecraft.getInstance().mouseHandler).bbs$getX();
    }

    /** The vertical position, see {@link #getCursorX()}. */
    public static double getCursorY()
    {
        GamepadPointer pointer = getPointer();

        if (pointer != null)
        {
            return pointer.getWindowY();
        }

        DetachedWindow window = BBSModClient.getWindows().getInputWindow();

        return window != null ? window.getCursorY() : ((MouseAccessor) Minecraft.getInstance().mouseHandler).bbs$getY();
    }

    public static void moveCursor(int x, int y)
    {
        GamepadPointer pointer = getPointer();

        if (pointer != null)
        {
            pointer.setWindowPosition(x, y);

            return;
        }

        SDLMouse.SDL_WarpMouseInWindow(getWindow(), x, y);
    }

    /** Reads the cursor of the system, in the coordinates of the window it is over, whatever the gamepad and the fingers point at. */
    public static void readSystemCursor(float[] x, float[] y)
    {
        try (MemoryStack stack = MemoryStack.stackPush())
        {
            FloatBuffer bufferX = stack.mallocFloat(1);
            FloatBuffer bufferY = stack.mallocFloat(1);

            SDLMouse.SDL_GetMouseState(bufferX, bufferY);

            x[0] = bufferX.get(0);
            y[0] = bufferY.get(0);
        }
    }

    /** The cursor of the gamepad if it is in the window that receives input, {@code null} otherwise. */
    private static GamepadPointer getPointer()
    {
        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();

        return pointer.isInWindow(BBSModClient.getWindows().getInputWindow()) ? pointer : null;
    }

    /**
     * Center the system cursor and force-sync Minecraft's {@link MouseHandler} to the same
     * point, clearing accumulated cursor deltas. Actor control reads
     * {@code Mouse.getX/Y()} for look deltas; without this sync those values can
     * still sit on a UI click for a frame after the warp, which makes the first
     * real look movement jump.
     */
    public static void centerCursor()
    {
        com.mojang.blaze3d.platform.Window window = Minecraft.getInstance().getWindow();

        if (window == null)
        {
            return;
        }

        double x = window.getScreenWidth() / 2D;
        double y = window.getScreenHeight() / 2D;

        moveCursor((int) x, (int) y);
        syncClientMouseTo(x, y);
    }

    public static void setCursorCaptured(boolean captured)
    {
        if (captured)
        {
            /* The capture takes the real mouse: with the cursor of the gamepad around, its position would be read instead */
            BBSModClient.getGamepad().getPointer().clear();
            centerCursor();
        }

        SDLMouse.SDL_SetWindowRelativeMouseMode(getWindow(), captured);
    }

    public static void syncClientMouseTo(double x, double y)
    {
        MouseHandler mouse = Minecraft.getInstance().mouseHandler;

        if (!(mouse instanceof MouseAccessor accessor))
        {
            return;
        }

        accessor.bbs$setX(x);
        accessor.bbs$setY(y);
        accessor.bbs$setCursorDeltaX(0D);
        accessor.bbs$setCursorDeltaY(0D);
    }
}
