package mchorse.bbs_mod;

/**
 * Compile-time feature gates for unfinished or optional UI/surfaces.
 */
public final class BBSFeatures
{
    /**
     * Form-editor {@code ModelForm} IK tab ({@code UIModelIKFormPanel}).
     *
     * <p>Enabled to expose the existing IK controls in the form editor.
     */
    public static final boolean MODEL_FORM_IK_UI = true;

    /**
     * Form-editor {@code ModelForm} Physics Chains tab ({@code UIModelPhysicsFormPanel}).
     *
     * <p>Enabled to expose the existing physics chain controls in the form editor.
     */
    public static final boolean MODEL_FORM_PHYSICS_UI = true;

    private BBSFeatures()
    {}
}
