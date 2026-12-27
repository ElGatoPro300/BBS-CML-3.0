package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Cuts the big faces of a skinned mesh. They are cut at rest, so a face is cut alike whatever the bones do, and an edge is cut by itself: two faces that share
 * it have the same points there, also when they are of two meshes (the materials of a scene). The small ones stay as they are. Zero-UI.
 */
final class SkinnedCutter
{
    /** An edge up to this long, in blocks, is a pixel already. */
    private static final float SMALL = 1.25F / GeometryEdge.TEXELS;
    private static final float ALIKE = 1.0E-3F;
    private static final int MAX_CUTS = 4;

    private final float[] rest;
    final int[] bones;
    final float[] weights;
    final SkinnedCut whole;
    private final int[] wholePlaces;
    private final int[] wholeLits;

    /** The faces that can be cut, by the first of their triangles; {@code null} when there is none. */
    final MeshTopology topology;
    /** The vertex of the file each corner of them is. */
    private final int[] cornerVertices;
    private final int faceCount;
    /** The number of the face each triangle of the file starts, among the ones that can be cut, or -1. */
    private final int[] triangleFaces;
    final int[] partners;
    /** The first of the corners of each face that can be cut, and the end of the last one. */
    private final int[] pieceCorners;
    /** The last ones, by the parts and the blocks of each edge. */
    private final Map<List<Integer>, SkinnedCut> cuts = new LinkedHashMap<>(MAX_CUTS, 0.75F, true);

    /**
     * @param rest     the vertices of the file with no pose, in blocks
     * @param normals  the ones of the file, which say what is lit as one face
     * @param partners the other triangle of the same face for each one, or itself
     */
    SkinnedCutter(float[] rest, float[] normals, float[] uvs, int[] bones, float[] weights, SkinnedCut whole, int[] partners)
    {
        this.rest = rest;
        this.bones = bones;
        this.weights = weights;
        this.whole = whole;
        this.wholePlaces = whole.vertexPlaces();
        this.wholeLits = whole.lits();
        this.partners = partners.clone();
        this.triangleFaces = new int[partners.length];

        List<Integer> corners = new ArrayList<>();
        List<int[]> pieces = new ArrayList<>();

        for (int triangle = 0; triangle < partners.length; triangle++)
        {
            this.triangleFaces[triangle] = -1;

            if (!this.isBig(triangle) && !this.isBig(this.partners[triangle]))
            {
                continue;
            }

            int[] face = this.partners[triangle] == triangle ? null : this.four(triangle, this.partners[triangle], normals, uvs);

            if (face == null)
            {
                /* Two that are not lit or painted as one are cut apart */
                this.partners[this.partners[triangle]] = this.partners[triangle];
                this.partners[triangle] = triangle;
                face = new int[] {triangle * 3, triangle * 3 + 1, triangle * 3 + 2};
            }
            else if (this.partners[triangle] < triangle)
            {
                continue;
            }

            this.triangleFaces[triangle] = pieces.size();
            pieces.add(new int[] {corners.size(), face.length});
            Arrays.stream(face).forEach(corners::add);
        }

        this.cornerVertices = corners.stream().mapToInt(Integer::intValue).toArray();
        this.faceCount = pieces.size();
        this.topology = pieces.isEmpty() ? null : this.topology(pieces, normals, uvs);
        this.pieceCorners = new int[pieces.size() + 1];

        for (int piece = 0; piece < pieces.size(); piece++)
        {
            this.pieceCorners[piece + 1] = pieces.get(piece)[0] + pieces.get(piece)[1];
        }
    }

    private MeshTopology topology(List<int[]> pieces, float[] normals, float[] uvs)
    {
        float[] positions = this.pick(this.rest, 3);
        String[] pulls = Arrays.stream(this.cornerVertices).mapToObj(this::pullsOf).toArray(String[]::new);

        return new MeshTopology(pulls, positions, this.pick(normals, 3), this.pick(uvs, 2), pieces, positions, 0, 0, MAX_CUTS, GeometryMesh.MAX_PARTS);
    }

    private float[] pick(float[] values, int size)
    {
        float[] picked = new float[this.cornerVertices.length * size];

        for (int i = 0; i < picked.length; i++)
        {
            picked[i] = values[this.cornerVertices[i / size] * size + i % size];
        }

        return picked;
    }

