package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryEffect;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryBlock;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryEdge;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.OrderedHoles;

import org.joml.Matrix4f;

/**
 * Leaves out blocks of all that a copy of a Smear Frames shows, and not only of the end of its smear: also where nothing moves, or where the smear does not reach. They are the ones
 * {@link SmearTip} would leave out, so the two add up and each copy loses the blocks of the one before and some more. Zero-UI.
 *
 * @param dissolve how many of them, and how big
 * @param sticks   whether what hangs from a limb loses the blocks the limb has there
 */
record SmearCopyDissolve(SmearDissolve dissolve, boolean sticks) implements GeometryEffect
{
    private record Holes(SmearDissolve dissolve, boolean sticks) implements OrderedHoles
    {
        @Override
        public float amount()
        {
            return this.dissolve.amount();
        }

        @Override
        public boolean sticksBlocks()
        {
            return this.sticks;
        }

        @Override
        public int blocks(GeometryEdge edge)
        {
            return this.dissolve.blocks(edge);
        }

        @Override
        public float order(GeometryBlock block, BoneDeform bone)
        {
            return this.dissolve.order(block, bone, this.sticks);
        }

        @Override
        public GeometryKey orderKey(BoneDeform bone)
        {
            BoneDeform on = this.sticks && bone.limb() != null ? bone.limb() : bone;

            if (on != bone && on.body().rest() != null)
            {
                return null;
            }

            GeometryKey order = new GeometryKey().add(new Matrix4f(on.toBody()).mul(on.toRoot())).add(on.body().box()).add(this.sticks);

            this.dissolve.orderKey(order);

            return order;
        }

        @Override
        public void key(GeometryKey key)
        {
            this.dissolve.key(key);
            key.add(this.sticks);
        }
    }

    @Override
    public boolean sticksBodyParts()
    {
        return this.sticks;
    }

    /** What is not made of faces that can be cut has no blocks to lose. */
    @Override
    public GeometryDeform prepare(GeometryPiece piece, GeometryContext context)
    {
        return context.mesh() ? new Holes(this.dissolve, this.sticks) : null;
    }
}
