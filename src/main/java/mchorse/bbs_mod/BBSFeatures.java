package mchorse.bbs_mod;

/**
 * Compile-time feature gates for unfinished or optional UI/surfaces.
 */
public final class BBSFeatures
{
    /**
     * Form-editor {@code ModelForm} IK tab ({@code UIModelIKFormPanel}).
     *
     * <p>Off until roadmap Block I lands a FS-coherent IK / model suite. Keeps the
     * panel class on disk without exposing the buggy surface in the form editor.
     * See {@code docs/plans/form-editor-dual-sidebar-plan.md}.
     */
    public static final boolean MODEL_FORM_IK_UI = false;

    /**
     * Form-editor {@code ModelForm} Physics Chains tab ({@code UIModelPhysicsFormPanel}).
     *
     * <p>Off with the IK gate for now — same unfinished model-suite surface; will
     * return with Block I / secondary-physics work. Panel source stays on disk.
     */
    public static final boolean MODEL_FORM_PHYSICS_UI = false;

    private BBSFeatures()
    {}
}