    /** What tells apart two vertices at one place: the bones they go with. */
    private String pullsOf(int vertex)
    {
        StringBuilder pulls = new StringBuilder();

        for (int slot = vertex * SkinnedCut.SLOTS; slot < (vertex + 1) * SkinnedCut.SLOTS; slot++)
        {
            if (this.weights[slot] > 0F && this.bones[slot] >= 0)
            {
                pulls.append(this.bones[slot]).append(':').append(Math.round(this.weights[slot] / ALIKE)).append(' ');
            }
        }

        return pulls.toString();
    }

    private boolean isBig(int triangle)
    {
        for (int corner = 0; corner < 3; corner++)
        {
            Vector3f from = SkinnedCut.get(this.rest, triangle * 3 + corner, new Vector3f());

            if (from.distance(SkinnedCut.get(this.rest, triangle * 3 + (corner + 1) % 3, new Vector3f())) > SMALL)
            {
                return true;
            }
        }

        return false;
    }

    /** @return the vertices of two triangles as two others of one parallelogram, or {@code null} when it is not one on the texture or for the light */
    private int[] four(int first, int second, float[] normals, float[] uvs)
    {
        int apex = this.apexOf(first, second);
        int other = this.apexOf(second, first);

        if (apex < 0 || other < 0)
        {
            return null;
        }

        int a = first * 3 + apex;
        int b = first * 3 + (apex + 1) % 3;
        int c = second * 3 + other;
        int d = first * 3 + (apex + 2) % 3;

        for (int shared : new int[] {b, d})
        {
            for (int i = 0; i < 3; i++)
            {
                int vertex = second * 3 + i;

                /* The two may be painted or lit apart where they meet */
                if (this.wholePlaces[vertex] == this.wholePlaces[shared] && !(isAlike(uvs, 2, vertex, shared) && isAlike(normals, 3, vertex, shared)))
                {
                    return null;
                }
            }
        }

        return isParallelogram(uvs, 2, a, b, c, d) && isParallelogram(normals, 3, a, b, c, d) ? new int[] {a, b, c, a, c, d} : null;
    }

    /** The corner of a triangle that another one does not have. */
    private int apexOf(int triangle, int other)
    {
        int apex = -1;

        for (int corner = 0; corner < 3; corner++)
        {
            boolean shared = false;

            for (int i = 0; i < 3; i++)
            {
                shared |= this.wholePlaces[triangle * 3 + corner] == this.wholePlaces[other * 3 + i];
            }

            if (!shared)
            {
                apex = apex < 0 ? corner : 3;
            }
        }

        return apex < 3 ? apex : -1;
    }

    private static boolean isAlike(float[] values, int size, int a, int b)
    {
        for (int i = 0; i < size; i++)
        {
            if (!(Math.abs(values[a * size + i] - values[b * size + i]) <= ALIKE))
            {
                return false;
            }
        }

        return true;
    }

    private static boolean isParallelogram(float[] values, int size, int a, int b, int c, int d)
    {
        for (int i = 0; i < size; i++)
        {
            if (!(Math.abs(values[a * size + i] + values[c * size + i] - values[b * size + i] - values[d * size + i]) <= ALIKE))
            {
                return false;
            }
        }

        return true;
    }

    /**
     * The bones as an edge has to see them: it is measured with no pose, and its bone may have grown since then. The matrix of the vertices does not say so, as they are posed already.
     */
    private static BoneDeform[] grown(BoneDeform[] deforms)
    {
        BoneDeform[] grown = deforms.clone();

        for (int bone = 0; bone < grown.length; bone++)
        {
            BoneDeform deform = grown[bone];
            float size = deform == null ? 1F : (float) Math.cbrt(Math.abs(deform.body().matrix().determinant3x3()));

            if (size > 0F && Math.abs(size - 1F) > ALIKE && Float.isFinite(size))
            {
                grown[bone] = new BoneDeform(deform.chain(), new Matrix4f(deform.toRoot()).scale(size), deform.toBody(), deform.body(), deform.key(), deform.limb());
            }
        }

        return grown;
    }

    /** @return the number of the face of a triangle of the file among the ones that can be cut, or -1 */
    int pieceOf(int triangle)
    {
        return Math.max(this.triangleFaces[triangle], this.triangleFaces[this.partners[triangle]]);
    }

