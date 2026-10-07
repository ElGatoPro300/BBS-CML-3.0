package mchorse.bbs_mod.camera.clips.hud;

/** Keeps the original Hotbar dimensions, serialized fields and defaults. */
public final class HotbarLayout extends HudLayout
{
    public static final int WIDTH = 244;
    public static final int HEIGHT = 120;

    public HotbarLayout(String id)
    {
        super(id, WIDTH, HEIGHT);
    }
}
