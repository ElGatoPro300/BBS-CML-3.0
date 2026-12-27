package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How the faces of a mesh are cut into cells, wherever their corners are: every point is a mix of the corners of its face. The points are kept in two ways: a
 * <em>place</em> is what a deform moves, once for all the faces around it, and a <em>point</em> is a place with a normal and a spot on the texture, so a hard
 * edge stays hard. Zero-UI.
 *
 * <p>Two faces that share an edge may need different cuts of it for their other side, and still have the same points there: see {@link FaceGrid#pointAt}.</p>
 */
final class CutMesh
{
    /** How many coarse cuts are kept with a fine one. */
    private static final int MOST_COARSE = 8;
    /** The same for the pictures of holes: all the copies of a form share one. */
    private static final int MOST_SPOTS = 8;

    /** A mix of corners of the mesh. */
    record Mix(int[] corners, float[] weights)
    {
        /** @return the only corner it has, or -1 for one between several */
        int corner()
        {
            for (int i = 0; i < this.weights.length; i++)
            {
                if (this.weights[i] == 1F)
                {
                    return i;
                }
            }

            return -1;
        }

        /** @param values as many as {@code size} for each corner of the mesh */
        void write(float[] values, int size, float[] out, int at)
        {
            int only = this.corner();

            for (int i = 0; i < size; i++)
            {
                /* A corner is the one it was to the last bit, so what is not cut is drawn as it was */
                out[at + i] = only >= 0 ? values[this.corners[only] * size + i] : 0F;

                for (int j = 0; only < 0 && j < this.corners.length; j++)
                {
                    out[at + i] += values[this.corners[j] * size + i] * this.weights[j];
                }
            }
        }
    }

    /** Where a point of an edge is, whatever face looks at it: {@code step} counts the parts of the edge from its lower place. */
    private record OnEdge(int edge, int step)
    {}

    /** A light at a place: the one of a corner, or the ones of the two ends of the edge it is on. */
    private record Lit(int place, int low, int high)
    {}

    private final MeshTopology topology;
    private final int[] parts;
    private final boolean split;

    private final List<Mix> places = new ArrayList<>();
    private final List<Mix> normals = new ArrayList<>();
    /** When the cells share nothing, the cell of each place. */
    private final List<Integer> placeCells = new ArrayList<>();

    private final List<Mix> points = new ArrayList<>();
    private final List<int[]> pointPlaces = new ArrayList<>();

    private final List<FaceGrid> grids = new ArrayList<>();
    /** The points of each face by their row and column, when the cells share them; -1 where the one of another spot is drawn. */
    private final List<int[][]> gridPoints = new ArrayList<>();
    /** This one over some coarse ones of the same faces, from the one used last to the one used longest ago. */
    private final List<CutRefine> refines = new ArrayList<>();
    /** Where the corners of its triangles are on some pictures, from the one used longest ago to the last. */
    private final Map<HolePicture, int[]> spots = new LinkedHashMap<>(MOST_SPOTS, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<HolePicture, int[]> eldest)
        {
            return this.size() > MOST_SPOTS;
        }
    };
    /** The face, the row and the column of each cell. */
    private final List<int[]> cells = new ArrayList<>();
    /** The points around each cell, each one once: four, three at the tip of a triangle or where an edge has fewer parts, and even fewer when nothing is left of it. */
    private final List<int[]> cellPoints = new ArrayList<>();

    private final Map<Integer, Integer> cornerPlaces = new HashMap<>();
    private final Map<OnEdge, Integer> edgePlaces = new HashMap<>();
    private final Map<Lit, Integer> knownNormals = new HashMap<>();

    /** Each value once, in the order they come. */
    private static int[] distinct(int[] values)
    {
        int[] once = new int[values.length];
        int count = 0;

        for (int value : values)
        {
            boolean known = false;

            for (int i = 0; i < count; i++)
            {
                known |= once[i] == value;
            }

            if (!known)
            {
                once[count] = value;
                count += 1;
            }
        }

        return Arrays.copyOf(once, count);
    }

    CutMesh(MeshTopology topology, int[] parts, boolean split)
    {
        this.topology = topology;
        this.parts = parts;
        this.split = split;

        for (int face = 0; face < topology.faces.size(); face++)
        {
            this.cut(face);
        }
    }

    private void cut(int face)
    {
        int[] parts = Arrays.stream(this.topology.faceEdges.get(face)).map((edge) -> this.parts[edge]).toArray();
        FaceGrid grid = FaceGrid.of(parts);
        int[][] points = new int[grid.rows() + 1][grid.columns() + 1];

        this.grids.add(grid);
        this.gridPoints.add(points);

        for (int[] row : points)
        {
            Arrays.fill(row, -1);
        }

        for (int row = 0; row < grid.rows(); row++)
        {
            for (int column = 0; column < grid.columns(); column++)
            {
                this.addCell(face, grid, row, column, points);
            }
        }
    }

    private void addCell(int face, FaceGrid grid, int row, int column, int[][] points)
    {
        int[] around;

        if (this.split)
        {
            int first = this.addPoint(face, row, column);
            int second = row == 0 && grid.isTriangle() ? first : this.addPoint(face, row, column + 1);

            around = new int[] {first, second, this.addPoint(face, row + 1, column + 1), this.addPoint(face, row + 1, column)};
        }
        else
        {
            around = new int[] {
                this.sharePoint(face, grid, row, column, points), this.sharePoint(face, grid, row, column + 1, points),
                this.sharePoint(face, grid, row + 1, column + 1, points), this.sharePoint(face, grid, row + 1, column, points)
            };
        }

        this.cells.add(new int[] {face, row, column});
        this.cellPoints.add(distinct(around));
    }

    /** @param points the ones the face has already, or -1 */
    private int sharePoint(int face, FaceGrid grid, int row, int column, int[][] points)
    {
        int[] at = grid.pointAt(row, column);

        if (points[at[0]][at[1]] < 0)
        {
            points[at[0]][at[1]] = this.addPoint(face, at[0], at[1]);
        }

        return points[at[0]][at[1]];
    }

    private int addPoint(int face, int row, int column)
    {
        Mix mix = new Mix(this.topology.faces.get(face).corners(), this.grids.get(face).weights(row, column));
        int corner = mix.corner();
        int side = corner >= 0 ? -1 : sideOf(mix.weights());
        int place;
        Lit lit = null;

        if (this.split)
        {
            place = this.addPlace(mix);
        }
        else if (corner >= 0)
        {
            int from = mix.corners()[corner];

            place = this.cornerPlaces.computeIfAbsent(this.topology.places[from], (key) -> this.addPlace(mix));
            lit = new Lit(place, this.topology.normals[from], -1);
        }
        else if (side >= 0)
        {
            int next = (side + 1) % mix.corners().length;
            int edge = this.topology.faceEdges.get(face)[side];
            boolean forward = this.topology.edgePlaces.get(edge)[0] == this.topology.places[mix.corners()[side]];
            int step = Math.round(mix.weights()[forward ? next : side] * this.parts[edge]);
            int low = this.topology.normals[mix.corners()[forward ? side : next]];
            int high = this.topology.normals[mix.corners()[forward ? next : side]];

            place = this.edgePlaces.computeIfAbsent(new OnEdge(edge, step), (key) -> this.addPlace(mix));
            lit = new Lit(place, low, high);
        }
        else
        {
            place = this.addPlace(mix);
        }

        int normal = lit == null ? this.addNormal(mix) : this.knownNormals.computeIfAbsent(lit, (key) -> this.addNormal(mix));

        this.points.add(mix);
        this.pointPlaces.add(new int[] {place, normal});

        return this.points.size() - 1;
    }

    /** @return the corner the edge a point is on starts from, or -1 for a point inside of the face */
    private static int sideOf(float[] weights)
    {
        for (int i = 0; i < weights.length; i++)
        {
            int next = (i + 1) % weights.length;

            /* The sum is 1 but for the rounding, and a point inside is far from it */
            if (weights[i] > 0F && weights[next] > 0F && weights[i] + weights[next] > 1F - 0.25F / GeometryMesh.MAX_PARTS / GeometryMesh.MAX_PARTS)
            {
                return i;
            }
        }

        return -1;
    }

    private int addPlace(Mix mix)
    {
        this.places.add(mix);
        this.placeCells.add(this.cells.size());

        return this.places.size() - 1;
    }

    private int addNormal(Mix mix)
    {
        this.normals.add(mix);

        return this.normals.size() - 1;
    }

    int[] parts()
    {
        return this.parts;
    }

    boolean isSplit()
    {
        return this.split;
    }

    List<Mix> places()
    {
        return this.places;
    }

    List<Mix> normals()
    {
        return this.normals;
    }

    /** @return the cell a place is of, when they do not share them */
    int cellOfPlace(int place)
    {
        return this.placeCells.get(place);
    }

    /** @return how much a bone moves a place, 0 to 1 */
    float weight(int place, String bone)
    {
        if (this.topology.names.size() == 1)
        {
            return 1F;
        }

        Mix mix = this.places.get(place);
        float weight = 0F;

        for (int i = 0; i < mix.corners().length; i++)
        {
            weight += this.topology.bones[mix.corners()[i]].equals(bone) ? mix.weights()[i] : 0F;
        }

        return weight;
    }

    /** @param coarse another cut of the same faces, whose cells share their points */
    CutRefine over(CutMesh coarse)
    {
        CutRefine known = null;

        for (int i = 0; i < this.refines.size() && known == null; i++)
        {
            known = this.refines.get(i).coarse() == coarse ? this.refines.remove(i) : null;
        }

        this.refines.add(0, known == null ? new CutRefine(this, coarse) : known);

        if (this.refines.size() > MOST_COARSE)
        {
            this.refines.remove(MOST_COARSE);
        }

        return this.refines.get(0);
    }

    /** @return the point of a spot of the grid of a face, one that {@link FaceGrid#pointAt} gives */
    int pointAt(int face, int row, int column)
    {
        return this.gridPoints.get(face)[row][column];
    }

    int cellCount()
    {
        return this.cells.size();
    }

    /** @return the first cell of each face, and the end of the last one */
    int[] faceStarts()
    {
        int[] starts = new int[this.grids.size() + 1];

        for (int cell = 0; cell < this.cells.size(); cell++)
        {
            starts[this.faceOf(cell) + 1] = cell + 1;
        }

        return starts;
    }

    /**
     * @param picture one with a tile for each face
     * @return where each corner of the triangles of all the cells is on it, in the order they are written ({@link HolePicture#spot})
     */
    int[] spotsOn(HolePicture picture)
    {
        return this.spots.computeIfAbsent(picture, (key) ->
        {
            int[] spots = new int[this.cells.size() * 6];
            int count = 0;

            for (int cell = 0; cell < this.cells.size(); cell++)
            {
                int[] around = this.pointsOf(cell);

                for (int second = 1; second + 1 < around.length; second++)
                {
                    for (int i = 0; i < 3; i++)
                    {
                        float[] weights = this.weightsOf(around[i == 0 ? 0 : second + i - 1]);

                        spots[count] = picture.spot(this.faceOf(cell), weights[1] + weights[2], weights[2] + (weights.length == 4 ? weights[3] : 0F));
                        count += 1;
                    }
                }
            }

            return Arrays.copyOf(spots, count);
        });
    }

    int faceOf(int cell)
    {
        return this.cells.get(cell)[0];
    }

    int rowOf(int cell)
    {
        return this.cells.get(cell)[1];
    }

    int columnOf(int cell)
    {
        return this.cells.get(cell)[2];
    }

    FaceGrid gridOf(int face)
    {
        return this.grids.get(face);
    }

    int[] pointsOf(int cell)
    {
        return this.cellPoints.get(cell);
    }

    int pointCount()
    {
        return this.points.size();
    }

    int placeOf(int point)
    {
        return this.pointPlaces.get(point)[0];
    }

    int normalOf(int point)
    {
        return this.pointPlaces.get(point)[1];
    }

    /** @return how much of each corner of its face a point is */
    float[] weightsOf(int point)
    {
        return this.points.get(point).weights();
    }

    Vector3f position(GeometryMesh mesh, int point, Vector3f dest)
    {
        float[] position = new float[3];

        this.points.get(point).write(mesh.positions(), 3, position, 0);

        return dest.set(position);
    }

    Vector2f uv(GeometryMesh mesh, int point, Vector2f dest)
    {
        float[] uv = new float[2];

        this.writeUv(mesh, point, uv, 0);

        return dest.set(uv);
    }

    void writeUv(GeometryMesh mesh, int point, float[] out, int at)
    {
        this.points.get(point).write(mesh.uvs(), 2, out, at);
    }
}
