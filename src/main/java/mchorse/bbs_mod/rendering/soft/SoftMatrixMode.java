package mchorse.bbs_mod.rendering.soft;

/** Which matrices a deferred draw is replayed with. */
public enum SoftMatrixMode
{
    /** Iris-lit mesh: the camera model-view is restored, the draw uses entity-local matrices. */
    IRIS_CAMERA,
    /** BBS model shader: identity model-view, the draw uses camera-baked matrices. */
    BBS_BAKED
}