    /** @return the first cell of each face that can be cut, and the end of the last one. One that is not flat is two of the faces of the cut */
    int[] pieceStarts(CutMesh cut)
    {
        int[] faces = cut.faceStarts();
        int[] starts = new int[this.faceCount + 1];

        for (int face = 0; face < faces.length - 1; face++)
        {
            starts[this.topology.faces.get(face).piece() + 1] = faces[face + 1];
        }

        for (int piece = 1; piece < starts.length; piece++)
        {
            starts[piece] = Math.max(starts[piece], starts[piece - 1]);
        }

        return starts;
    }

    /**
     * The file may cut a face along its other diagonal, so a triangle of it is told by the corners of all the face.
     *
     * @param drawn  a triangle of the mesh as it is cut now, of the face
     * @param places gets where each corner of it is: how far from the first corner of the face to the second one, and from that to the third
     */
    void place(SkinnedCut cut, int drawn, int piece, float[] places)
    {
        int first = this.pieceCorners[piece];
        boolean four = this.pieceCorners[piece + 1] - first > 3;
        int[] corners = four ? new int[] {first, first + 1, first + 2, first + 5} : new int[] {first, first + 1, first + 2};
        SkinnedCut.Mix vertices = cut.vertices();

        for (int i = 0; i < 3; i++)
        {
            places[i * 2] = 0F;
            places[i * 2 + 1] = 0F;

            for (int at = (drawn * 3 + i) * SkinnedCut.CORNERS; at < (drawn * 3 + i + 1) * SkinnedCut.CORNERS; at++)
            {
                int corner = 0;

                while (corner < corners.length - 1 && this.wholePlaces[this.cornerVertices[corners[corner]]] != this.wholePlaces[vertices.corners()[at]])
                {
                    corner += 1;
                }

                places[i * 2] += corner == 1 || corner == 2 ? vertices.shares()[at] : 0F;
                places[i * 2 + 1] += corner >= 2 ? vertices.shares()[at] : 0F;
            }
        }
    }

    /** @return the blocks along each edge, or 0 where there are none; empty when no face can be cut */
    int[] blocks(HoleOrder[] orders, int most)
    {
        int[] blocks = new int[this.topology == null || most == 1 ? 0 : this.topology.edgePlaces.size()];

        for (int i = 0; i < blocks.length; i++)
        {
            GeometryEdge edge = this.topology.edgeLengths.get(i) <= SMALL ? null : this.edge(i, this.rest);

            for (int slot = 0; edge != null && slot < SkinnedCut.SLOTS * 2; slot++)
            {
                int bone = this.boneAt(i, slot);

                blocks[i] = bone < 0 || bone >= orders.length || orders[bone] == null ? blocks[i] : Math.max(blocks[i], Math.min(orders[bone].blocks(edge), most));
            }
        }

        return blocks;
    }

    /** @param cellBlocks gets the block of each cell */
    SkinnedCut make(CutMesh cut, int[] blocks, int[] cellBlocks)
    {
        return new Maker(cut, blocks, cellBlocks).make();
    }

    private int endOf(int edge, int end)
    {
        return this.cornerVertices[this.topology.placeCorners.get(this.topology.edgePlaces.get(edge)[end])];
    }

    /** @param positions the vertices of the file, somewhere */
    private GeometryEdge edge(int i, float[] positions)
    {
        float length = this.topology.edgeLengths.get(i);

        return new GeometryEdge("", "", SkinnedCut.get(positions, this.endOf(i, 0), new Vector3f()), SkinnedCut.get(positions, this.endOf(i, 1), new Vector3f()), length, length * GeometryEdge.TEXELS);
    }

    /** @return one of the bones both ends of an edge go with, or -1 */
    private int boneAt(int edge, int slot)
    {
        int at = this.endOf(edge, slot / SkinnedCut.SLOTS) * SkinnedCut.SLOTS + slot % SkinnedCut.SLOTS;

        return this.weights[at] > 0F ? this.bones[at] : -1;
    }

    /** How many faces can be cut. */
    int faceCount()
    {
        return this.faceCount;
    }

