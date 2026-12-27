package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The triangles of a skinned model, whose points go with several bones at once. They are moved after the bones posed them, and each one goes as far with each
 * bone as that bone moves it, so a joint stays closed. The big faces are cut first ({@link SkinnedCutter}). It is made of the mesh at rest, which it keeps, and
 * it only knows how the vertices are joined, so one is enough for every pose. Zero-UI.
 */
public final class SkinnedMesh
{
    /** Parts of the size of the mesh, of a normal and of a weight that are told apart when two vertices are one. */
    private static final float SAME_PLACE = 100000F;
    private static final float SAME_NORMAL = 1000F;
    /** How far the fourth corner of a parallelogram may be, in parts of its diagonal. */
    private static final float STRAIGHT = 1.0E-3F;
    private static final int MOST_HOLES = 8;

    /** Vertices with the same one are moved as one. */
    private record Place(int x, int y, int z, List<Integer> bones)
    {}

    private record Lit(int place, int x, int y, int z)
    {}

    /**
     * The mesh as the geometry modifiers leave it.
     *
     * @param positions three for each vertex
     * @param kept      whether each triangle is drawn, or {@code null} when all of them are. The others are still there, see {@link SkinnedMesh#leaveOut}
     * @param blocks    the block each triangle is of, or {@code null} when none is left out
     * @param cut       what the vertices are, when they are not the ones of the file any more; {@code null} when they are
     * @param posed     the vertices before the modifiers moved them, or {@code null} when they did not
     */
    public record Shape(float[] positions, float[] normals, boolean[] kept, GeometryBlock[] blocks, SkinnedCut cut, float[] posed)
    {}

