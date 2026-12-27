package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;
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
    /** The most parts a block of something flat is cut into over a surface: it has corners where the faces of the limb have none, and has to turn where they do. */
    static final int FINE = 64;

    private final GeometryChain chain;
    private final Matrix4f toLimb;
    private final Matrix4f back;
    private final GeometryPiece.Part limb;
    /** From the root of the form of the limb to the space of its box. */
    private final Matrix4f toBody;
    /** The faces of the limb as they are drawn, when all that is done to it is done to what is stuck to it too, or {@code null}. */
    private final GeometrySurface surface;
    /** The same faces, when the blocks they lose are the ones what is stuck loses, or {@code null}. */
    private final GeometrySurface holes;
    /** The faces as they were given, for the same deform with other limits. */
    private final GeometrySurface drawn;
    private final Matrix4f matrix;
    private final Matrix4f nearest;
    private final List<MeshDeform> asked;
    /** The bones it was asked about, as the deforms of the limb see them: they are asked edge by edge, and one edge can be of two. */
    private final Map<BoneDeform, BoneDeform> seen = new IdentityHashMap<>();
    private final Map<BoneDeform, GeometrySurface.Under> under = new IdentityHashMap<>();

    /**
     * The blocks of the limb under something, in the space of the faces of that.
     *
     * @param toRoot from there to the root of the form of the limb
     * @param box    the one of the limb, which is another one with each angle of its joint
     */
    private record Stuck(GeometrySurface.Under under, Matrix4f toRoot, Matrix4f back, AABB box) implements HoleSource.Under
    {
        @Override
        public GeometryBlock of(GeometryBlock block)
        {
            GeometryBlock found = this.under.blockAt(this.toRoot.transformPosition(block.centre(), new Vector3f()));

            if (found == null)
            {
                return null;
            }

            this.back.transformPosition(found.centre());
            this.back.transformDirection(found.normal());

            return found;
        }

        @Override
        public GeometryKey key()
        {
            return new GeometryKey().add(this.under.blocksKey()).add(this.box);
        }
    }

    /**
     * @param chain  what is done to the limb
     * @param toLimb from the root of the body part to the one of the form it hangs from, as they are placed
     * @param limb   the faces of the limb, for what is stuck to them, or {@code null} when it has none, or nothing is
     * @param surface those faces as they are drawn, or {@code null} when that is not known
     * @return the deform, or {@code null} when the body part is flattened and there is no way back
     */
    public static CarriedDeform of(GeometryChain chain, Matrix4f toLimb, GeometryPiece.Part limb, GeometrySurface surface)
    {
        Matrix4f back = new Matrix4f(toLimb).invert();

        return back.isFinite() ? new CarriedDeform(chain, new Matrix4f(toLimb), back, limb, surface) : null;
    }

    private CarriedDeform(GeometryChain chain, Matrix4f toLimb, Matrix4f back, GeometryPiece.Part limb, GeometrySurface surface)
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

        boolean sticks = this.asked.size() == chain.deforms().size() && this.asked.stream().allMatch(MeshDeform::sticks);

        List<MeshDeform> choosing = this.asked.stream().filter(MeshDeform::choosesBlocks).toList();
        GeometrySurface drawn = known && surface != null && !surface.isEmpty() ? surface : null;

        this.surface = sticks ? drawn : null;
        this.holes = !choosing.isEmpty() && choosing.stream().allMatch(MeshDeform::sticksBlocks) ? drawn : null;
        this.drawn = drawn;
    }

    private static float[] corners(GeometryPiece.Part body)
    {
        float[] corners = new float[24];
        Vector3f corner = new Vector3f();

        for (int i = 0; i < corners.length; i++)
        {
            corners[i] = body.corner(i / 3, corner).get(i % 3);
        }

        return corners;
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

    /** The faces that can be under a bone of the body part, for all that is asked about it. */
    private GeometrySurface.Under underOf(BoneDeform there)
    {
        return this.under.computeIfAbsent(there, (key) -> this.drawn.under(corners(key.body())));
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
        return this.asked.isEmpty() ? this : new CarriedDeform(this.chain.grained(grain), this.toLimb, this.back, this.limb, this.drawn);
    }

    @Override
    public int cuts(GeometryEdge edge, BoneDeform bone)
    {
        int most = this.shapeCuts(edge, bone);

        for (MeshDeform deform : this.asked)
        {
            most = this.holes != null && deform.choosesBlocks() ? Math.max(most, deform.blocks(edge) * HoleSource.PARTS) : most;
        }

        return most;
    }

    @Override
    public int shapeCuts(GeometryEdge edge, BoneDeform bone)
    {
        BoneDeform there = this.there(bone);
        int most = 1;

        for (MeshDeform deform : this.asked)
        {
            most = Math.max(most, deform.shapeCuts(edge, there));
        }

        return most;
    }

    @Override
    public int mostParts()
    {
        return this.surface == null && this.holes == null ? this.asked.stream().mapToInt(MeshDeform::mostParts).max().orElse(GeometryMesh.MAX_PARTS) : FINE;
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

        if (this.surface == null)
        {
            GeometryDriver.run(points.as(this.there(points.deform())), this.chain);
        }
        else
        {
            this.follow(points);
        }

        GeometryDriver.transform(points.positions(), this.back);
    }

    /**
     * Each point goes with the one of the surface it is over, turned as the limb is there. It is never further from it than it was: something that is a little in front of a face that gets longer
     * would move away, and it would be seen when the face is almost on its side.
     */
    private void follow(GeometryPoints points)
    {
        float[] positions = points.positions();
        float[] over = positions.clone();
        BoneDeform there = this.there(points.deform());
        float[] now = this.underOf(there).follow(over);
        float[] both = Arrays.copyOf(positions, positions.length * 2);
        Vector3f away = new Vector3f();

        System.arraycopy(over, 0, both, positions.length, over.length);

        /* A point and the one it is over are in the same place of the patterns: thin strands change in the little there is between them */
        BoneDeform limb = there.limb();
        float[] rests = new float[both.length];

        for (int i = 0; i < over.length; i += 3)
        {
            limb.rest(away.set(over[i], over[i + 1], over[i + 2]), null);

            for (int axis = 0; axis < 3; axis++)
            {
                rests[i + axis] = away.get(axis);
                rests[over.length + i + axis] = away.get(axis);
            }
        }

        GeometryDriver.run(new GeometryPoints(points.bone(), both, null, limb, rests), this.chain);

        for (int i = 0; i < positions.length; i += 3)
        {
            int at = positions.length + i;
            float most = away.set(positions[i] - over[i], positions[i + 1] - over[i + 1], positions[i + 2] - over[i + 2]).length();

            away.set(both[i] - both[at], both[i + 1] - both[at + 1], both[i + 2] - both[at + 2]);
            away.mul(Math.min(1F, most / Math.max(away.length(), Float.MIN_NORMAL)));

            positions[i] = now[i] + away.x;
            positions[i + 1] = now[i + 1] + away.y;
            positions[i + 2] = now[i + 2] + away.z;
        }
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

        /* Each part is there or not as what is under it */
        if (this.holes != null)
        {
            return most;
        }

        for (MeshDeform deform : this.asked)
        {
            most = deform.choosesBlocks() ? Math.max(most, deform.blocks(edge)) : most;
        }

        return most;
    }

    @Override
    public GeometryKey pattern(BoneDeform bone)
    {
        if (this.holes != null)
        {
            return this.holes.pattern(new Matrix4f(this.toLimb).mul(bone.toRoot()));
        }

        BoneDeform there = this.there(bone);
        GeometryKey all = new GeometryKey();

        for (MeshDeform deform : this.asked)
        {
            GeometryKey pattern = deform.choosesBlocks() ? deform.pattern(there) : null;

            if (deform.choosesBlocks() && pattern == null)
            {
                return null;
            }

            all = pattern == null ? all : all.add(pattern);
        }

        return all;
    }

    @Override
    public boolean keeps(GeometryBlock block, BoneDeform bone)
    {
        BoneDeform there = this.there(bone);

        if (this.holes != null)
        {
            return this.underOf(there).isDrawn(there.toRoot().transformPosition(block.centre(), new Vector3f()));
        }

        for (MeshDeform deform : this.asked)
        {
            if (deform.choosesBlocks() && !deform.keeps(block, there))
            {
                return false;
            }
        }

        return true;
    }

    /** What is stuck to some faces goes by the blocks of those; the rest has its own, as if it was one more limb of the other form. */
    @Override
    public boolean addHoles(BoneDeform bone, boolean bent, List<HoleSource> out)
    {
        BoneDeform there = this.there(bone);
        GeometrySurface.Under under = this.holes == null ? null : this.underOf(there);

        if (under != null && !under.hasBlocks())
        {
            return false;
        }

        HoleSource.Under blocks = under == null ? null : new Stuck(under, there.toRoot(), new Matrix4f(there.toRoot()).invert(), this.limb.box());

        for (MeshDeform deform : this.asked)
        {
            if (!deform.choosesBlocks())
            {
                continue;
            }

            if (deform.holes() == null)
            {
                return false;
            }

            out.add(blocks == null ? HoleSource.of(deform.holes(), there, bent, null) : HoleSource.of(deform.holes(), there.limb(), true, blocks));
        }

        return true;
    }

    @Override
    public GeometryDeform shape()
    {
        GeometryChain shape = this.chain.each((deform) -> deform instanceof MeshDeform mesh && mesh.choosesBlocks() ? mesh.shape() : deform);

        return shape == null ? null : new CarriedDeform(shape, this.toLimb, this.back, this.limb, this.drawn);
    }

    @Override
    public void key(GeometryKey key)
    {
        key.add(this.toLimb).add(this.limb != null).add(this.surface != null).add(this.holes != null);

        if (this.surface != null || this.holes != null)
        {
            key.add(this.drawn.key());
        }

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
