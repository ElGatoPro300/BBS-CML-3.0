package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.input.TouchEvent;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.sun.jna.CallbackReference;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinDef.LPARAM;
import com.sun.jna.platform.win32.WinDef.LRESULT;
import com.sun.jna.platform.win32.WinDef.POINT;
import com.sun.jna.platform.win32.WinDef.WPARAM;
import com.sun.jna.platform.win32.WinUser;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;

/**
 * Takes the touches of a window before Windows turns them into the mouse, which is all that the game
 * knows about: only the first finger, and with the right click of its own long press.
 *
 * <p>It goes before the window procedure of SDL, which still gets everything else. While nobody
 * reads the touches they are left to Windows, so the rest of the game works as always.</p>
 */
final class WindowsTouchHook
{
    private static final Logger LOGGER = LogUtils.getLogger();
    /** With no reading for this long, there is no menu to give the touches to. */
    private static final long READING_MS = 500L;

    private static final int WM_NCDESTROY = 0x0082;
    private static final int WM_POINTERUPDATE = 0x0245;
    private static final int WM_POINTERDOWN = 0x0246;
    private static final int WM_POINTERUP = 0x0247;
    private static final int WM_POINTERCAPTURECHANGED = 0x024C;
    private static final int PT_TOUCH = 2;

    private final HWND window;
    /** Kept here, as Windows calls it and the garbage collector doesn't know. */
    private final WinUser.WindowProc procedure = this::handle;
    private final Pointer procedurePointer = CallbackReference.getFunctionPointer(this.procedure);
    private final Pointer previous;
    private final Queue<TouchEvent> events = new ConcurrentLinkedQueue<>();
    /** Fingers that came down while someone was reading; the others belong to Windows until they are lifted. */
    private final Set<Integer> fingers = new HashSet<>();

    private volatile long lastRead;
    private volatile boolean destroyed;

    interface PointerInput extends StdCallLibrary
    {
        PointerInput INSTANCE = Native.load("user32", PointerInput.class);

        boolean GetPointerType(int pointer, IntByReference type);

        boolean ScreenToClient(HWND window, POINT point);
    }

    /** @param window native handle of the window, not the one of SDL */
    WindowsTouchHook(long window)
    {
        this.window = new HWND(Pointer.createConstant(window));
        this.previous = User32.INSTANCE.SetWindowLongPtr(this.window, WinUser.GWL_WNDPROC, this.procedurePointer);

        if (this.previous == null)
        {
            throw new IllegalStateException("Couldn't take the window procedure, error " + Native.getLastError());
        }
    }

    boolean isDestroyed()
    {
        return this.destroyed;
    }

    /** @return the next thing a finger did, or {@code null}; asking keeps the touches coming here */
    TouchEvent poll()
    {
        this.lastRead = System.currentTimeMillis();

        return this.events.poll();
    }

    /** Leaves the next touches to Windows. */
    void pause()
    {
        this.lastRead = 0L;
        this.events.clear();
    }

    /** @return whether the window has its procedure back; not when something else was put before this one */
    boolean uninstall()
    {
        this.pause();

        if (this.destroyed)
        {
            return true;
        }

        if (!this.procedurePointer.equals(User32.INSTANCE.GetWindowLongPtr(this.window, WinUser.GWL_WNDPROC).toPointer()))
        {
            return false;
        }

        User32.INSTANCE.SetWindowLongPtr(this.window, WinUser.GWL_WNDPROC, this.previous);

        return true;
    }

    private LRESULT handle(HWND window, int message, WPARAM wParam, LPARAM lParam)
    {
        try
        {
            if (this.take(message, wParam.longValue(), lParam.longValue()))
            {
                return new LRESULT(0L);
            }
        }
        catch (RuntimeException | LinkageError e)
        {
            /* Nothing may be thrown through the code of Windows */
            LOGGER.error("Couldn't read a touch", e);
        }

        if (message == WM_NCDESTROY)
        {
            this.destroyed = true;
        }

        return User32.INSTANCE.CallWindowProc(this.previous, window, message, wParam, lParam);
    }

    /** @return whether the message was a touch for BBS, which Windows then doesn't turn into the mouse */
    private boolean take(int message, long wParam, long lParam)
    {
        if (message != WM_POINTERDOWN && message != WM_POINTERUPDATE && message != WM_POINTERUP && message != WM_POINTERCAPTURECHANGED)
        {
            return false;
        }

        int id = (int) (wParam & 0xFFFFL);

        if (message == WM_POINTERDOWN)
        {
            if (System.currentTimeMillis() - this.lastRead > READING_MS || !this.isTouch(id))
            {
                return false;
            }

            this.fingers.add(id);
            this.focus();
        }
        else if (!this.fingers.contains(id))
        {
            return false;
        }

        if (message == WM_POINTERCAPTURECHANGED)
        {
            this.fingers.remove(id);
            this.events.add(new TouchEvent(id, TouchEvent.Phase.CANCEL, 0, 0));

            return true;
        }

        TouchEvent.Phase phase = message == WM_POINTERDOWN ? TouchEvent.Phase.DOWN : TouchEvent.Phase.MOVE;

        if (message == WM_POINTERUP)
        {
            this.fingers.remove(id);
            phase = TouchEvent.Phase.UP;
        }

        /* The position is of the whole desktop, and negative in the screens to the left or over the main one */
        POINT point = new POINT((short) (lParam & 0xFFFFL), (short) (lParam >> 16 & 0xFFFFL));

        PointerInput.INSTANCE.ScreenToClient(this.window, point);
        this.events.add(new TouchEvent(id, phase, point.x, point.y));

        return true;
    }

    private boolean isTouch(int id)
    {
        IntByReference type = new IntByReference();

        return PointerInput.INSTANCE.GetPointerType(id, type) && type.getValue() == PT_TOUCH;
    }

    /** The click Windows would have made also brings the window to the front. */
    private void focus()
    {
        if (!this.window.equals(User32.INSTANCE.GetForegroundWindow()))
        {
            User32.INSTANCE.SetForegroundWindow(this.window);
        }
    }
}
