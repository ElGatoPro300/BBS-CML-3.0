package mchorse.bbs_mod.camera.clips.misc;

/**
 * Screen rectangle (in unit frame units) an overlay occupied when last rendered.
 * The preview placement gizmo draws its selection frame and handles around this.
 */
public class OverlayBox
{
    public float x;
    public float y;
    public float w;
    public float h;
    public float unitWidth;
    public float unitHeight;

    public void set(float x, float y, float w, float h, float unitWidth, float unitHeight)
    {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.unitWidth = unitWidth;
        this.unitHeight = unitHeight;
    }

    public boolean isValid()
    {
        return this.w > 0F && this.h > 0F && this.unitWidth > 0F && this.unitHeight > 0F;
    }
}
