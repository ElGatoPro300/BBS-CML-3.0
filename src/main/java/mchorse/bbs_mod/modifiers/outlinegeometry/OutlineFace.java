package mchorse.bbs_mod.modifiers.outlinegeometry;

/**
 * One of the six sides of a cube, named like the faces of a cubic model ({@code ModelCube}): front is the north side
 * (negative Z), right the east side (positive X), back the south side (positive Z), left the west side (negative X), top
 * and bottom the vertical ones. The sides are those of the cube in its own space, so they turn with the bone. Zero-UI.
 */
public enum OutlineFace
{
    FRONT("front"),
    RIGHT("right"),
    BACK("back"),
    LEFT("left"),
    TOP("top"),
    BOTTOM("bottom");

    /** The four channels of a color, in the order they are stored: red, green, blue, alpha. */
    public static final String[] CHANNELS = {"r", "g", "b", "a"};

    /** The serialized name, also part of the id of the parameters that store the color of the side. */
    public final String id;

    private OutlineFace(String id)
    {
        this.id = id;
    }

    /**
     * The id of one channel of the color of this side, a keyed float: {@code face_<side>_<channel>}.
     *
     * @param channel one of {@link #CHANNELS}
     */
    public String paramId(String channel)
    {
        return "face_" + this.id + "_" + channel;
    }
}
