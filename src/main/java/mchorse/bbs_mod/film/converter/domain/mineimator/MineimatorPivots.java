package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Vector3d;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** Where the geometry of a template starts from the place of its object, when the project does not say another. */
public final class MineimatorPivots
{
    private MineimatorPivots()
    {}

    /**
     * @param size the size of a scenery in blocks (X, depth, height), or {@code null} when it is not known
     * @return X, depth and height, in units
     */
    public static Vector3d of(JsonObject template, Vector3d size)
    {
        return switch (MineimatorProjectReader.string(template, "type", ""))
        {
            case "block" -> center(template, new Vector3d(1D));
            case "scenery" -> size == null ? new Vector3d() : center(template, size);
            case "item" -> new Vector3d(8D, MineimatorProjectReader.flag(MineimatorProjectReader.object(template, "item"), "3d", true) ? 0.5D : 0D, 0D);
            case "text" -> new Vector3d(0D, MineimatorProjectReader.flag(MineimatorProjectReader.object(template, "text"), "3d", false) ? 0.5D : 0D, 0D);
            case "cube", "cone", "cylinder", "sphere", "torus", "surface", "volume" -> new Vector3d(0D, 0D, -8D);
            default -> new Vector3d();
        };
    }

    private static Vector3d center(JsonObject template, Vector3d size)
    {
        Vector3d repeat = getRepeat(template);

        return new Vector3d(repeat.x * size.x * 8D, repeat.y * size.y * 8D, 0D);
    }

    /** How many times a block or a scenery is repeated (X, depth, height). */
    public static Vector3d getRepeat(JsonObject template)
    {
        JsonObject block = MineimatorProjectReader.object(template, "block");
        /* Saved as X, height, depth */
        JsonArray repeat = MineimatorProjectReader.array(block, "repeat");

        if (!MineimatorProjectReader.flag(block, "repeat_enable", false) || repeat.size() < 3)
        {
            return new Vector3d(1D);
        }

        return new Vector3d(repeat.get(0).getAsDouble(), repeat.get(2).getAsDouble(), repeat.get(1).getAsDouble());
    }
}
