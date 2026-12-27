package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryEffect;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryBlock;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryEdge;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.MeshDeform;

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
    private record Holes(SmearDissolve dissolve, boolean sticks) implements MeshDeform
    {
        /** Nothing is moved. It is never changed. */
        private static final Matrix4f STILL = new Matrix4f();

        @Override
        public Matrix4f matrix()
        {
            return STILL;
        }

        @Override
        public boolean choosesBlocks()
        {
            return true;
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
        public GeometryKey pattern(BoneDeform bone)
        {
            BoneDeform on = this.sticks && bone.limb() != null ? bone.limb() : bone;

            if (on != bone && on.body().rest() != null)
            {
                return null;
            }

            GeometryKey pattern = new GeometryKey().add(new Matrix4f(on.toBody()).mul(on.toRoot())).add(on.body().box()).add(this.sticks);

            this.dissolve.key(pattern);

            return pattern;
        }

        @Override
        public boolean keeps(GeometryBlock block, BoneDeform bone)
        {
            return this.dissolve.keeps(block, bone, this.sticks, this.dissolve.amount());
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
