package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What the geometry modifiers do to the faces of a bone in one draw. It is read and never changed, so it goes with the pose to the draws that wait. Zero-UI.
 *
 * @param toRoot  from the space of the faces to the one of the root of the form, as the bone is posed
 * @param toBody  from the space of the root to the one of the body
 * @param body    what the faces are of: a point is on one side of it or on the other
 * @param key     everything it depends on
 * @param limb    for something that hangs from a limb, the same as if its faces were some more of that limb, for what has to be alike in both; {@code null} for the rest
 */
public record BoneDeform(GeometryChain chain, Matrix4f toRoot, Matrix4f toBody, GeometryPiece.Part body, GeometryKey key, BoneDeform limb)
{
    /**
     * @param body what the faces are of, or {@code null} when it was not measured
     * @return the deform, or {@code null} when the chain has nothing to ask of the faces, or the bone is flattened and there is no way back
     */
    public static BoneDeform of(GeometryChain chain, Matrix4f toRoot, GeometryPiece.Part body)
    {
        if (chain == null || body == null || !chain.needsMesh())
        {
            return null;
        }

        Matrix4f toFaces = new Matrix4f(toRoot).invert();

        if (!toFaces.isFinite())
        {
            return null;
        }

        Matrix4f toBody = new Matrix4f(body.matrix()).invert();
        AABB box = body.box();
        GeometryKey key = new GeometryKey().add(GeometryDetail.times()).add(toRoot).add(chain.matrix() == null).add(body.matrix())
            .add((float) box.x).add((float) box.y).add((float) box.z).add((float) box.w).add((float) box.h).add((float) box.d);

        for (GeometryDeform deform : chain.deforms())
        {
            key(key, deform, chain.matrix() == null);
        }

        return new BoneDeform(chain, new Matrix4f(toRoot), toBody.isFinite() ? toBody : toFaces, body, key, null);
    }

    /** @param moves whether some deform of its chain moves the points: what comes after it is written on them too, and so is its matrix */
    static void key(GeometryKey key, GeometryDeform deform, boolean moves)
    {
        key.add(deform.getClass().getName());

        if (deform instanceof MeshDeform mesh)
        {
            mesh.key(key);
        }

        if (moves && deform.matrix() != null)
        {
            key.add(deform.matrix());
        }
    }

    /**
     * Takes a point back to where it is on the body with nothing done to it, not even by its joint. It is the same place for the limb, what is worn over it and
     * its outline, whatever space each of them has its faces in: a pattern that goes by it falls on all of them alike, and does not run over them.
     *
     * @param point  in the space of the root of the form; it is changed in place
     * @param normal where the surface faces there, or {@code null}
     */
    public void rest(Vector3f point, Vector3f normal)
    {
        this.toBody.transformPosition(point);

        if (normal != null)
        {
            this.toBody.transformDirection(normal);
        }

        if (this.body.rest() != null)
        {
            this.body.rest().apply(point, normal);
        }
    }

    /** @return how far apart two points of the space of the faces are, in blocks: a text has its faces in pixels of the font */
    public float length(Vector3f a, Vector3f b)
    {
        Vector3f way = new Vector3f(b).sub(a);

        return this.toBody.transformDirection(this.toRoot.transformDirection(way)).length();
    }

    /**
     * What the blocks that are left out of its faces depend on ({@link MeshDeform#pattern}), all of them together.
     *
     * @return {@code null} when some change with the pose
     */
    public GeometryKey pattern()
    {
        GeometryKey all = new GeometryKey().add(GeometryDetail.times());

        for (GeometryDeform deform : this.chain.deforms())
        {
            if (deform instanceof MeshDeform mesh && mesh.choosesBlocks())
            {
                GeometryKey pattern = mesh.pattern(this);

                if (pattern == null)
                {
                    return null;
                }

                all.add(deform.getClass().getName()).add(pattern);
            }
        }

        return all;
    }

    /** Whether the faces are left the same wherever the bone is: nothing moves them, and the blocks that are left out are the ones of a pattern stuck to them. */
    public boolean isStill()
    {
        return !this.moves() && this.pattern() != null;
    }

    /**
     * What the faces are left as depends on, for who always gives the same faces: without where the bone is when that does not matter ({@link #isStill}), so a limb that moves is not worked
     * out again in each frame.
     */
    public GeometryKey still()
    {
        GeometryKey pattern = this.moves() ? null : this.pattern();

        return pattern == null ? this.key : pattern;
    }

    private static boolean isHoles(GeometryDeform deform)
    {
        return deform instanceof MeshDeform mesh && mesh.choosesBlocks() && mesh.matrix() != null && (mesh.matrix().properties() & Matrix4f.PROPERTY_IDENTITY) != 0;
    }

    /**
     * The part of it that only leaves out blocks, the same ones in every pose, for who can do that apart from moving the faces ({@link #shape}).
     *
     * @return {@code null} when there is none, or something else leaves out blocks too
     */
    public BoneDeform holes()
    {
        boolean apart = this.body.rest() == null && this.chain.deforms().stream().allMatch((deform) -> !(deform instanceof MeshDeform mesh) || !mesh.choosesBlocks() || isHoles(deform));

        return apart && this.pattern() != null ? of(this.chain.only(BoneDeform::isHoles), this.toRoot, this.body) : null;
    }

    /** @return the same without {@link #holes}, or {@code null} when nothing is left that needs the faces */
    public BoneDeform shape()
    {
        return of(this.chain.only((deform) -> !isHoles(deform)), this.toRoot, this.body);
    }

    /** Whether the points are moved. If not, only some cells are left out, and the matrix of the chain does the rest when it is drawn. */
    public boolean moves()
    {
        return this.chain.matrix() == null;
    }
}
