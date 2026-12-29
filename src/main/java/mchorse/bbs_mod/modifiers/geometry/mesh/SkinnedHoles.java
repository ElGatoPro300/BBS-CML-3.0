package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The holes of a skinned mesh, told apart from it: whoever draws it leaves out the pixels. Its faces go with many bones, and as many blocks are not gone in all of them, so each bone that loses some is a
 * group ({@link HolePicture#groupBits}). It says nothing of the pose, so all the copies of a form share it. Zero-UI.
 */
public final class SkinnedHoles
{
    /** The cuts of the mesh whose vertices are kept with their places on the picture. */
    private static final int MOST_PLACED = 4;

    private final SkinnedCutter cutter;
    private final SkinnedTiles tiles;
    private final HolePicture picture;
    /** The group of each bone, or -1 for one that loses nothing, and the one of each block. */
    private final int[] groups;
    private final int[] blockGroups;
    private final int count;
    /** The box the places of each group are told in. */
    private final HoleBox[] boxes;
    private final int[] shared;
    private final Map<SkinnedCut, Placed> placed;

    /**
     * The vertices of the mesh on the picture.
     *
     * @param spots {@link HolePicture#spot} of each one, with the group it is of
     * @param runs  the vertices of each {@link HolePicture#MOST_GROUPS} groups: the first of each run and how many there are, one after another
     */
    public record Placed(int[] spots, List<int[]> runs)
    {}

    /**
     * What a mesh loses in one draw.
     *
     * @param amounts how many of the blocks of each group are gone
     */
    public record Told(SkinnedHoles holes, List<HoleAmounts> amounts)
    {
        public HolePicture picture()
        {
            return this.holes.picture;
        }

        /** Whether as many are gone everywhere, so it does not matter which group a vertex is of. */
        public boolean isEven()
        {
            HoleAmounts first = this.amounts.get(0);

            return this.amounts.stream().allMatch((each) -> each.grid() == null && each.even() == first.even());
        }

        /** Whether no face has to be cut for it. */
        public boolean isWhole()
        {
            return this.shared() == null;
        }

        /** The faces that have to be cut besides what their shape needs, or {@code null} for none. */
        int[] shared()
        {
            return this.isEven() ? null : this.holes.shared;
        }

        /** @param cut how the faces are cut, or {@code null} when they are not */
        public Placed on(SkinnedCut cut)
        {
            return this.holes.placed.computeIfAbsent(cut == null ? this.holes.cutter.whole : cut, this.holes::place);
        }
    }

    /**
     * @param orders in which one the blocks of each bone are left out, {@code null} for one that loses nothing
     * @param toBody from the file, in blocks, to the body of each bone
     * @param last   some others of the mesh, or {@code null}: with the same tiles, the vertices are at the same places
     * @return {@code null} when there are too many blocks for a picture
     */
    static SkinnedHoles of(SkinnedCutter cutter, SkinnedTiles tiles, HoleOrder[] orders, Matrix4f[] toBody, float[] scales, float[] rest, SkinnedHoles last)
    {
        int[] groups = new int[orders.length];
        int count = 0;

        for (int bone = 0; bone < groups.length; bone++)
        {
            groups[bone] = orders[bone] == null ? -1 : count;
            count += orders[bone] == null ? 0 : 1;
        }

        float[] gone = new float[tiles.whole.blockCount()];
        Vector3f[] places = new Vector3f[gone.length];
        int[] blockGroups = new int[gone.length];
        List<List<Vector3f>> ofGroup = new ArrayList<>();
        boolean placed = false;

        for (int group = 0; group < count; group++)
        {
            ofGroup.add(new ArrayList<>());
        }

        for (int i = 0; i < gone.length; i++)
        {
            int bone = tiles.bones[i];
            HoleOrder order = bone < 0 || bone >= orders.length ? null : orders[bone];

            blockGroups[i] = order == null ? -1 : groups[bone];
            gone[i] = 1F;
            places[i] = new Vector3f();

            if (order == null)
            {
                continue;
            }

            GeometryBlock block = tiles.whole.block(i, rest, scales[bone], toBody[bone]);

            gone[i] = Math.min(1F, order.of(block));

            if (order.isPlaced())
            {
                order.placeOf(block, places[i]);
                ofGroup.get(groups[bone]).add(places[i]);
                placed = true;
            }
        }

        HoleBox[] boxes = ofGroup.stream().map((each) -> HoleBox.around(each.toArray(Vector3f[]::new))).toArray(HoleBox[]::new);

        for (int i = 0; i < places.length && placed; i++)
        {
            if (blockGroups[i] >= 0)
            {
                HoleBox box = boxes[blockGroups[i]];

                places[i] = new Vector3f(box.partOf(places[i], 0), box.partOf(places[i], 1), box.partOf(places[i], 2));
            }
        }

        HolePicture picture = last != null && last.tiles == tiles ? last.picture.with(gone, placed ? places : null) : HolePicture.ofGroups(tiles.cells, tiles.starts, tiles.cellBlocks, tiles.small, gone, placed ? places : null);

        return picture == null ? null : new SkinnedHoles(cutter, tiles, picture, groups, blockGroups, count, boxes, last);
    }

    private SkinnedHoles(SkinnedCutter cutter, SkinnedTiles tiles, HolePicture picture, int[] groups, int[] blockGroups, int count, HoleBox[] boxes, SkinnedHoles last)
    {
        boolean same = last != null && last.tiles == tiles && last.count == count && Arrays.equals(last.blockGroups, blockGroups);

        this.cutter = cutter;
        this.tiles = tiles;
        this.picture = picture;
        this.groups = groups;
        this.blockGroups = blockGroups;
        this.count = count;
        this.boxes = boxes;
        this.shared = same ? last.shared : tiles.shared(blockGroups);
        this.placed = same ? last.placed : new LinkedHashMap<>(MOST_PLACED, 0.75F, true)
        {
            @Override
            protected boolean removeEldestEntry(Map.Entry<SkinnedCut, Placed> eldest)
            {
                return this.size() > MOST_PLACED;
            }
        };
    }

    int boneCount()
    {
        return this.groups.length;
    }

    /** @param orders the ones of the draw, as it was made with */
    Told tell(HoleOrder[] orders)
    {
        HoleAmounts[] amounts = new HoleAmounts[this.count];

        for (int bone = 0; bone < orders.length; bone++)
        {
            if (orders[bone] != null)
            {
                amounts[this.groups[bone]] = orders[bone].amounts(this.boxes[this.groups[bone]]);
            }
        }

        return new Told(this, List.of(amounts));
    }

    /**
     * @param cut       how the faces are cut
     * @param triangles for each triangle that is asked about, the one of the file it was made of and the one of the cut it is
     * @param posed     the vertices of the file as the bones pose them
     * @param rest      the ones with no pose
     * @param scales    how big a unit of the file is in blocks, for each bone
     * @param mesh      tells this mesh from another one
     * @return the blocks under some triangles, for what is stuck to them
     */
    FaceBlocks under(SkinnedCut cut, int[] triangles, float[] posed, float[] rest, float[] scales, int mesh)
    {
        GeometryBlock[] known = new GeometryBlock[this.blockGroups.length];

        return new FaceBlocks()
        {
            @Override
            public GeometryBlock at(int triangle, float[] weights)
            {
                int block = SkinnedHoles.this.tiles.blockAt(cut, triangles[triangle * 2], triangles[triangle * 2 + 1], weights);

                if (block < 0 || SkinnedHoles.this.blockGroups[block] < 0)
                {
                    return null;
                }

                known[block] = known[block] == null ? SkinnedHoles.this.tiles.whole.posedBlock(block, posed, rest, scales[SkinnedHoles.this.tiles.bones[block]]) : known[block];

                return known[block];
            }

            @Override
            public GeometryKey key()
            {
                return new GeometryKey().add(mesh).add(Arrays.hashCode(SkinnedHoles.this.tiles.edges)).add(Arrays.hashCode(SkinnedHoles.this.blockGroups));
            }
        };
    }

    private Placed place(SkinnedCut cut)
    {
        int[] spots = new int[cut.count()];
        List<List<Integer>> runs = new ArrayList<>();
        int last = -1;

        for (int first = 0; first < Math.max(1, this.count); first += HolePicture.MOST_GROUPS)
        {
            runs.add(new ArrayList<>());
        }

        for (int triangle = 0; triangle < this.cutter.partners.length; triangle++)
        {
            for (int drawn = cut.first(triangle); drawn < cut.first(triangle + 1); drawn++)
            {
                int block = this.tiles.place(cut, triangle, drawn, this.picture, spots);
                int group = block < 0 ? 0 : Math.max(0, this.blockGroups[block]);
                int batch = group / HolePicture.MOST_GROUPS;
                List<Integer> run = runs.get(batch);
                int bits = HolePicture.groupBits(group % HolePicture.MOST_GROUPS);

                for (int vertex = drawn * 3; vertex < drawn * 3 + 3; vertex++)
                {
                    spots[vertex] |= bits;
                }

                if (batch != last)
                {
                    run.add(drawn * 3);
                    run.add(0);
                }

                run.set(run.size() - 1, run.get(run.size() - 1) + 3);
                last = batch;
            }
        }

        return new Placed(spots, runs.stream().map((each) -> each.stream().mapToInt(Integer::intValue).toArray()).toList());
    }
}
