package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

/**
 * What is done to a limb, done to a body part that hangs from it: its points are taken to the root of the form the limb is of, go through the deforms of the limb there, and come back. So a
 * sword follows the very same curve as the hand that holds it, whatever form it is. The deforms it carries know nothing of it. Zero-UI.
 */
public final class CarriedDeform implements MeshDeform
{
    private final GeometryChain chain;
    private final Matrix4f toLimb;
    private final Matrix4f back;
    private final GeometryPiece.Part limb;
    /** From the root of the form of the limb to the space of its box. */
    private final Matrix4f toBody;
    private final Matrix4f matrix;
    private final Matrix4f nearest;
    private final List<MeshDeform> asked;
    /** The bones it was asked about, as the deforms of the limb see them: they are asked edge by edge, and one edge can be of two. */
    private final Map<BoneDeform, BoneDeform> seen = new IdentityHashMap<>();

    /**
     * @param chain  what is done to the limb
     * @param toLimb from the root of the body part to the one of the form it hangs from, as they are placed
     * @param limb   the faces of the limb, for what is stuck to them, or {@code null} when it has none
     * @return the deform, or {@code null} when the body part is flattened and there is no way back
     */
    public static CarriedDeform of(GeometryChain chain, Matrix4f toLimb, GeometryPiece.Part limb)
    {
        Matrix4f back = new Matrix4f(toLimb).invert();

        return back.isFinite() ? new CarriedDeform(chain, new Matrix4f(toLimb), back, limb) : null;
    }

    private CarriedDeform(GeometryChain chain, Matrix4f toLimb, Matrix4f back, GeometryPiece.Part limb)
    {
        Matrix4f toBody = limb == null ? null : new Matrix4f(limb.matrix()).invert();
        boolean known = toBody != null && toBody.isFinite();

        this.chain = chain;
        this.toLimb = toLimb;
        this.back = back;
        this.limb = known ? limb : null;
        this.toBody = known ? toBody : null;
        this.matrix = this.carry(chain.matrix());
        this.nearest = this.carry(chain.nearest());
        this.asked = GeometryDriver.meshDeforms(chain);
    }

    private Matrix4f carry(Matrix4f matrix)
    {
        return matrix == null ? null : new Matrix4f(this.back).mul(matrix).mul(this.toLimb);
    }

    /** A bone of the body part as something that is in the form of the limb. */
    private BoneDeform there(BoneDeform bone)
    {
        return this.seen.computeIfAbsent(bone, (key) ->
        {
            GeometryPiece.Part body = bone.body();
            GeometryPiece.Part there = new GeometryPiece.Part(body.bone(), body.box(), new Matrix4f(this.toLimb).mul(body.matrix()), body.rest());

            Matrix4f toRoot = new Matrix4f(this.toLimb).mul(bone.toRoot());
            BoneDeform limb = this.limb == null ? null : new BoneDeform(this.chain, toRoot, this.toBody, this.limb, bone.key(), null);

            return new BoneDeform(this.chain, toRoot, new Matrix4f(bone.toBody()).mul(this.back), there, bone.key(), limb);
        });
    }

    @Override
    public Matrix4f matrix()
    {
        return this.matrix;
    }

    @Override
    public Matrix4f nearest()
    {
        return this.nearest;
    }

    @Override
    public GeometryDeform grained(DoubleSupplier grain)
    {
        return this.asked.isEmpty() ? this : new CarriedDeform(this.chain.grained(grain), this.toLimb, this.back, this.limb);
    }

    @Override
    public int cuts(GeometryEdge edge, BoneDeform bone)
    {
        BoneDeform there = this.there(bone);
        int most = 1;

        for (MeshDeform deform : this.asked)
        {
            most = Math.max(most, deform.cuts(edge, there));
        }

        return most;
    }

    @Override
    public boolean splits()
    {
        return this.asked.stream().anyMatch(MeshDeform::splits);
    }

    @Override
    public void move(GeometryPoints points)
    {
        GeometryDriver.transform(points.positions(), this.toLimb);
        GeometryDriver.run(points.as(this.there(points.deform())), this.chain);
        GeometryDriver.transform(points.positions(), this.back);
    }

    @Override
    public boolean choosesBlocks()
    {
        return this.asked.stream().anyMatch(MeshDeform::choosesBlocks);
    }

    @Override
    public int blocks(GeometryEdge edge)
    {
        int most = 0;

        for (MeshDeform deform : this.asked)
        {
            most = deform.choosesBlocks() ? Math.max(most, deform.blocks(edge)) : most;
        }

        return most;
    }

    @Override
    public boolean keeps(GeometryBlock block, BoneDeform bone)
    {
        BoneDeform there = this.there(bone);

        for (MeshDeform deform : this.asked)
        {
            if (deform.choosesBlocks() && !deform.keeps(block, there))
            {
                return false;
            }
        }

        return true;
    }

    @Override
    public void key(GeometryKey key)
    {
        key.add(this.toLimb).add(this.limb != null);

        if (this.limb != null)
        {
            AABB box = this.limb.box();

            key.add(this.limb.matrix()).add((float) box.x).add((float) box.y).add((float) box.z).add((float) box.w).add((float) box.h).add((float) box.d);
        }

        for (GeometryDeform deform : this.chain.deforms())
        {
            BoneDeform.key(key, deform, this.matrix == null);
        }
    }
}
