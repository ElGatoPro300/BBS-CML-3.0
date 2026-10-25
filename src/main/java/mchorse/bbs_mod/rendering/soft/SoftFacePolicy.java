package mchorse.bbs_mod.rendering.soft;

/** Chooses the faces a soft mesh draws. Pure Java. */
public final class SoftFacePolicy
{
    private SoftFacePolicy()
    {}

    /**
     * @param irisShaders  whether an Iris shader pack is active
     * @param backfaces    the user's "soft transparency backfaces" setting (only used with Iris)
     * @param modelCulling the model's own culling option (used without shaders: culling off shows back faces)
     */
    public static SoftFaceMode decide(boolean irisShaders, boolean backfaces, boolean modelCulling)
    {
        boolean twoSided = irisShaders ? backfaces : !modelCulling;

        return twoSided ? SoftFaceMode.TWO_SIDED : SoftFaceMode.ONE_SIDED;
    }

    /**
     * Same as above, but a one-sided draw becomes two-sided while the camera is inside the piece: from inside, every
     * face it sees points away from it, so culling the back faces would make the piece vanish.
     */
    public static SoftFaceMode decide(boolean irisShaders, boolean backfaces, boolean modelCulling, boolean cameraInside)
    {
        SoftFaceMode mode = decide(irisShaders, backfaces, modelCulling);

        return mode == SoftFaceMode.ONE_SIDED && cameraInside ? SoftFaceMode.TWO_SIDED : mode;
    }
}
