package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a mesh is apart from where its corners are: its faces, which corners stand at one place, its edges and its last cuts. The meshes a joint or a shape key
 * makes out of the same faces share it. Zero-UI.
 */
final class MeshTopology
{
    /** Parts of a block that are told apart when two corners stand at one place, and parts of a unit for two normals. */
    private static final float SAME_PLACE = 10000F;
    private static final float SAME_NORMAL = 1000F;
    /** The same, for corners that were at one place in another mesh: a little more, so they do not go and come back by the rounding. */
    private static final float STILL_PLACE = 2F / SAME_PLACE;
    private static final float STILL_NORMAL = 5F / SAME_NORMAL;
    /** Blocks to the fourth power: a triangle with less than this cannot be seen, and has no side to be lit from. */
    private static final float NO_AREA = 1.0E-14F;
    /** How far the fourth corner of a parallelogram may be, in blocks and in parts of the texture. */
    private static final float STRAIGHT = 1.0E-4F;
    private static final int MAX_CUTS = 4;

    /** Corners with the same key are moved as one. A shape key can take two of them apart, so where they are with it counts too. */
    private record Place(String bone, int x, int y, int z, int restX, int restY, int restZ)
    {}

    private record Lit(int place, int x, int y, int z)
    {}

    final int pieces;
    final List<GeometryFace> faces = new ArrayList<>();
    /** The bone of each corner. */
    final String[] bones;
    /** The bones, each one once. */
    final List<String> names;

    /** The place of each corner, and one corner of each place; the same for the corners that are lit alike at one place. */
    final int[] places;
    final List<Integer> placeCorners = new ArrayList<>();
    final int[] normals;
    final List<Integer> normalCorners = new ArrayList<>();

    /** The edge that leaves each corner of each face. */
    final List<int[]> faceEdges = new ArrayList<>();
    /** The two places of each edge, the lower one first: an edge is walked from there by every face. */
    final List<int[]> edgePlaces = new ArrayList<>();
    final List<Float> edgeLengths = new ArrayList<>();

    /** From the one used last to the one used longest ago. */
    private final List<CutMesh> cuts = new ArrayList<>();

    /** Whether the six corners from one on are a face cut along its first diagonal, and flat, so its points are the same without the diagonal. */
    private static boolean isParallelogram(int at, float[] values, int size)
    {
        for (int i = 0; i < size; i++)
        {
            if (values[at * size + i] != values[(at + 3) * size + i] || values[(at + 2) * size + i] != values[(at + 4) * size + i])
            {
                return false;
            }
        }

        return isParallelogram(new int[] {at, at + 1, at + 2, at + 5}, values, size);
    }

    private static boolean isParallelogram(int[] corners, float[] values, int size)
    {
        for (int i = 0; i < size; i++)
        {
            float out = values[corners[0] * size + i] + values[corners[2] * size + i] - values[corners[1] * size + i] - values[corners[3] * size + i];

            if (!(Math.abs(out) <= STRAIGHT))
            {
                return false;
            }
        }

        return true;
    }

    private static float area(float[] positions, int corner)
    {
        Vector3f a = vector(positions, corner);

        return vector(positions, corner + 1).sub(a).cross(vector(positions, corner + 2).sub(a)).lengthSquared();
    }

    private static Vector3f vector(float[] values, int corner)
    {
        return new Vector3f(values[corner * 3], values[corner * 3 + 1], values[corner * 3 + 2]);
    }

    private static boolean areNear(float[] values, int a, int b, float distance)
    {
        return Math.abs(values[a * 3] - values[b * 3]) <= distance
            && Math.abs(values[a * 3 + 1] - values[b * 3 + 1]) <= distance
            && Math.abs(values[a * 3 + 2] - values[b * 3 + 2]) <= distance;
    }

    private static int round(float value, float parts)
    {
        return Math.round(value * parts);
    }

