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
}
