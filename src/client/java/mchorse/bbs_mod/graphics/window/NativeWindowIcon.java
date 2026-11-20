package mchorse.bbs_mod.graphics.window;

/**
 * Window icon helper for detached windows (no-op on SDL3 backend in 26.3).
 */
public final class NativeWindowIcon
{
    private NativeWindowIcon()
    {}

    public static void apply(long handle)
    {}
}