    /**
     * @param asked    what is done to the points of each bone
     * @param choosing the ones that leave blocks out
     * @param posed    the vertices of the file as the bones pose them
     * @param most     the most parts an edge is cut into
     * @param shared   the blocks some edges are always cut into, or {@code null} for none
     * @return the mesh with its faces cut as much as they need, or the whole one
     */
    SkinnedCut cut(BoneDeform[] deforms, List<List<MeshDeform>> asked, List<List<MeshDeform>> choosing, float[] posed, int most, int[] shared)
    {
        if (this.topology == null || most == 1)
        {
            return this.whole;
        }

        boolean chooses = choosing.stream().anyMatch((each) -> !each.isEmpty());
        List<Integer> key = new ArrayList<>();
        int[] parts = new int[this.topology.edgePlaces.size()];
        int[] blocks = shared == null ? new int[parts.length] : shared.clone();
        BoneDeform[] grown = grown(deforms);
        boolean cuts = false;

        for (int i = 0; i < parts.length; i++)
        {
            parts[i] = this.partsOf(i, grown, asked, choosing, posed, most, blocks);
            cuts |= parts[i] > 1;
            key.add(parts[i] * (GeometryMesh.MAX_PARTS + 1) + blocks[i]);
        }

        if (!cuts)
        {
            return this.whole;
        }

        key.add(chooses ? 1 : 0);

        SkinnedCut cut = this.cuts.get(key);

        if (cut == null)
        {
            if (this.cuts.size() >= MAX_CUTS)
            {
                this.cuts.remove(this.cuts.keySet().iterator().next());
            }

            cut = new Maker(this.topology.cut(parts, false), chooses ? blocks : null, null).make();
            this.cuts.put(key, cut);
        }

        return cut;
    }

    /** @param blocks gets how many there are along the edge */
    private int partsOf(int i, BoneDeform[] deforms, List<List<MeshDeform>> asked, List<List<MeshDeform>> choosing, float[] posed, int most, int[] blocks)
    {
        float length = this.topology.edgeLengths.get(i);

        /* What is on the other side of a small one may be a face that is not cut */
        if (length <= SMALL)
        {
            return 1;
        }

        GeometryEdge edge = this.edge(i, posed);
        int cuts = 1;

        for (int slot = 0; slot < SkinnedCut.SLOTS * 2; slot++)
        {
            int bone = this.boneAt(i, slot);

            if (bone < 0 || bone >= deforms.length || deforms[bone] == null)
            {
                continue;
            }

            for (MeshDeform each : asked.get(bone))
            {
                cuts = Math.max(cuts, each.cuts(edge, deforms[bone]));
            }

            for (MeshDeform each : choosing.get(bone))
            {
                blocks[i] = Math.max(blocks[i], Math.min(each.blocks(edge), most));
            }
        }

        return GeometryDriver.partsOf(cuts, blocks[i], most);
    }

    /** Some points that are being gathered. */
    private static final class Points
    {
        private int[] corners = new int[SkinnedCut.CORNERS * 256];
        private float[] shares = new float[SkinnedCut.CORNERS * 256];
        private int count;

        private int add(int[] corners, float[] shares)
        {
            if ((this.count + 1) * SkinnedCut.CORNERS > this.corners.length)
            {
                this.corners = Arrays.copyOf(this.corners, this.corners.length * 2);
                this.shares = Arrays.copyOf(this.shares, this.shares.length * 2);
            }

            /* The ones that are not used are read too, so they are a vertex there is */
            Arrays.fill(this.corners, this.count * SkinnedCut.CORNERS, (this.count + 1) * SkinnedCut.CORNERS, corners[0]);

            for (int i = 0, at = this.count * SkinnedCut.CORNERS; i < corners.length; i++)
            {
                if (shares[i] > 0F)
                {
                    this.corners[at] = corners[i];
                    this.shares[at] = shares[i];
                    at += 1;
                }
            }

            this.count += 1;

            return this.count - 1;
        }

        private SkinnedCut.Mix finish()
        {
            return new SkinnedCut.Mix(Arrays.copyOf(this.corners, this.count * SkinnedCut.CORNERS), Arrays.copyOf(this.shares, this.count * SkinnedCut.CORNERS));
        }
    }

    /** Puts the cells of the faces that are cut where their triangles were, among the ones that are not. */
    private final class Maker
    {
        private final CutMesh cut;
        private final int[] blocks;
        private final int[] cellBlocks;
        private final Points vertices = new Points();
        private final Points places = new Points();
        private final Points middles = new Points();
        private final List<Integer> vertexPlaces = new ArrayList<>();
        private final List<Integer> lits = new ArrayList<>();
        private final List<Integer> triangleBlocks = new ArrayList<>();
        private final List<Integer> blockTriangles = new ArrayList<>();
        /** The number here of the places and the lights that are only of the cut. */
        private final Map<Integer, Integer> newPlaces = new HashMap<>();
        private final Map<List<Integer>, Integer> newLits = new HashMap<>();
        private int litCount = SkinnedCutter.this.whole.litCount();

