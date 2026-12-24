package mchorse.bbs_mod.modifiers.motion;

import java.util.HashMap;
import java.util.Map;

/** The paths of a form in one draw. The pieces of a modifier, and the modifiers that look at the motion in the same way, share theirs. Zero-UI. */
public final class MotionPaths
{
    private record Key(float window, MotionFrame frame, float cutDistance)
    {}

    private final MotionSource source;
    private final Map<Key, MotionPath> paths = new HashMap<>();

    public MotionPaths(MotionSource source)
    {
        this.source = source;
    }

    public MotionPath get(MotionSettings settings)
    {
        Key key = new Key(settings.reach(), settings.frame(), settings.cutDistance());

        return this.paths.computeIfAbsent(key, (k) -> new MotionPath(this.source.samples(k.window()), k.frame(), k.cutDistance()));
    }
}
