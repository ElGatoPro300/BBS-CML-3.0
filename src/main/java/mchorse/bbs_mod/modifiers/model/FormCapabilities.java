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

    /** Registry id of the model form. */
    public static final String MODEL_FORM_TYPE_ID = "bbs:model";

    /** Registry id of the particle form: no rig, no solid geometry, no copies of itself. */
    public static final String PARTICLE_FORM_TYPE_ID = "bbs:particle";

    /** Registry ids of the forms that have no body of their own to outline: the particles of the game, the trail and the anchor. */
    public static final String VANILLA_PARTICLE_FORM_TYPE_ID = "bbs:vanilla_particles";
    public static final String TRAIL_FORM_TYPE_ID = "bbs:trail";
    public static final String ANCHOR_FORM_TYPE_ID = "bbs:anchor";
    public static final String LIGHT_FORM_TYPE_ID = "bbs:light";
    public static final String PARTICLE_GROUP_FORM_TYPE_ID = "bbs:particle_group";
    public static final String PARTICLE_STREAM_FORM_TYPE_ID = "bbs:particle_stream";

    private static final Set<String> BODILESS = Set.of(
        PARTICLE_FORM_TYPE_ID, VANILLA_PARTICLE_FORM_TYPE_ID, PARTICLE_GROUP_FORM_TYPE_ID, PARTICLE_STREAM_FORM_TYPE_ID,
        TRAIL_FORM_TYPE_ID, ANCHOR_FORM_TYPE_ID, LIGHT_FORM_TYPE_ID
    );

    public final String formTypeId;
    public final boolean hasBoneRig;
    public final boolean hasBodyParts;
    public final Set<String> limbsWithGeometry;
    /** Whether the form itself draws with a texture of its own. */
    public final boolean hasTexture;
    /** Whether the form itself draws boxes, which have edges that can be rounded. */
    public final boolean hasBoxes;
    private final boolean empty;

    public FormCapabilities(String formTypeId, boolean hasBoneRig, boolean hasBodyParts, Set<String> limbsWithGeometry)
    {
        this(formTypeId, hasBoneRig, hasBodyParts, limbsWithGeometry, true);
    }

    public FormCapabilities(String formTypeId, boolean hasBoneRig, boolean hasBodyParts, Set<String> limbsWithGeometry, boolean hasTexture)
    {
        this(formTypeId, hasBoneRig, hasBodyParts, limbsWithGeometry, hasTexture, false);
    }

    /** @param empty whether the form shows nothing the way it is set, although its type can have a body */
    public FormCapabilities(String formTypeId, boolean hasBoneRig, boolean hasBodyParts, Set<String> limbsWithGeometry, boolean hasTexture, boolean empty)
    {
        this(formTypeId, hasBoneRig, hasBodyParts, limbsWithGeometry, hasTexture, empty, true);
    }

    /** @param hasBoxes whether the form itself draws boxes, which have edges that can be rounded */
    public FormCapabilities(String formTypeId, boolean hasBoneRig, boolean hasBodyParts, Set<String> limbsWithGeometry, boolean hasTexture, boolean empty, boolean hasBoxes)
    {
        this.hasBoxes = hasBoxes;
        this.empty = empty;
        this.hasTexture = hasTexture;
        this.formTypeId = formTypeId == null ? "" : formTypeId;
        this.hasBoneRig = hasBoneRig;
        this.hasBodyParts = hasBodyParts;
        this.limbsWithGeometry = limbsWithGeometry == null
            ? Collections.emptySet()
            : Collections.unmodifiableSet(limbsWithGeometry);
    }

    /** Whether the form draws a body of its own, and not only particles, a light or what hangs from it. */
    public boolean hasBody()
    {
        return !this.empty && !BODILESS.contains(this.formTypeId);
    }
}