        /**
         * @param blocks     along each edge, or {@code null} when nobody leaves any out
         * @param cellBlocks gets the one of each cell, or {@code null}
         */
        private Maker(CutMesh cut, int[] blocks, int[] cellBlocks)
        {
            this.cellBlocks = cellBlocks;
            this.cut = cut;
            this.blocks = blocks;
        }

        private SkinnedCut make()
        {
            SkinnedCut.Mix known = SkinnedCutter.this.whole.places();
            int triangles = SkinnedCutter.this.partners.length;
            int[] firsts = new int[triangles + 1];
            /* The faces of each piece, and the cells of each face, follow one another */
            int cell = 0;
            int face = 0;

            for (int i = 0; i < known.size(); i++)
            {
                this.places.add(Arrays.copyOfRange(known.corners(), i * SkinnedCut.CORNERS, (i + 1) * SkinnedCut.CORNERS), Arrays.copyOfRange(known.shares(), i * SkinnedCut.CORNERS, (i + 1) * SkinnedCut.CORNERS));
            }

            for (int triangle = 0; triangle < triangles; triangle++)
            {
                firsts[triangle] = this.vertexPlaces.size() / 3;

                int piece = SkinnedCutter.this.triangleFaces[triangle];
                int partner = SkinnedCutter.this.partners[triangle];

                if (piece < 0)
                {
                    /* The second of a face that is cut is drawn with the first */
                    if (partner == triangle || SkinnedCutter.this.triangleFaces[partner] < 0)
                    {
                        this.addWhole(triangle, partner, firsts);
                    }

                    continue;
                }

                for (; face < SkinnedCutter.this.topology.faces.size() && SkinnedCutter.this.topology.faces.get(face).piece() == piece; face++)
                {
                    int first = cell;

                    while (cell < this.cut.cellCount() && this.cut.faceOf(cell) == face)
                    {
                        cell += 1;
                    }

                    this.addCells(triangle, face, first, cell);
                }
            }

            firsts[triangles] = this.vertexPlaces.size() / 3;

            return new SkinnedCut(
                this.vertices.finish(), this.places.finish(), toArray(this.vertexPlaces), this.pulls(), toArray(this.lits), this.litCount, firsts,
                this.middles.finish(), toArray(this.blockTriangles), toArray(this.triangleBlocks)
            );
        }

        private static int[] toArray(List<Integer> values)
        {
            return values.stream().mapToInt(Integer::intValue).toArray();
        }

        private void addWhole(int triangle, int partner, int[] firsts)
        {
            for (int vertex = triangle * 3; vertex < triangle * 3 + 3; vertex++)
            {
                this.vertices.add(new int[] {vertex}, new float[] {1F});
                this.vertexPlaces.add(SkinnedCutter.this.wholePlaces[vertex]);
                this.lits.add(SkinnedCutter.this.wholeLits[vertex]);
            }

            /* The two of a small face go together, as when nothing is cut */
            if (partner < triangle)
            {
                this.triangleBlocks.add(this.triangleBlocks.get(firsts[partner]));

                return;
            }

            this.triangleBlocks.add(this.blockTriangles.size());
            this.blockTriangles.add(triangle);

            int[] corners = {triangle * 3, triangle * 3 + 1, triangle * 3 + 2};
            int apex = partner == triangle ? -1 : SkinnedCutter.this.apexOf(triangle, partner);

            this.middles.add(corners, new float[] {apex < 0 ? 1F / 3F : apex == 0 ? 0F : 0.5F, apex < 0 ? 1F / 3F : apex == 1 ? 0F : 0.5F, apex < 0 ? 1F / 3F : apex == 2 ? 0F : 0.5F});
        }

