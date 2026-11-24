package mchorse.bbs_mod.client.rendering.soft;

/**
 * The soft limbs of the model that a form is a body part of. The limbs are sorted by their centers, so a body part that is sorted by its own distance can land after a limb whose front face
 * stands in front of it and be painted over that limb. A body part that asks {@link #sortDistance} is queued before every limb whose surface reaches nearer than the part (they blend over it),
 * and keeps its own place among the ones that are behind it.
 */
public final class SoftOwnerStamp
{
    private static double[][] recorded;
    private static double[][] limbs;

    private SoftOwnerStamp()
    {}

    /** Notes the limbs the model that is being queued was split into: for each its squared distance to the camera and the one of its nearest surface. */
    public static void record(double[][] reach)
    {
        recorded = reach;
    }

    /** Starts the body parts of a model: the limbs it queued, if any, are the ones its parts sort against. @return what to give {@link #leave} */
    public static double[][] enter()
    {
        double[][] previous = limbs;

        limbs = recorded;
        recorded = null;

        return previous;
    }

    public static void leave(double[][] previous)
    {
        limbs = previous;
    }

    /** @return the distance a body part is sorted with: its own, or just beyond the center of the farthest limb that stands in front of it */
    public static double sortDistance(double distanceSq)
    {
        if (limbs == null)
        {
            return distanceSq;
        }

        double result = distanceSq;

        for (double[] limb : limbs)
        {
            if (limb[1] < distanceSq && limb[0] + 1.0E-3D > result)
            {
                result = limb[0] + 1.0E-3D;
            }
        }

        return result;
    }
}
