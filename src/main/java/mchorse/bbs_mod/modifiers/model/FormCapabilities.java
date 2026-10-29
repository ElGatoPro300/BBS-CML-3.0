package mchorse.bbs_mod.modifiers.model;

import java.util.Collections;
import java.util.Set;

/**
 * Domain-only snapshot of what a form can host (picker / scope gates).
 * Built on the client via {@code FormCapabilitiesBuilder}; never imports engine types.
 */
public final class FormCapabilities
{
    public static final FormCapabilities EMPTY = new FormCapabilities("", false, false, Collections.emptySet());

    /** Registry id of the particle form: no rig, no solid geometry, no copies of itself. */
    public static final String PARTICLE_FORM_TYPE_ID = "bbs:particle";

    public final String formTypeId;
    public final boolean hasBoneRig;
    public final boolean hasBodyParts;
    public final Set<String> limbsWithGeometry;

    public FormCapabilities(String formTypeId, boolean hasBoneRig, boolean hasBodyParts, Set<String> limbsWithGeometry)
    {
        this.formTypeId = formTypeId == null ? "" : formTypeId;
        this.hasBoneRig = hasBoneRig;
        this.hasBodyParts = hasBodyParts;
        this.limbsWithGeometry = limbsWithGeometry == null
            ? Collections.emptySet()
            : Collections.unmodifiableSet(limbsWithGeometry);
    }
}
