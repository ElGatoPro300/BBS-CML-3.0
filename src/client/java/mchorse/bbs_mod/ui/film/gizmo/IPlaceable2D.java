package mchorse.bbs_mod.ui.film.gizmo;

import mchorse.bbs_mod.ui.utils.Area;

/**
 * Common contract for 2D screen-space placeable elements (subtitles, images, overlays).
 * Enables the 2D transform gizmo to manipulate any 2D film element agnostically.
 */
public interface IPlaceable2D
{
    /**
     * Compute current bounding box on screen inside the preview viewport.
     */
    Area getScreenBounds(Area viewport, int filmWidth, int filmHeight);

    /**
     * Move the element to a new screen coordinate.
     */
    void setScreenPos(int screenX, int screenY, Area viewport, int filmWidth, int filmHeight);

    /**
     * Resize the element to new screen dimensions.
     */
    void setScreenSize(int screenW, int screenH, Area viewport, int filmWidth, int filmHeight);

    /**
     * Set both screen position and dimensions atomically.
     */
    default void setScreenBounds(int screenX, int screenY, int screenW, int screenH, Area viewport, int filmWidth, int filmHeight)
    {
        this.setScreenSize(screenW, screenH, viewport, filmWidth, filmHeight);
        this.setScreenPos(screenX, screenY, viewport, filmWidth, filmHeight);
    }

    /**
     * Returns original media aspect ratio (width / height) if known, or 0.0 if variable/unknown.
     */
    default double getOriginalAspectRatio()
    {
        return 0D;
    }

    /**
     * Returns the current uniform or base scale factor.
     */
    float getScale();

    /**
     * Returns horizontal scale factor.
     */
    default float getScaleX()
    {
        return this.getScale();
    }

    /**
     * Returns vertical scale factor.
     */
    default float getScaleY()
    {
        return this.getScale();
    }

    /**
     * Set scale factor directly.
     */
    void setScale(float scale);

    /**
     * Set scale factor for both horizontal and vertical axes.
     */
    default void setScale(float sx, float sy)
    {
        this.setScale(sx != this.getScale() ? sx : sy);
    }

    /**
     * Center the element horizontally, vertically, or both.
     */
    void center(boolean horizontal, boolean vertical);

    /**
     * Align element horizontally (e.g. Left: windowX=0, anchorX=0; Center: 0.5; Right: 1.0).
     */
    void alignHorizontal(float windowX, float anchorX);

    /**
     * Align element vertically (e.g. Top: windowY=0, anchorY=0; Middle: 0.5; Bottom: 1.0).
     */
    void alignVertical(float windowY, float anchorY);

    /**
     * Invert scale on horizontal or vertical axes.
     */
    void flip(boolean horizontal, boolean vertical);

    /**
     * Reset scale factor to 1.0 / default.
     */
    void resetScale();

    /**
     * Reset all transformations and offsets to default.
     */
    void resetTransform();

    /**
     * Set anchor origin point (0..1).
     */
    void setAnchor(float ax, float ay);

    float getAnchorX();

    float getAnchorY();

    /**
     * Returns the underlying data source (e.g. SubtitleClip).
     */
    Object getSource();

    /**
     * Unique or display identifier for this placeable (e.g. clip ID, title, or index).
     */
    default String getIdentifier()
    {
        return "";
    }

    /**
     * Timeline layer index for stacking/z-order resolution.
     */
    default int getLayer()
    {
        return 0;
    }

    /**
     * Relative render order on current frame (higher values drawn on top).
     */
    default int getRenderOrder()
    {
        return 0;
    }
}
