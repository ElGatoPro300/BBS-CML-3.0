package mchorse.bbs_mod.rendering.soft;

/**
 * How a form that is long as it is seen is cut across the view, so what is among its parts can be drawn among them: sorted as one thing by its middle, it is all in front or all behind of the rest.
 * Pure Java.
 */
public final class SoftSlicing
{
    /** How thick a slice is, in blocks: a limb is not much thinner. */
    private static final double THICKNESS = 0.75D;
    private static final int MOST = 12;

    private SoftSlicing()
    {}

    /**
     * @param near how far from the camera the form starts
     * @param far  how far it ends
     * @return where each slice starts, from the farthest, and at the end where the last one does
     */
    public static double[] cuts(double near, double far)
    {
        int count = (int) Math.max(1D, Math.min(MOST, Math.ceil((far - near) / THICKNESS)));
        double[] cuts = new double[count + 1];

        for (int i = 0; i <= count; i++)
        {
            cuts[i] = far + (near - far) * i / count;
        }

        return cuts;
    }
}