    private final float[] rest;
    /** Where the vertices are when the model has no pose, in blocks: only there can two meshes of one model be compared. */
    private final float[] placed;
    /** How big a unit of the file is in blocks, by the bone; {@code null} for a file in blocks. */
    private final float[] units;
    private final float[] normals;
    private final float[] uvs;
    private final int[] bones;
    private final float[] weights;
    /** The other triangle of the same face for each one, or itself. */
    private final int[] partners;
    private final SkinnedCut whole;
    /** The bone each triangle goes with the most; made when it is asked for. */
    private int[] strongest;
    private SkinnedCutter cutter;
    private SkinnedTiles tiles;
    private SkinnedHoles lastHoles;
    /** The last holes that were told apart: all the copies of a form share some. */
    private final Map<GeometryKey, SkinnedHoles> holes = new LinkedHashMap<>(MOST_HOLES, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<GeometryKey, SkinnedHoles> eldest)
        {
            return this.size() > MOST_HOLES;
        }
    };

    /** @return what the mesh depends on besides its pose, or {@code null} when nothing is done to its points */
    public static GeometryKey key(BoneDeform[] deforms)
    {
        if (deforms == null)
        {
            return null;
        }

        GeometryKey key = new GeometryKey();

        for (int bone = 0; bone < deforms.length; bone++)
        {
            if (deforms[bone] != null)
            {
                key.add(bone).add(deforms[bone].key());
            }
        }

        return key;
    }

    /** Leaves some triangles without area, which draws nothing: the number of vertices stays the same. */
    public static void leaveOut(boolean[] kept, float[] positions)
    {
        for (int triangle = 0; triangle < kept.length; triangle++)
        {
            if (!kept[triangle])
            {
                System.arraycopy(positions, triangle * 9, positions, triangle * 9 + 3, 3);
                System.arraycopy(positions, triangle * 9, positions, triangle * 9 + 6, 3);
            }
        }
    }

    /** A mesh whose file is in blocks, as it is drawn with no pose. */
    public SkinnedMesh(float[] positions, float[] normals, float[] lit, float[] uvs, int[] bones, float[] weights)
    {
        this(positions, normals, lit, uvs, bones, weights, positions, null);
    }

    /**
     * @param positions three for each vertex at rest, and three vertices for each triangle
     * @param normals   the ones of the file, which say what is lit as one face
     * @param lit       the ones that will be turned, at rest: the same, or the ones of something that is drawn over the mesh and has to be cut as it is
     * @param uvs       two for each vertex
     * @param bones     four for each vertex; the ones without weight say nothing
     * @param weights   the same
     * @param placed    the vertices as they are drawn when the model has no pose, in blocks
     * @param units     how big a unit of the file is in blocks, by the index of the bone; {@code null} for a file in blocks. It does not go with the pose, or the patterns would slide over a
     *                  limb that grows
     */
    public SkinnedMesh(float[] positions, float[] normals, float[] lit, float[] uvs, int[] bones, float[] weights, float[] placed, float[] units)
    {
        /* The shape keys of a scene are written over them */
        this.rest = positions.clone();
        this.placed = placed.clone();
        this.units = units;
        this.normals = normals.clone();
        this.uvs = uvs;
        this.bones = bones;
        this.weights = weights;

        int count = positions.length / 3;
        float size = 0F;

        for (float value : positions)
        {
            size = Math.max(size, Math.abs(value));
        }

        float parts = size > 0F ? SAME_PLACE / size : 1F;
        Map<Place, Integer> places = new HashMap<>();
        Map<Lit, Integer> lits = new HashMap<>();
        int[] vertexPlaces = new int[count];
        int[] vertexLits = new int[count];
        int[] placeVertices = new int[count];

        for (int i = 0; i < count; i++)
        {
            Place place = new Place(Math.round(positions[i * 3] * parts), Math.round(positions[i * 3 + 1] * parts), Math.round(positions[i * 3 + 2] * parts), this.pulled(i));
            Integer known = places.putIfAbsent(place, places.size());

            vertexPlaces[i] = known == null ? places.size() - 1 : known;

            if (known == null)
            {
                placeVertices[vertexPlaces[i]] = i;
            }

            Lit light = new Lit(vertexPlaces[i], Math.round(lit[i * 3] * SAME_NORMAL), Math.round(lit[i * 3 + 1] * SAME_NORMAL), Math.round(lit[i * 3 + 2] * SAME_NORMAL));

            known = lits.putIfAbsent(light, lits.size());
            vertexLits[i] = known == null ? lits.size() - 1 : known;
        }

        placeVertices = Arrays.copyOf(placeVertices, places.size());
        this.partners = this.partners(vertexPlaces, placeVertices);
        this.whole = this.whole(vertexPlaces, placeVertices, vertexLits, lits.size());
    }

    /** The bones a vertex goes with, each one followed by how much. */
    private List<Integer> pulled(int vertex)
    {
        List<Integer> pulled = new ArrayList<>(SkinnedCut.SLOTS * 2);

        for (int slot = vertex * SkinnedCut.SLOTS; slot < (vertex + 1) * SkinnedCut.SLOTS; slot++)
        {
            if (this.pulls(slot))
            {
                pulled.add(this.bones[slot]);
                pulled.add(Math.round(this.weights[slot] * SAME_NORMAL));
            }
        }

        return pulled;
    }

    private boolean pulls(int slot)
    {
        return this.weights[slot] > 0F && this.bones[slot] >= 0;
    }

    /** The mesh as it is in the file, with nothing cut. */
    private SkinnedCut whole(int[] vertexPlaces, int[] placeVertices, int[] lits, int litCount)
    {
        int triangles = this.partners.length;
        int[] vertices = new int[vertexPlaces.length];
        int[] firsts = new int[triangles + 1];
        int[] triangleBlocks = new int[triangles];
        int[] blockTriangles = new int[triangles];
        int blocks = 0;

        for (int i = 0; i < vertices.length; i++)
        {
            vertices[i] = i;
        }

        for (int triangle = 0; triangle < triangles; triangle++)
        {
            firsts[triangle + 1] = triangle + 1;

            if (this.partners[triangle] < triangle)
            {
                triangleBlocks[triangle] = triangleBlocks[this.partners[triangle]];
            }
            else
            {
                triangleBlocks[triangle] = blocks;
                blockTriangles[blocks] = triangle;
                blocks += 1;
            }
        }

        return new SkinnedCut(only(vertices), only(placeVertices), vertexPlaces, this.pulls(placeVertices), lits, litCount, firsts, this.middles(blockTriangles, blocks), Arrays.copyOf(blockTriangles, blocks), triangleBlocks);
    }

    /** Points that are vertices of the file. */
    private static SkinnedCut.Mix only(int[] vertices)
    {
        int[] corners = new int[vertices.length * SkinnedCut.CORNERS];
        float[] shares = new float[corners.length];

        for (int i = 0; i < corners.length; i++)
        {
            corners[i] = vertices[i / SkinnedCut.CORNERS];
            shares[i] = i % SkinnedCut.CORNERS == 0 ? 1F : 0F;
        }

        return new SkinnedCut.Mix(corners, shares);
    }

    /** The middle of each face: the one of its diagonal when it is of two triangles. */
    private SkinnedCut.Mix middles(int[] triangles, int count)
    {
        int[] corners = new int[count * SkinnedCut.CORNERS];
        float[] shares = new float[corners.length];

        for (int i = 0; i < count; i++)
        {
            boolean pair = this.partners[triangles[i]] != triangles[i];
            int apex = pair ? this.apexOf(triangles[i]) : -1;

            for (int corner = 0; corner < SkinnedCut.CORNERS; corner++)
            {
                corners[i * SkinnedCut.CORNERS + corner] = triangles[i] * 3 + corner % 3;
                shares[i * SkinnedCut.CORNERS + corner] = corner == 3 || corner == apex ? 0F : pair ? 0.5F : 1F / 3F;
            }
        }

        return new SkinnedCut.Mix(corners, shares);
    }

    private SkinnedCut.Pull[] pulls(int[] placeVertices)
    {
        int count = 0;

        for (int slot = 0; slot < this.bones.length; slot++)
        {
            count = Math.max(count, this.pulls(slot) ? this.bones[slot] + 1 : 0);
        }

        int[] sizes = new int[count];

        for (int vertex : placeVertices)
        {
            for (int slot = vertex * SkinnedCut.SLOTS; slot < (vertex + 1) * SkinnedCut.SLOTS; slot++)
            {
                if (this.pulls(slot))
                {
                    sizes[this.bones[slot]] += 1;
                }
            }
        }

        SkinnedCut.Pull[] pulls = new SkinnedCut.Pull[count];

        for (int bone = 0; bone < count; bone++)
        {
            pulls[bone] = new SkinnedCut.Pull(new int[sizes[bone]], new float[sizes[bone]]);
        }

        for (int place = 0; place < placeVertices.length; place++)
        {
            int first = placeVertices[place] * SkinnedCut.SLOTS;
            float all = 0F;

            for (int slot = first; slot < first + SkinnedCut.SLOTS; slot++)
            {
                all += this.pulls(slot) ? this.weights[slot] : 0F;
            }

            for (int slot = first; slot < first + SkinnedCut.SLOTS; slot++)
            {
                if (this.pulls(slot))
                {
                    int bone = this.bones[slot];

                    sizes[bone] -= 1;
                    pulls[bone].places()[sizes[bone]] = place;
                    pulls[bone].weights()[sizes[bone]] = this.weights[slot] / all;
                }
            }
        }

        return pulls;
    }

    /** Two triangles are one face when they make a parallelogram with the longest side of both in the middle. */
    private int[] partners(int[] places, int[] placeVertices)
    {
        int[] partners = new int[places.length / 3];
        Map<Long, Integer> waiting = new HashMap<>();

        for (int triangle = 0; triangle < partners.length; triangle++)
        {
            int apex = this.apexOf(triangle);
            int a = places[triangle * 3 + (apex + 1) % 3];
            int b = places[triangle * 3 + (apex + 2) % 3];
            long side = (long) Math.min(a, b) << 32 | Math.max(a, b);
            Integer other = waiting.get(side);

            partners[triangle] = triangle;

            if (other != null && this.isParallelogram(triangle * 3 + apex, other * 3 + this.apexOf(other), placeVertices[a], placeVertices[b]) && this.strongest(triangle) == this.strongest(other))
            {
                partners[triangle] = other;
                partners[other] = triangle;
                waiting.remove(side);
            }
            else
            {
                waiting.put(side, triangle);
            }
        }

        return partners;
    }

    /** The corner of a triangle in front of its longest side. */
    private int apexOf(int triangle)
    {
        int apex = 0;
        float longest = -1F;

        for (int corner = 0; corner < 3; corner++)
        {
            float length = this.at(triangle * 3 + (corner + 1) % 3).distanceSquared(this.at(triangle * 3 + (corner + 2) % 3));

            if (length > longest)
            {
                longest = length;
                apex = corner;
            }
        }

        return apex;
    }

    private Vector3f at(int vertex)
    {
        return SkinnedCut.get(this.rest, vertex, new Vector3f());
    }

    private boolean isParallelogram(int apex, int other, int a, int b)
    {
        return this.at(apex).add(this.at(other)).sub(this.at(a)).sub(this.at(b)).length() <= this.at(a).distance(this.at(b)) * STRAIGHT;
    }

    /** The bone that moves a triangle the most: who draws the mesh paints and hides the triangles by it, so a face has only one. */
    private int strongest(int triangle)
    {
        Map<Integer, Float> pulls = new HashMap<>();
        int strongest = 0;
        float most = 0F;

        for (int slot = triangle * 3 * SkinnedCut.SLOTS; slot < (triangle + 1) * 3 * SkinnedCut.SLOTS; slot++)
        {
            if (this.weights[slot] > 0F)
            {
                float all = pulls.merge(this.bones[slot], this.weights[slot], Float::sum);

                strongest = all > most ? this.bones[slot] : strongest;
                most = Math.max(most, all);
            }
        }

        return strongest;
    }

    /** @return how many faces are big enough to be cut */
    public int facesToCut()
    {
        return this.cutter().faceCount();
    }

    /**
     * @param deforms   what is done to each bone, by its index; {@code null} for nothing. Their faces are the vertices as they are posed
     * @param shapes    what the matrices of the bones have already of a geometry modifier, by the index of the bone; it can be {@code null}
     * @param positions the vertices of the file as they are posed. They are changed in place when nothing is cut
     * @param normals   the same
     * @param faces     the {@link #facesToCut} of all the meshes of the model together: the more there are the fewer parts they are cut into, and the edges
     *                  between two meshes have to be cut alike
     */
    public Shape deform(BoneDeform[] deforms, Matrix4f[] shapes, float[] positions, float[] normals, int faces)
    {
        return this.deform(deforms, shapes, positions, normals, faces, null);
    }

    /**
     * The same with nothing left out of it, for who leaves out the pixels when it draws it.
     *
     * @param told what {@link #holes} gave
     */
    public Shape shaped(BoneDeform[] deforms, SkinnedHoles.Told told, Matrix4f[] shapes, float[] positions, float[] normals, int faces)
    {
        BoneDeform[] shaped = Arrays.stream(deforms).map((deform) -> deform == null ? null : deform.shape()).map((deform) -> deform == null || !deform.moves() ? null : deform).toArray(BoneDeform[]::new);

        return this.deform(shaped, shapes, positions, normals, faces, told.shared());
    }

    /**
     * @param faces as in {@link #deform}
     * @return what the mesh loses, told apart, or {@code null} when it loses nothing, or that cannot be told
     */
    public SkinnedHoles.Told holes(BoneDeform[] deforms, int faces)
    {
        HoleOrder[] orders = new HoleOrder[deforms.length];
        Matrix4f[] toBody = new Matrix4f[deforms.length];
        float[] scales = new float[deforms.length];
        int most = GeometryMesh.partsFor(faces);
        GeometryKey key = new GeometryKey().add(most);
        boolean any = false;

        for (int bone = 0; bone < deforms.length; bone++)
        {
            BoneDeform deform = deforms[bone];

            scales[bone] = this.units == null ? 1F : this.units[bone];

            if (deform == null || GeometryDriver.meshDeforms(deform).stream().noneMatch(MeshDeform::choosesBlocks))
            {
                continue;
            }

            /* The faces are given where they are on the body and not where the bones pose them, so the picture serves for every pose */
            orders[bone] = HoleOrder.of(new BoneDeform(deform.chain(), deform.body().matrix(), deform.toBody(), deform.body(), deform.key(), deform.limb()));
            toBody[bone] = deform.toRoot();
            any = true;

            if (orders[bone] == null)
            {
                return null;
            }

            key.add(bone).add(orders[bone].key());
        }

        if (!any)
        {
            return null;
        }

        if (!this.holes.containsKey(key))
        {
            this.lastHoles = SkinnedHoles.of(this.cutter(), this.tiles(orders, most), orders, toBody, scales, this.rest, this.lastHoles);
            this.holes.put(key, this.lastHoles);
        }

        SkinnedHoles holes = this.holes.get(key);

        return holes == null ? null : holes.tell(orders);
    }

    /** The blocks change with their size and not with the pose, so the last ones usually serve. */
    private SkinnedTiles tiles(HoleOrder[] orders, int most)
    {
        int[] edges = this.cutter().blocks(orders, most);

        if (this.tiles == null || !Arrays.equals(this.tiles.edges, edges))
        {
            this.tiles = new SkinnedTiles(this.cutter(), edges, most);
        }

        return this.tiles;
    }

    /** @param shared as in {@link SkinnedCutter#cut} */
    private Shape deform(BoneDeform[] deforms, Matrix4f[] shapes, float[] positions, float[] normals, int faces, int[] shared)
    {
        float[] scales = new float[deforms.length];
        List<List<MeshDeform>> asked = new ArrayList<>();
        List<List<MeshDeform>> choosing = new ArrayList<>();
        boolean moves = false;

        for (int bone = 0; bone < deforms.length; bone++)
        {
            BoneDeform deform = deforms[bone];

            asked.add(GeometryDriver.meshDeforms(deform));
            choosing.add(asked.get(bone).stream().filter(MeshDeform::choosesBlocks).toList());
            scales[bone] = this.units == null ? 1F : this.units[bone];
            moves |= deform != null && deform.moves();
        }

        SkinnedCut cut = this.cutter().cut(deforms, asked, choosing, positions, GeometryMesh.partsFor(faces), shared);
        GeometryBlock[] blocks = choosing.stream().allMatch(List::isEmpty) ? null : new GeometryBlock[cut.count() / 3];
        boolean[] kept = blocks == null ? null : cut.kept(choosing, deforms, shapes, scales, this.rest, this.bones, this.weights, positions, blocks);
        float[] moved = cut == this.whole ? positions : cut.mix(positions, 3);
        float[] turned = cut == this.whole ? normals : cut.mix(normals, 3);

        float[] before = moves ? moved.clone() : null;

        if (moves)
        {
            cut.move(deforms, this.rest, scales, cut == this.whole ? before : positions, moved);
            cut.turn(before, moved, turned);
        }

        return new Shape(moved, turned, kept, blocks, cut == this.whole ? null : cut, before);
    }

    /**
     * The triangles that go with a bone more than with any other, for what is stuck to them.
     *
     * @param shape what was done to the mesh, with its positions before any triangle is left out
     */
    public DeformedMesh facesOf(int bone, Shape shape)
    {
        SkinnedCut now = shape.cut() == null ? this.whole : shape.cut();
        float[] positions = shape.positions();
        float[] posed = shape.posed() == null ? positions : shape.posed();
        int[] sources = new int[posed.length / 9];
        float[] rest = new float[posed.length];
        float[] moved = new float[posed.length];
        boolean[] drawn = new boolean[sources.length];
        GeometryBlock[] blocks = new GeometryBlock[sources.length];
        int count = 0;

        if (this.strongest == null)
        {
            this.strongest = new int[this.partners.length];

            Arrays.setAll(this.strongest, this::strongest);
        }

        for (int triangle = 0; triangle < this.partners.length; triangle++)
        {
            if (this.strongest[triangle] != bone)
            {
                continue;
            }

            for (int i = now.first(triangle); i < now.first(triangle + 1); i++)
            {
                System.arraycopy(posed, i * 9, rest, count * 9, 9);
                System.arraycopy(positions, i * 9, moved, count * 9, 9);
                sources[count] = Math.min(triangle, this.partners[triangle]);
                drawn[count] = shape.kept() == null || shape.kept()[i];
                blocks[count] = shape.blocks() == null ? null : shape.blocks()[i];
                count += 1;
            }
        }

        return DeformedMesh.surface(Arrays.copyOf(moved, count * 9), Arrays.copyOf(rest, count * 9), Arrays.copyOf(sources, count), shape.kept() == null ? null : Arrays.copyOf(drawn, count), Arrays.copyOf(blocks, count));
    }

    private SkinnedCutter cutter()
    {
        if (this.cutter == null)
        {
            this.cutter = new SkinnedCutter(this.placed, this.normals, this.uvs, this.bones, this.weights, this.whole, this.partners);
        }

        return this.cutter;
    }
}
