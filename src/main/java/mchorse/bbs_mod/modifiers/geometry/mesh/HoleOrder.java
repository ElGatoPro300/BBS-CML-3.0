package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;

import java.util.ArrayList;
import java.util.List;

/**
 * In which order the blocks of something are left out by all that is done to it. With one dissolve it is the order of that, and how many are gone is told apart. With several (a form that smears by
 * itself on another one that does) each one has its own order: a block goes with the first of them, and how many each one has out is part of the order. Zero-UI.
 */
public final class HoleOrder
{
    private final List<OrderedHoles> holes;
    private final BoneDeform bone;
    private final GeometryKey key;

    /** @return {@code null} when no blocks are left out, or some of them are others in each pose */
    public static HoleOrder of(BoneDeform bone)
    {
        /* Something that hangs from a limb goes back with its joint, which only the pose tells */
        if (bone.body().rest() != null)
        {
            return null;
        }

        List<OrderedHoles> holes = new ArrayList<>();
        GeometryKey key = new GeometryKey().add(GeometryDetail.times());

        for (GeometryDeform deform : bone.chain().deforms())
        {
            if (!(deform instanceof MeshDeform mesh) || !mesh.choosesBlocks())
            {
                continue;
            }

            GeometryKey order = mesh instanceof OrderedHoles ordered ? ordered.orderKey(bone) : null;

            if (order == null)
            {
                return null;
            }

            holes.add((OrderedHoles) mesh);
            key.add(order);
        }

        return holes.isEmpty() ? null : new HoleOrder(holes, bone, key);
    }

    private HoleOrder(List<OrderedHoles> holes, BoneDeform bone, GeometryKey key)
    {
        this.holes = holes;
        this.bone = bone;
        this.key = key;

        if (this.isJoined())
        {
            holes.forEach((each) -> key.add(each.amount()));
        }
    }

    private boolean isJoined()
    {
        return this.holes.size() > 1;
    }

    /** What the order depends on: with the same one, the picture of it is the same. */
    public GeometryKey key()
    {
        return this.key;
    }

    /** A block is gone when this is more than its order. */
    public float amount()
    {
        return this.isJoined() ? 1F : this.holes.get(0).amount();
    }

    float of(GeometryBlock block)
    {
        if (!this.isJoined())
        {
            return this.holes.get(0).order(block, this.bone);
        }

        float first = 1F;

        for (OrderedHoles each : this.holes)
        {
            first = each.amount() > 0F ? Math.min(first, each.order(block, this.bone) / each.amount()) : first;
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
}
