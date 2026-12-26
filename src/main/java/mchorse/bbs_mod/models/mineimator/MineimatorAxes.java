package mchorse.bbs_mod.models.mineimator;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;

/**
 * The axes of Mine-imator. The height is Y in a model file, but Z in the values of a timeline, which projects and exported
 * objects save.
 */
final class MineimatorAxes
{
    private static final List<String> VECTORS = List.of("POS", "ROT", "SCA", "BEND_ANGLE");

    private MineimatorAxes()
    {}

    /** Turns the values of a timeline into the axes of a model file. A value that is not there stays absent. */
    static void toModel(JsonObject values)
    {
        for (String vector : VECTORS)
        {
            JsonElement depth = values.remove(vector + "_Y");
            JsonElement height = values.remove(vector + "_Z");

            if (height != null)
            {
                values.add(vector + "_Y", height);
            }

            if (depth != null)
            {
                values.add(vector + "_Z", depth);
            }
        }
    }
}
