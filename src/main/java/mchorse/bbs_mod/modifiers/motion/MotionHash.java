package mchorse.bbs_mod.modifiers.motion;

/** A number that looks random and is always the same for the same place, so a pattern is there again in each frame, in each pass and in a render. Zero-UI. */
public final class MotionHash
{
    private MotionHash()
    {}

    /** @return 0 to 1 */
    public static float at(int x, int y, int z, int seed)
    {
        int hash = x * 0x1657F1ED ^ y * 0x27D4EB2F ^ z * 0x165667B1 ^ seed * 0x5F356495;

        hash = (hash ^ hash >>> 15) * 0x2C1B3C6D;
        hash = (hash ^ hash >>> 12) * 0x297A2D39;

        return ((hash ^ hash >>> 15) & 0xFFFF) / 65535F;
    }
}
