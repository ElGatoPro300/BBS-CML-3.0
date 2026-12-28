package mchorse.bbs_mod.cubic.ik;

import java.util.Locale;

/** One number of the pose of a bone: what a control gives or takes. The places are in pixels and the turns in degrees. */
public enum DriverChannel
{
    MOVE_X, MOVE_Y, MOVE_Z,
    TURN_X, TURN_Y, TURN_Z,
    SCALE_X, SCALE_Y, SCALE_Z,
    BEND_X, BEND_Y, BEND_Z;

    public enum Kind
    {
        MOVE, TURN, SCALE, BEND
    }

    public static DriverChannel of(Kind kind, int axis)
    {
        return values()[kind.ordinal() * 3 + axis];
    }

    public static DriverChannel of(String id)
    {
        for (DriverChannel channel : values())
        {
            if (channel.getId().equals(id))
            {
                return channel;
            }
        }

        return MOVE_Y;
    }

    public String getId()
    {
        return this.name().toLowerCase(Locale.ROOT);
    }

    public Kind getKind()
    {
        return Kind.values()[this.ordinal() / 3];
    }

    public int getAxis()
    {
        return this.ordinal() % 3;
    }
}
