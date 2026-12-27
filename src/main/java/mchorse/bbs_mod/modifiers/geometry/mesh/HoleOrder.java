package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * In which order the blocks of something are left out by all that is done to it. When all of it goes by the same order (the end of a smear, and a copy of it that dissolves), how many are gone is told
 * apart ({@link #amounts}). With several (a form that smears by itself on another one that does) each one has its own order: a block goes with the first of them, and how many each one has out is part
 * of the order. Zero-UI.
 */
public final class HoleOrder
{
    private final List<OrderedHoles> holes;
    private final BoneDeform bone;
    private final GeometryKey key;
    private final boolean joined;
    /** From the space of the faces to the one of the body. */
    private final Matrix4f toBody;
    /** The last ones that were asked for: all the passes of a draw ask for the same. */
    private HolePicture picture;
    private HoleAmounts amounts;

    /** @return {@code null} when no blocks are left out, or which ones they are cannot be told by an order */
    public static HoleOrder of(BoneDeform bone)
    {
        /* Something that hangs from a limb goes back with its joint, which only the pose tells */
        return bone.body().rest() == null ? ofStraight(bone) : null;
    }

    /** The same for who gives the faces with the joint of their bone straight. */
    static HoleOrder ofStraight(BoneDeform bone)
    {
        List<OrderedHoles> holes = new ArrayList<>();
        GeometryKey first = null;
        GeometryKey key = new GeometryKey().add(GeometryDetail.times());
        boolean joined = false;

        for (GeometryDeform deform : bone.chain().deforms())
        {
            if (!(deform instanceof MeshDeform mesh) || !mesh.choosesBlocks())
            {
                continue;
            }

            OrderedHoles ordered = mesh.holes();
            GeometryKey order = ordered == null ? null : ordered.orderKey(bone);

            if (order == null)
            {
                return null;
            }

            holes.add(ordered);

            if (first == null)
            {
                first = order;
                key.add(order);
            }
            else if (!first.equals(order))
            {
                joined = true;
                key.add(order);
            }
        }

        return holes.isEmpty() ? null : new HoleOrder(holes, bone, key, joined);
    }

    private HoleOrder(List<OrderedHoles> holes, BoneDeform bone, GeometryKey key, boolean joined)
    {
        this.holes = holes;
        this.bone = bone;
        this.key = key;
        this.joined = joined;
        this.toBody = new Matrix4f(bone.toBody()).mul(bone.toRoot());

        for (OrderedHoles each : joined ? holes : List.<OrderedHoles>of())
        {
            key.add(each.amount());

            if (!each.isEven())
            {
                /* How many are gone is part of the order, and here it is another one in each pose */
                key.add(bone.key());
            }
        }

        key.add(this.isPlaced());
    }

    /** What the order depends on: with the same one, the picture of it is the same. */
    public GeometryKey key()
    {
        return this.key;
    }

    /** Whether it has to be known where each block is, as not as many are gone everywhere. */
    boolean isPlaced()
    {
        return !this.joined && this.holes.stream().anyMatch((each) -> !each.isEven());
    }

    /** Where a block is on the body, with its joint straight. */
    Vector3f placeOf(GeometryBlock block, Vector3f dest)
    {
        return this.toBody.transformPosition(block.centre(), dest);
    }

    /** Takes a place on the body with its joint straight to where it is now, in the space of the root of the form. It is changed in place. */
    private Vector3f pose(Vector3f place)
    {
        GeometryPiece.Part body = this.bone.body();

        if (body.rest() != null)
        {
            body.rest().undo(place);
        }

        return body.matrix().transformPosition(place);
    }

    float of(GeometryBlock block)
    {
        GeometryBlock.Rest rest = new GeometryBlock.Rest(this.placeOf(block, new Vector3f()), this.toBody.transformDirection(block.normal(), new Vector3f()));
        GeometryBlock straight = new GeometryBlock(block.bone(), block.piece(), block.face(), block.row(), block.column(), block.centre(), block.normal(), rest);

        if (!this.joined)
        {
            return this.holes.get(0).order(straight, this.bone);
        }

        float first = 1F;

        for (OrderedHoles each : this.holes)
        {
            float gone = each.isEven() ? each.amount() : Math.min(each.amount(), each.amountAt(this.pose(this.placeOf(block, new Vector3f()))));

            first = gone > 0F ? Math.min(first, each.order(straight, this.bone) / gone) : first;
        }

        return first;
    }

    /** How many blocks there are along an edge. */
    int blocks(GeometryEdge edge)
    {
        int most = 0;

        for (OrderedHoles each : this.holes)
        {
            most = Math.max(most, each.blocks(edge));
        }

        return most;
    }

    /** @param picture the one of this order: a block is gone when how many are gone there is more than its order */
    public HoleAmounts amounts(HolePicture picture)
    {
        if (this.amounts == null || this.picture != picture)
        {
            this.picture = picture;
            this.amounts = this.joined ? new HoleAmounts(1F, 0F, null) : this.measure(picture);
        }

        return this.amounts;
    }

    private HoleAmounts measure(HolePicture picture)
    {
        List<OrderedHoles> uneven = this.holes.stream().filter((each) -> !each.isEven()).toList();
        float even = 0F;

        for (OrderedHoles each : this.holes)
        {
            even = each.isEven() ? Math.max(even, each.amount()) : even;
        }

        if (uneven.isEmpty())
        {
            return new HoleAmounts(even, 0F, null);
        }

        float[] grid = new float[HoleAmounts.COUNT];
        Vector3f point = new Vector3f();
        float last = HoleAmounts.SIDE - 1F;

        for (int i = 0; i < grid.length; i++)
        {
            picture.at(i % HoleAmounts.SIDE / last, i / HoleAmounts.SIDE % HoleAmounts.SIDE / last, i / HoleAmounts.SIDE / HoleAmounts.SIDE / last, point);
            this.pose(point);
            grid[i] = Float.NEGATIVE_INFINITY;

            /* Only one of them can be left to go on over the most, which is straighter */
            for (OrderedHoles each : uneven)
            {
                grid[i] = Math.max(grid[i], uneven.size() == 1 ? each.amountAt(point) : Math.min(each.amount(), each.amountAt(point)));
            }
        }

        return new HoleAmounts(even, uneven.size() == 1 ? uneven.get(0).amount() : 1F, grid);
    }
}