        /** The cells of a face, from one to another that is not. */
        private void addCells(int triangle, int face, int first, int end)
        {
            int[] corners = this.verticesOf(SkinnedCutter.this.topology.faces.get(face).corners());
            int[] edges = SkinnedCutter.this.topology.faceEdges.get(face);
            BlockGrid grid = new BlockGrid(this.cut.gridOf(face), Arrays.stream(edges).map((edge) -> this.blocks == null ? 0 : this.blocks[edge]).toArray());
            int block = this.blockTriangles.size();

            for (int i = 0; i < grid.size(); i++)
            {
                this.middles.add(corners, grid.middle(i, corners.length));
                this.blockTriangles.add(triangle);
            }

            for (int cell = first; cell < end; cell++)
            {
                int[] points = this.cut.pointsOf(cell);
                int of = block + grid.of(this.cut.rowOf(cell), this.cut.columnOf(cell));

                if (this.cellBlocks != null)
                {
                    this.cellBlocks[cell] = of;
                }

                for (int second = 1; second + 1 < points.length; second++)
                {
                    this.triangleBlocks.add(of);

                    for (int i = 0; i < 3; i++)
                    {
                        int point = points[i == 0 ? 0 : second + i - 1];

                        this.vertices.add(corners, this.cut.weightsOf(point));
                        this.vertexPlaces.add(this.placeOf(this.cut.placeOf(point)));
                        this.lits.add(this.litOf(this.vertexPlaces.get(this.vertexPlaces.size() - 1), corners, this.cut.weightsOf(point)));
                    }
                }
            }
        }

        private int[] verticesOf(int[] corners)
        {
            return Arrays.stream(corners).map((corner) -> SkinnedCutter.this.cornerVertices[corner]).toArray();
        }

        /** One at a vertex of the file is the one it was, so the faces around it that are not cut have it too. */
        private int placeOf(int place)
        {
            CutMesh.Mix mix = this.cut.places().get(place);
            int corner = mix.corner();

            return corner >= 0
                ? SkinnedCutter.this.wholePlaces[SkinnedCutter.this.cornerVertices[mix.corners()[corner]]]
                : this.newPlaces.computeIfAbsent(place, (key) -> this.places.add(this.verticesOf(mix.corners()), mix.weights()));
        }

        /** A point at a place is lit as another one there when the vertices it is between are. */
        private int litOf(int place, int[] corners, float[] shares)
        {
            List<Integer> key = new ArrayList<>();

            for (int i = 0; i < corners.length; i++)
            {
                if (shares[i] == 1F)
                {
                    return SkinnedCutter.this.wholeLits[corners[i]];
                }

                if (shares[i] > ALIKE)
                {
                    key.add(SkinnedCutter.this.wholeLits[corners[i]]);
                }
            }

            key.sort(null);
            key.add(place);

            return this.newLits.computeIfAbsent(key, (each) ->
            {
                this.litCount += 1;

                return this.litCount - 1;
            });
        }

        /** A new place goes with all the bones of the vertices it is between. */
        private SkinnedCut.Pull[] pulls()
        {
            SkinnedCut.Pull[] known = SkinnedCutter.this.whole.pulls();
            List<Map<Integer, Float>> added = new ArrayList<>();

            for (int bone = 0; bone < known.length; bone++)
            {
                added.add(new TreeMap<>());
            }

            for (int place : this.newPlaces.values())
            {
                for (int i = place * SkinnedCut.CORNERS; i < (place + 1) * SkinnedCut.CORNERS; i++)
                {
                    this.pull(added, place, this.places.corners[i], this.places.shares[i]);
                }
            }

            SkinnedCut.Pull[] pulls = new SkinnedCut.Pull[known.length];

            for (int bone = 0; bone < pulls.length; bone++)
            {
                int at = known[bone].places().length;
                int[] places = Arrays.copyOf(known[bone].places(), at + added.get(bone).size());
                float[] weights = Arrays.copyOf(known[bone].weights(), places.length);

                for (Map.Entry<Integer, Float> entry : added.get(bone).entrySet())
                {
                    places[at] = entry.getKey();
                    weights[at] = entry.getValue();
                    at += 1;
                }

                pulls[bone] = new SkinnedCut.Pull(places, weights);
            }

            return pulls;
        }

        private void pull(List<Map<Integer, Float>> pulls, int place, int vertex, float share)
        {
            float all = 0F;

            for (int slot = vertex * SkinnedCut.SLOTS; slot < (vertex + 1) * SkinnedCut.SLOTS; slot++)
            {
                all += SkinnedCutter.this.weights[slot] > 0F && SkinnedCutter.this.bones[slot] >= 0 ? SkinnedCutter.this.weights[slot] : 0F;
            }

            for (int slot = vertex * SkinnedCut.SLOTS; slot < (vertex + 1) * SkinnedCut.SLOTS && share > 0F; slot++)
            {
                if (SkinnedCutter.this.weights[slot] > 0F && SkinnedCutter.this.bones[slot] >= 0)
                {
                    pulls.get(SkinnedCutter.this.bones[slot]).merge(place, SkinnedCutter.this.weights[slot] / all * share, Float::sum);
                }
            }
        }
    }
}
