package mchorse.bbs_mod.modifiers.bevel;

import java.util.Map;

/**
 * How much the edges of a form are rounded in a frame. Two that say the same are equal, so what is made for one serves for the other.
 *
 * @param whole    the size of what goes with no bone, and of the bones that are not named, in pixels
 * @param bones    the size of the bones that have another one
 * @param segments faces from each side of an edge to its middle
 */
public record BevelPlan(float whole, Map<String, Float> bones, int segments)
{
    public BevelPlan
    {
        bones = Map.copyOf(bones);
    }

    /** @return the size of a bone, in pixels */
    public float of(String bone)
    {
        return this.bones.getOrDefault(bone, this.whole);
    }
}
