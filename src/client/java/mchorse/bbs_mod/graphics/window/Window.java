package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.mixin.client.MouseAccessor;
import mchorse.bbs_mod.ui.windows.DetachedWindow;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Util;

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

        return MinecraftClient.getInstance().getWindow().getHandle();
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
        DetachedWindow window = BBSModClient.getWindows().getInputWindow();

        if (window != null)
        {
            return window.isMouseButtonPressed(mouse);
        }

        return GLFW.glfwGetMouseButton(getWindow(), mouse) == GLFW.GLFW_PRESS;
    }

    public static boolean isCtrlPressed()
    {
        /* The Control that AltGr leaves behind is not one: only the right one counts then */
        if (AltGrControl.isFake() && BBSModClient.getWindows().getInputWindow() == null)
        {
            return InputUtil.isKeyPressed(MinecraftClient.getInstance().getWindow(), GLFW.GLFW_KEY_RIGHT_CONTROL);
        }

        boolean mac = Util.getOperatingSystem() == Util.OperatingSystem.OSX;

        return isModifierPressed(mac ? GLFW.GLFW_KEY_LEFT_SUPER : GLFW.GLFW_KEY_LEFT_CONTROL, mac ? GLFW.GLFW_KEY_RIGHT_SUPER : GLFW.GLFW_KEY_RIGHT_CONTROL);
    }

    public static boolean isShiftPressed()
    {
        return isModifierPressed(GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    public static boolean isAltPressed()
    {
        return isModifierPressed(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT);
    }

    /** Either key of a modifier, in the window that receives the input: an editor window apart from the game, or the game. */
    private static boolean isModifierPressed(int left, int right)
    {
        DetachedWindow window = BBSModClient.getWindows().getInputWindow();

        if (window != null)
        {
            return window.isKeyPressed(left) || window.isKeyPressed(right);
        }

        long handle = BBSModClient.getWindows().inputHandle();

        if (handle != 0L)
        {
            return GLFW.glfwGetKey(handle, left) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(handle, right) == GLFW.GLFW_PRESS;
        }

        net.minecraft.client.util.Window game = MinecraftClient.getInstance().getWindow();

        return InputUtil.isKeyPressed(game, left) || InputUtil.isKeyPressed(game, right);
    }

    public static boolean isKeyPressed(int key)
    {
        DetachedWindow window = BBSModClient.getWindows().getInputWindow();

        if (window != null)
        {
            return window.isKeyPressed(key);
        }

        return InputUtil.isKeyPressed(MinecraftClient.getInstance().getWindow(), key);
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

    public static void moveCursor(int x, int y)
    {
        GLFW.glfwSetCursorPos(getWindow(), x, y);
    }

    /**
     * Center the GLFW cursor and force-sync Minecraft's {@link Mouse} to the same
     * point, clearing accumulated cursor deltas. Actor control reads
     * {@code Mouse.getX/Y()} for look deltas; without this sync those values can
     * still sit on a UI click for a frame after the warp, which makes the first
     * real look movement jump.
     */
    public static void centerCursor()
    {
        net.minecraft.client.util.Window window = MinecraftClient.getInstance().getWindow();

        if (window == null)
        {
            return;
        }

        double x = window.getWidth() / 2D;
        double y = window.getHeight() / 2D;

        moveCursor((int) x, (int) y);
        syncClientMouseTo(x, y);
    }

    public static void setCursorCaptured(boolean captured)
    {
        if (captured)
        {
            centerCursor();
        }

        GLFW.glfwSetInputMode(getWindow(), GLFW.GLFW_CURSOR,
            captured ? GLFW.GLFW_CURSOR_DISABLED : GLFW.GLFW_CURSOR_NORMAL);
    }

    public static void syncClientMouseTo(double x, double y)
    {
        Mouse mouse = MinecraftClient.getInstance().mouse;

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
