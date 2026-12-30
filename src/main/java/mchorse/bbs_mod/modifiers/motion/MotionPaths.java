package mchorse.bbs_mod.modifiers.motion;

import java.util.HashMap;
import java.util.Map;

/** The paths of a form in one draw. The pieces of a modifier, and the modifiers that look at the motion in the same way, share theirs. Zero-UI. */
public final class MotionPaths
{
    private record Key(float window, MotionFrame frame, float cutDistance)
    {}

    private final MotionSource source;
    private final boolean facing;
    private final Map<Key, MotionPath> paths = new HashMap<>();

    public MotionPaths(MotionSource source)
    {
        this(source, false);
    }

    /** @param facing whether the form always faces the camera, so its turns are not seen and only its travel counts */
    public MotionPaths(MotionSource source, boolean facing)
    {
        this.source = source;
        this.facing = facing;
    }

    public MotionPath get(MotionSettings settings)
    {
        return this.get(settings, settings.reach());
    }

    /** Only where the form is now. */
    public MotionPath present()
    {
        return this.get(new Key(0F, MotionFrame.WORLD, 0F));
    }

    /** @param window how far back to look instead of the one of the settings, in ticks */
    public MotionPath get(MotionSettings settings, float window)
    {
        return this.get(new Key(window, settings.frame(), settings.cutDistance()));
    }

    private MotionPath get(Key key)
    {
        return this.paths.computeIfAbsent(key, (k) -> new MotionPath(this.source.samples(k.window()), k.frame(), k.cutDistance(), this.facing));
    }
}