    /** @param rest the positions without joints nor shape keys, which the edges are measured with */
    MeshTopology(String[] bones, float[] positions, float[] normals, float[] uvs, List<int[]> pieces, float[] rest)
    {
        this.pieces = pieces.size();
        this.bones = bones;
        this.names = Arrays.stream(bones).distinct().toList();
        this.places = new int[bones.length];
        this.normals = new int[bones.length];

        for (int piece = 0; piece < pieces.size(); piece++)
        {
            int end = pieces.get(piece)[0] + pieces.get(piece)[1];

            for (int at = pieces.get(piece)[0]; at + 2 < end; at += 3)
            {
                boolean four = at + 5 < end && isParallelogram(at, positions, 3) && isParallelogram(at, normals, 3)
                    && isParallelogram(at, uvs, 2) && isParallelogram(at, rest, 3);

                if (area(rest, at) >= NO_AREA)
                {
                    this.faces.add(new GeometryFace(piece, at / 3, four ? new int[] {at, at + 1, at + 2, at + 5} : new int[] {at, at + 1, at + 2}));
                }

                at += four ? 3 : 0;
            }
        }

        this.weld(positions, normals, rest);
        this.join(rest);
    }

    private void weld(float[] positions, float[] normals, float[] rest)
    {
        Map<Place, Integer> places = new HashMap<>();
        Map<Lit, Integer> lit = new HashMap<>();

        for (GeometryFace face : this.faces)
        {
            for (int corner : face.corners())
            {
                int at = corner * 3;
                Place place = new Place(
                    this.bones[corner], round(positions[at], SAME_PLACE), round(positions[at + 1], SAME_PLACE), round(positions[at + 2], SAME_PLACE),
                    round(rest[at], SAME_PLACE), round(rest[at + 1], SAME_PLACE), round(rest[at + 2], SAME_PLACE)
                );

                this.places[corner] = places.computeIfAbsent(place, (key) ->
                {
                    this.placeCorners.add(corner);

                    return this.placeCorners.size() - 1;
                });

                Lit normal = new Lit(this.places[corner], round(normals[at], SAME_NORMAL), round(normals[at + 1], SAME_NORMAL), round(normals[at + 2], SAME_NORMAL));

                this.normals[corner] = lit.computeIfAbsent(normal, (key) ->
                {
                    this.normalCorners.add(corner);

                    return this.normalCorners.size() - 1;
                });
            }
        }
    }

    private void join(float[] rest)
    {
        Map<Long, Integer> known = new HashMap<>();

        for (GeometryFace face : this.faces)
        {
            int[] corners = face.corners();
            int[] edges = new int[corners.length];

            for (int i = 0; i < corners.length; i++)
            {
                int from = corners[i];
                int to = corners[(i + 1) % corners.length];
                int low = Math.min(this.places[from], this.places[to]);
                int high = Math.max(this.places[from], this.places[to]);

                edges[i] = known.computeIfAbsent((long) low << 32 | high, (key) ->
                {
                    this.edgePlaces.add(new int[] {low, high});
                    this.edgeLengths.add(vector(rest, from).distance(vector(rest, to)));

                    return this.edgePlaces.size() - 1;
                });
            }

            this.faceEdges.add(edges);
        }
    }

    /** Whether other positions of the same corners are still these faces: what was one place, one light or one parallelogram has to go on being so. */
    boolean fits(float[] positions, float[] normals, float[] uvs)
    {
        if (positions.length != this.bones.length * 3)
        {
            return false;
        }

        for (GeometryFace face : this.faces)
        {
            int[] corners = face.corners();

            for (int corner : corners)
            {
                if (!areNear(positions, corner, this.placeCorners.get(this.places[corner]), STILL_PLACE)
                    || !areNear(normals, corner, this.normalCorners.get(this.normals[corner]), STILL_NORMAL))
                {
                    return false;
                }
            }

            if (corners.length == 4 && !(isParallelogram(corners, positions, 3) && isParallelogram(corners, normals, 3) && isParallelogram(corners, uvs, 2)))
            {
                return false;
            }
        }

        return true;
    }

    CutMesh cut(int[] parts, boolean split)
    {
        for (int i = 0; i < this.cuts.size(); i++)
        {
            CutMesh cut = this.cuts.get(i);

            if (cut.isSplit() == split && Arrays.equals(cut.parts(), parts))
            {
                this.cuts.add(0, this.cuts.remove(i));

                return cut;
            }
        }

        CutMesh cut = new CutMesh(this, parts.clone(), split);

        this.cuts.add(0, cut);

        if (this.cuts.size() > MAX_CUTS)
        {
            this.cuts.remove(MAX_CUTS);
        }

        return cut;
    }
}
