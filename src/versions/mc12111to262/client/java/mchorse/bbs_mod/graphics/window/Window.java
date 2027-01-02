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
import mchorse.bbs_mod.ui.windows.DetachedWindow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.util.Util;

import com.mojang.blaze3d.platform.InputConstants;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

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

        return GLFW.glfwGetMouseButton(getWindow(), mouse) == InputCodes.PRESS;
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
            return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), InputCodes.KEY_RIGHT_CONTROL);
        }

        boolean mac = Util.getPlatform() == Util.OS.OSX;

        return isModifierPressed(mac ? InputCodes.KEY_LEFT_SUPER : InputCodes.KEY_LEFT_CONTROL, mac ? InputCodes.KEY_RIGHT_SUPER : InputCodes.KEY_RIGHT_CONTROL);
    }

    public static boolean isShiftPressed()
    {
        return isModifierPressed(InputCodes.KEY_LEFT_SHIFT, InputCodes.KEY_RIGHT_SHIFT);
    }

    public static boolean isAltPressed()
    {
        return isModifierPressed(InputCodes.KEY_LEFT_ALT, InputCodes.KEY_RIGHT_ALT);
    }

    private static boolean isHeldByGamepad(int left, int right)
    {
        VirtualInputState state = BBSModClient.getGamepad().getState();

        return state.isKeyHeld(left) || state.isKeyHeld(right);
    }

    /** Either key of a modifier, held by a gamepad or in the window that receives the input: an editor window apart from the game, or the game. */
    private static boolean isModifierPressed(int left, int right)
    {
        if (isHeldByGamepad(left, right))
        {
            return true;
        }

        DetachedWindow window = BBSModClient.getWindows().getInputWindow();

        if (window != null)
        {
            return window.isKeyPressed(left) || window.isKeyPressed(right);
        }

        long handle = BBSModClient.getWindows().inputHandle();

        if (handle != 0L)
        {
            return GLFW.glfwGetKey(handle, left) == InputCodes.PRESS || GLFW.glfwGetKey(handle, right) == InputCodes.PRESS;
        }

        com.mojang.blaze3d.platform.Window game = Minecraft.getInstance().getWindow();

        return InputConstants.isKeyDown(game, left) || InputConstants.isKeyDown(game, right);
    }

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

        return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key);
    }

    public static String getClipboard()
    {
        /* Non-text clipboard content makes GLFW report an error, which Minecraft logs as a GL error. */
        GLFWErrorCallback previous = GLFW.glfwSetErrorCallback(null);

        try
        {
            String string = GLFW.glfwGetClipboardString(getWindow());

            return string == null ? "" : string;
        }
        catch (Exception e)
        {}
        finally
        {
            GLFW.glfwSetErrorCallback(previous);
        }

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
        if (string.length() > 1024)
        {
            byte[] bytes = string.getBytes(StandardCharsets.UTF_8);
            ByteBuffer buffer = MemoryUtil.memAlloc(bytes.length + 1);

            buffer.put(bytes);
            buffer.put((byte) 0);
            buffer.flip();

            GLFW.glfwSetClipboardString(getWindow(), buffer);

            MemoryUtil.memFree(buffer);
        }
        else
        {
            GLFW.glfwSetClipboardString(getWindow(), string);
        }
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

        double[] x = new double[1];

        GLFW.glfwGetCursorPos(getWindow(), x, null);

        return x[0];
    }

    public static void moveCursor(int x, int y)
    {
        GamepadPointer pointer = getPointer();

        if (pointer != null)
        {
            pointer.setWindowPosition(x, y);

            return;
        }

        GLFW.glfwSetCursorPos(getWindow(), x, y);
    }

    /** The cursor of the gamepad if it is in the window that receives input, {@code null} otherwise. */
    private static GamepadPointer getPointer()
    {
        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();

        return pointer.isInWindow(BBSModClient.getWindows().getInputWindow()) ? pointer : null;
    }

    /**
     * Center the GLFW cursor and force-sync Minecraft's {@link MouseHandler} to the same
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

        GLFW.glfwSetInputMode(getWindow(), GLFW.GLFW_CURSOR,
            captured ? GLFW.GLFW_CURSOR_DISABLED : GLFW.GLFW_CURSOR_NORMAL);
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
