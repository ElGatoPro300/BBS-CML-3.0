package mchorse.bbs_mod.graphics.window;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.platform.cursor.CursorType;
import com.mojang.blaze3d.platform.cursor.CursorTypes;

import org.lwjgl.sdl.SDLMouse;

/**
 * OS mouse cursors.
 *
 * <p>Elements ask for a cursor while rendering, through
 * {@link mchorse.bbs_mod.ui.framework.UIContext#setCursor}, and the active
 * {@link mchorse.bbs_mod.ui.framework.UIBaseMenu} applies whatever was asked for
 * at the end of the frame. Applied-cursor state lives on that menu — not here —
 * so closing a screen can reset without a process-wide static “current”.</p>
 *
 * <p>Since 26.3 the window is SDL based, so cursors go through the engine's
 * {@link CursorType}s; vanilla has no diagonal resize shapes, which BBS creates
 * from SDL's system cursors with the four-way resize cursor as fallback.</p>
 */
public final class Cursors
{
    public enum Cursor
    {
        ARROW(CursorTypes.ARROW),
        TEXT(CursorTypes.IBEAM),
        HAND(CursorTypes.POINTING_HAND),
        RESIZE_EW(CursorTypes.RESIZE_EW),
        RESIZE_NS(CursorTypes.RESIZE_NS),
        RESIZE_NWSE(CursorType.createStandardCursor(SDLMouse.SDL_SYSTEM_CURSOR_NWSE_RESIZE, "bbs_resize_nwse", CursorTypes.RESIZE_ALL)),
        RESIZE_NESW(CursorType.createStandardCursor(SDLMouse.SDL_SYSTEM_CURSOR_NESW_RESIZE, "bbs_resize_nesw", CursorTypes.RESIZE_ALL));

        public final CursorType type;

        private Cursor(CursorType type)
        {
            this.type = type;
        }
    }

    private Cursors()
    {}

    /**
     * Apply {@code cursor} to the window when it differs from {@code applied}.
     *
     * @return the cursor that is now applied
     */
    public static Cursor apply(Cursor cursor, Cursor applied)
    {
        if (cursor == null)
        {
            cursor = Cursor.ARROW;
        }

        if (applied == null)
        {
            applied = Cursor.ARROW;
        }

        if (cursor == applied)
        {
            return applied;
        }

        Minecraft.getInstance().getWindow().selectCursor(cursor.type);

        return cursor;
    }
}
