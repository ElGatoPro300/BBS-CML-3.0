package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * One of the things that leave blocks out of some faces, with the bone it goes by: the one of the faces, or the limb of another form that something hangs from. It is read and never changed. Zero-UI.
 *
 * @param bent   whether the faces are given as the joint of the bone has them, and not with it straight
 * @param under  what the faces are stuck to, or {@code null} when their blocks are their own
 * @param toBody from the space of the faces to the one of the body
 */
record HoleSource(OrderedHoles holes, BoneDeform bone, boolean bent, Under under, Matrix4f toBody)
{
    /** How many parts something stuck has for each block of what is under it: its edges are not where theirs are. */
    static final int PARTS = 8;

    /** The faces something is stuck to: each part of it is there or not as the block it is over. */
    interface Under
    {
        /** @return the block under the middle of another one, in the space of the faces that are stuck; {@code null} for none */
        GeometryBlock of(GeometryBlock block);

        /** What it depends on, besides where what is stuck is on the limb. */
        GeometryKey key();
    }

    static HoleSource of(OrderedHoles holes, BoneDeform bone, boolean bent, Under under)
    {
        return new HoleSource(holes, bone, bent && bone.body().rest() != null, under, new Matrix4f(bone.toBody()).mul(bone.toRoot()));
    }

    /** @return what the order depends on, besides where the joint has the faces ({@link #joint}) */
    GeometryKey key()
    {
        GeometryKey key = this.holes.orderKey(this.bone);

        return this.under == null ? key : key.add(this.under.key());
    }

    /** @return how the joint has the faces, which takes them to other places of the pattern, or {@code null} when it does not count */
    GeometryKey joint()
    {
        return this.bent ? this.bone.joint() : null;
    }

    int blocks(GeometryEdge edge)
    {
        return this.holes.blocks(edge) * (this.under == null ? 1 : PARTS);
    }

    /** @return the block with where the pattern has it; {@code null} when there is none under it */
    GeometryBlock straight(GeometryBlock block)
    {
        GeometryBlock found = this.under == null ? block : this.under.of(block);

        if (found == null || found.rest() != null)
        {
            return found;
        }

        Vector3f place = new Vector3f(found.centre());
        Vector3f normal = new Vector3f(found.normal());

        this.straighten(place, normal);

        return new GeometryBlock(found.bone(), found.piece(), found.face(), found.row(), found.column(), found.centre(), found.normal(), new GeometryBlock.Rest(place, normal));
    }

    /** Where one of {@link #straight} is on the body with its joint straight. The pattern of a skinned model is not in the same space. */
    Vector3f place(GeometryBlock straight, Vector3f dest)
    {
        this.straighten(dest.set(straight.centre()), null);

        return dest;
    }

    /**
     * Takes a place of the faces to where it is on the body with its joint straight. It is changed in place.
     *
     * @param normal where the faces look there, or {@code null}
     */
    void straighten(Vector3f place, Vector3f normal)
    {
        this.toBody.transformPosition(place);

        if (normal != null)
        {
            this.toBody.transformDirection(normal);
        }

        if (this.bent)
        {
            this.bone.body().rest().apply(place, normal);
        }
    }

    /** @param straight one of {@link #straight} */
    float order(GeometryBlock straight)
    {
        return this.holes.order(straight, this.bone);
    }

    /** Takes a place on the body with its joint straight to where it is now, in the space of the root the holes work in. It is changed in place. */
    Vector3f pose(Vector3f place)
    {
        GeometryPiece.Part body = this.bone.body();

        if (body.rest() != null)
        {
            body.rest().undo(place);
        }

        return body.matrix().transformPosition(place);
    }

    /** @return how many blocks are gone at a place on the body with its joint straight */
    float goneAt(Vector3f place)
    {
        return this.holes.isEven() ? this.holes.amount() : Math.min(this.holes.amount(), this.holes.amountAt(this.pose(new Vector3f(place))));
    }
}
