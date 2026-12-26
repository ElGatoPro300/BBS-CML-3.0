package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySurface;

import java.util.Collection;
import java.util.List;

/**
 * The bones of a form as it is posed in a draw, which is all the effects see of it. Whoever draws the form gives it, from the geometry it is going to
 * draw: if something rebuilt the faces before (a bevel), the boxes are the ones of the new faces and not the ones of the model. Zero-UI.
 *
 * <p>What is outside of the bones is asked for with {@link mchorse.bbs_mod.modifiers.runtime.PieceReach#FORM}: everything of a form without them, and the
 * body parts that hang from no bone, or from one the form does not have.</p>
 */
public interface GeometrySource
{
    /** The bones, in the order they are drawn; empty for a form without them. */
    Collection<String> bones();

    /** @return the bone a bone hangs from, or an empty text (or {@code null}) for one that hangs from none */
    String parent(String bone);

    /**
     * What is drawn with a bone: its own faces, and the armor and the held item that follow it. Whatever is left out of the box of its piece is moved too
     * far, and forward when it sticks out on the leading side.
     *
     * @return the parts; empty for a bone that only holds others
     */
    List<GeometryPiece.Part> parts(String bone);

    /**
     * What is seen of them: a limb that is hidden has no faces, and what it wears and holds is still drawn. Its shape is measured with all of them ({@link #parts}), for a copy that hides some
     * limbs to have the one the form had.
     */
    default List<GeometryPiece.Part> seen(String bone)
    {
        return this.parts(bone);
    }

    /** @return the faces of a bone, without what is worn or held there, or {@code null} when it has none */
    default GeometryPiece.Part faces(String bone)
    {
        List<GeometryPiece.Part> parts = this.parts(bone);

        return parts.isEmpty() ? null : parts.get(0);
    }

    /** @return the same for what is stuck to them, with its box in the space the points of the faces have at rest, as the patterns are measured there */
    default GeometryPiece.Part skin(String bone)
    {
        return this.faces(bone);
    }

    /** @return the same faces as they are going to be drawn, or {@code null} when that is not known, or they are where they were */
    default GeometrySurface surface(String bone)
    {
        return null;
    }

    /** Whether who draws the form can move its points one by one, and not only put a matrix in front of its bones. */
    default boolean hasMesh()
    {
        return false;
    }

    /**
     * How small something stuck to the surface can be, for the faces not to be cut into too many cells ({@link mchorse.bbs_mod.modifiers.geometry.mesh.GeometryGrain}). It can take a while the
     * first time, so it is only asked when there is something like that.
     *
     * @return in blocks at rest, or 0 for any size, when who draws the form has a limit of its own
     */
    default float grain()
    {
        return 0F;
    }

    /** @return the body parts that hang from a bone, as they are posed; empty when there are none */
    default List<GeometryPiece.Part> bodyParts(String bone)
    {
        return List.of();
    }
}
