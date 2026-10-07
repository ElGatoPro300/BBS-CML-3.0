package mchorse.bbs_mod.ui.utils.gizmo2d;

import mchorse.bbs_mod.graphics.window.Cursors;

/**
 * Handle type and direction vectors for 2D transformation gizmo.
 */
public enum Gizmo2DHandle
{
    NONE(0, 0, 0, 0, Cursors.Cursor.ARROW),
    MOVE(1, 1, 0, 0, Cursors.Cursor.HAND),
    NORTH_WEST(1, 1, -1, -1, Cursors.Cursor.RESIZE_NWSE),
    NORTH(0, 1, 0, -1, Cursors.Cursor.RESIZE_NS),
    NORTH_EAST(0, 1, 1, -1, Cursors.Cursor.RESIZE_NESW),
    EAST(0, 0, 1, 0, Cursors.Cursor.RESIZE_EW),
    SOUTH_EAST(0, 0, 1, 1, Cursors.Cursor.RESIZE_NWSE),
    SOUTH(0, 0, 0, 1, Cursors.Cursor.RESIZE_NS),
    SOUTH_WEST(1, 0, -1, 1, Cursors.Cursor.RESIZE_NESW),
    WEST(1, 0, -1, 0, Cursors.Cursor.RESIZE_EW);

    /** Factor applied to X translation during drag (1 if left side moves, 0 otherwise) */
    public final int posXFactor;
    /** Factor applied to Y translation during drag (1 if top side moves, 0 otherwise) */
    public final int posYFactor;
    /** Factor applied to width change (+1 if right edge expands, -1 if left edge expands) */
    public final int sizeWFactor;
    /** Factor applied to height change (+1 if bottom edge expands, -1 if top edge expands) */
    public final int sizeHFactor;
    /** Associated cursor shape */
    public final Cursors.Cursor cursor;

    private Gizmo2DHandle(int posXFactor, int posYFactor, int sizeWFactor, int sizeHFactor, Cursors.Cursor cursor)
    {
        this.posXFactor = posXFactor;
        this.posYFactor = posYFactor;
        this.sizeWFactor = sizeWFactor;
        this.sizeHFactor = sizeHFactor;
        this.cursor = cursor;
    }

    public boolean isResize()
    {
        return this != NONE && this != MOVE;
    }
}
