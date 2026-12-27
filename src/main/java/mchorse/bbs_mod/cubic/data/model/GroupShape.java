package mchorse.bbs_mod.cubic.data.model;

import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoledFaces;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What changes the shape of a limb when it is drawn, on top of its pose: it goes after the matrices of the limb, and neither its children nor what asks
 * where the limb is (the gizmos, the anchors, the picking) see it. It is read and never changed.
 *
 * @param position for its points, in the space of its faces (blocks)
 * @param normal   for its normals, which do not keep their length
 * @param faces    what is done to its faces before that, point by point, or {@code null}
 * @param skin     what the limb is drawn with, for {@code faces} to be done only to the ones that can be seen
 * @param holed    the same as {@code faces} for a draw that leaves out the holes by itself, or {@code null} when it cannot
 */
public record GroupShape(Matrix4f position, Matrix3f normal, BoneDeform faces, LimbSkin skin, HoledFaces holed)
{
    /**
     * @param chain    what is done to the limb, or {@code null}
     * @param position from the space of its faces to the root, as it is drawn
     * @param normal   the same for its normals
     * @param body     its faces, as they were measured
     * @param skin     what it is drawn with
     * @param apart    whether the holes can be left out when it is drawn
     * @return the shape, or {@code null} for nothing
     */
    public static GroupShape of(GeometryChain chain, Matrix4f position, Matrix3f normal, GeometryPiece.Part body, LimbSkin skin, boolean apart)
    {
        BoneDeform faces = BoneDeform.of(chain, position, body);
        GroupShape shape = chain == null || chain.matrix() == null ? null : of(chain.matrix(), position, normal);

        if (faces == null)
        {
            return shape;
        }

        HoledFaces holed = apart ? HoledFaces.of(faces) : null;

        return shape == null ? new GroupShape(new Matrix4f(), new Matrix3f(), faces, skin, holed) : new GroupShape(shape.position, shape.normal, faces, skin, holed);
    }

    /**
     * @param deform   what is done to the limb, in the space of the root of the model
     * @param position from the space of its faces to the root, as it is drawn
     * @param normal   the same for its normals
     * @return the shape, or {@code null} for a limb that is flattened to nothing, which has no way back
     */
    public static GroupShape of(Matrix4f deform, Matrix4f position, Matrix3f normal)
    {
        Matrix4f shape = new Matrix4f(position).invert().mul(deform).mul(position);
        Matrix3f turn = new Matrix3f(normal).invert().mul(deform.normal(new Matrix3f())).mul(normal);

        return shape.isFinite() && turn.isFinite() ? new GroupShape(shape, turn) : null;
    }

    public GroupShape(Matrix4f position, Matrix3f normal)
    {
        this(position, normal, null, LimbSkin.UNKNOWN, null);
    }

    /**
     * The shape for a shell that goes around the limb: it is as far from its faces as if they had not been stretched, or an outline would get as thick as the
     * limb gets long.
     *
     * @param box      the box of the limb, in the space of its faces
     * @param distance how far from it the shell is, in blocks
     */
    public GroupShape around(AABB box, float distance)
    {
        Matrix3f planes = this.position.normal(new Matrix3f());
        Vector3f half = new Vector3f((float) box.w, (float) box.h, (float) box.d).mul(0.5F);
        Vector3f centre = new Vector3f((float) box.x, (float) box.y, (float) box.z).add(half);
        Vector3f scale = new Vector3f();
        Vector3f plane = new Vector3f();

        for (int axis = 0; axis < 3; axis++)
        {
            /* What a block across the two faces of this axis measures now is one between the length of their plane */
            float side = half.get(axis);

            scale.setComponent(axis, (side + distance * planes.getColumn(axis, plane).length()) / (side + distance));
        }

        Matrix4f shell = new Matrix4f(this.position).translate(centre).scale(scale).translate(centre.negate());

        return shell.isFinite() ? new GroupShape(shell, this.normal, this.faces, this.skin, this.holed) : this;
    }
}
