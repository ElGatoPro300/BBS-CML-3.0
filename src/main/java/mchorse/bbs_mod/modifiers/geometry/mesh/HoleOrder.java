package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * In which order the blocks of something are left out by all that is done to it. When all of it goes by the same order (the end of a smear, and a copy of it that dissolves), how many are gone is told
 * apart ({@link #amounts}). With several (a form that smears by itself on another one that does) each one has its own order: a block goes with the first of them, and how many each one has out is part
 * of the order. Zero-UI.
 */
public final class HoleOrder
{
    private final List<HoleSource> sources;
    private final GeometryKey key;
    private final boolean joined;
    private GeometryKey jointed;
    /** The last ones that were asked for: all the passes of a draw ask for the same. */
    private HoleBox box;
    private HoleAmounts amounts;

    /** @return {@code null} when no blocks are left out. The faces are given as the joint of their bone has them */
    public static HoleOrder of(BoneDeform bone)
    {
        return of(bone, true);
    }

    /** @param bent whether the faces are given as the joint of their bone has them, and not with it straight */
    static HoleOrder of(BoneDeform bone, boolean bent)
    {
        List<HoleSource> sources = new ArrayList<>();
        GeometryKey first = null;
        GeometryKey key = new GeometryKey().add(GeometryDetail.times());
        boolean joined = false;

        for (GeometryDeform deform : bone.chain().deforms())
        {
            if (deform instanceof MeshDeform mesh && mesh.choosesBlocks())
            {
                mesh.addHoles(bone, bent, sources);
            }
        }

        for (HoleSource source : sources)
        {
            GeometryKey order = source.key();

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

        return sources.isEmpty() ? null : new HoleOrder(sources, key, joined);
    }

    /**
     * @param shell where the edges are around their bone, or {@code null} when they are its own
     * @param most  the most there can be along one
     * @return how many blocks there are along each edge of a mesh
     */
    static int[] along(GeometryMesh mesh, HoleOrder order, ShellSpace shell, int most)
    {
        return mesh.edges().stream().mapToInt((edge) -> Math.min(order.blocks(shell == null ? edge : shell.inside(edge)), most)).toArray();
    }

    private HoleOrder(List<HoleSource> sources, GeometryKey key, boolean joined)
    {
        this.sources = sources;
        this.key = key;
        this.joined = joined;

        for (HoleSource each : joined ? sources : List.<HoleSource>of())
        {
            key.add(each.holes().amount());

            if (!each.holes().isEven())
            {
                /* How many are gone is part of the order, and here it is another one in each pose */
                key.add(each.bone().key());
            }
        }

        key.add(this.isPlaced());
    }

    /** What the order depends on: with the same one, the picture of some faces is the same. */
    public GeometryKey key()
    {
        if (this.jointed == null)
        {
            this.jointed = new GeometryKey().add(this.key);

            for (HoleSource each : this.sources)
            {
                GeometryKey joint = each.joint();

                this.jointed = joint == null ? this.jointed : this.jointed.add(joint);
            }
        }

        return this.jointed;
    }

    /** The same without how the joints have the faces, for who knows where each place of them is without that ({@link #straight}). */
    GeometryKey pattern()
    {
        return this.key;
    }

    /** @return some places of the faces, three numbers for each one, and after them where they are with each joint that bends them straight */
    float[] straight(float[] places)
    {
        int bent = (int) this.sources.stream().filter((each) -> each.joint() != null).count();
        float[] all = Arrays.copyOf(places, places.length * (bent + 1));
        Vector3f place = new Vector3f();
        int at = places.length;

        for (HoleSource each : bent == 0 ? List.<HoleSource>of() : this.sources)
        {
            for (int i = 0; each.joint() != null && i < places.length; i += 3, at += 3)
            {
                each.straighten(place.set(places[i], places[i + 1], places[i + 2]), null);
                all[at] = place.x;
                all[at + 1] = place.y;
                all[at + 2] = place.z;
            }
        }

        return all;
    }

    /** Whether as many blocks are gone as in another one, wherever they are. */
    public boolean isAsMany(HoleOrder other)
    {
        return !this.isPlaced() && !other.isPlaced() && this.even() == other.even();
    }

    /** How many are gone everywhere. */
    private float even()
    {
        float even = this.joined ? 1F : 0F;

        for (HoleSource each : this.sources)
        {
            even = !this.joined && each.holes().isEven() ? Math.max(even, each.holes().amount()) : even;
        }

        return even;
    }

    /** Whether it has to be known where each block is, as not as many are gone everywhere. */
    public boolean isPlaced()
    {
        return !this.joined && this.sources.stream().anyMatch((each) -> !each.holes().isEven());
    }

    /** Whether the blocks are the ones of what the faces are stuck to. */
    boolean isStuck()
    {
        return this.sources.stream().anyMatch((each) -> each.under() != null);
    }

    /** The box of what the places of the blocks are on. */
    AABB body()
    {
        return this.sources.get(0).bone().body().box();
    }

    /** Where a block is on the body, with its joint straight. */
    Vector3f placeOf(GeometryBlock block, Vector3f dest)
    {
        GeometryBlock straight = this.sources.get(0).straight(block);

        return straight == null ? dest.zero() : this.sources.get(0).place(straight, dest);
    }

    /** Whether a place of the faces is in a box of the body. */
    boolean isIn(HoleBox box, Vector3f place)
    {
        this.sources.get(0).straighten(place, null);

        return box.has(place.x, place.y, place.z);
    }

    float of(GeometryBlock block)
    {
        if (!this.joined)
        {
            GeometryBlock straight = this.sources.get(0).straight(block);

            return straight == null ? 1F : this.sources.get(0).order(straight);
        }

        float first = 1F;

        for (HoleSource each : this.sources)
        {
            GeometryBlock straight = each.straight(block);
            float gone = straight == null ? 0F : each.goneAt(each.place(straight, new Vector3f()));

            first = gone > 0F ? Math.min(first, each.order(straight) / gone) : first;
        }

        return first;
    }

    /** How many blocks there are along an edge. */
    int blocks(GeometryEdge edge)
    {
        int most = 0;

        for (HoleSource each : this.sources)
        {
            most = Math.max(most, each.blocks(edge));
        }

        return most;
    }

    /**
     * A block is gone when how many are gone there is more than its order.
     *
     * @param box the one of the picture they are for
     */
    public HoleAmounts amounts(HoleBox box)
    {
        if (this.amounts == null || !box.equals(this.box))
        {
            this.box = box;
            this.amounts = this.joined ? HoleAmounts.BAKED : this.measure(box);
        }

        return this.amounts;
    }

    private HoleAmounts measure(HoleBox box)
    {
        List<HoleSource> uneven = this.sources.stream().filter((each) -> !each.holes().isEven()).toList();
        float even = this.even();

        if (uneven.isEmpty())
        {
            return new HoleAmounts(even, 0F, null);
        }

        float[] grid = new float[HoleAmounts.COUNT];
        Vector3f point = new Vector3f();
        float last = HoleAmounts.SIDE - 1F;

        for (int i = 0; i < grid.length; i++)
        {
            box.at(i % HoleAmounts.SIDE / last, i / HoleAmounts.SIDE % HoleAmounts.SIDE / last, i / HoleAmounts.SIDE / HoleAmounts.SIDE / last, point);
            grid[i] = Float.NEGATIVE_INFINITY;

            /* Only one of them can be left to go on over the most, which is straighter */
            for (HoleSource each : uneven)
            {
                grid[i] = Math.max(grid[i], uneven.size() == 1 ? each.holes().amountAt(each.pose(new Vector3f(point))) : each.goneAt(point));
            }
        }

        return new HoleAmounts(even, uneven.size() == 1 ? uneven.get(0).holes().amount() : 1F, grid);
    }
}
