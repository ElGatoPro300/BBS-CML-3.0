package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How the faces of a mesh are cut into cells, wherever their corners are: every point is a mix of the corners of its face. The points are kept in two ways: a
 * <em>place</em> is what a deform moves, once for all the faces around it, and a <em>point</em> is a place with a normal and a spot on the texture, so a hard
 * edge stays hard. Zero-UI.
 *
 * <p>Two faces that share an edge may need different cuts of it for their other side. The points one has and the other does not are <em>loose</em>: they stay on
 * the straight line between the ones both have, so the mesh does not open.</p>
 */
final class CutMesh
{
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

    /** Where a point of an edge is, whatever face looks at it: {@code step} counts in {@link GeometryMesh#MAX_PARTS} from its lower place. */
    private record OnEdge(int edge, int step)
    {}

    /** A light at a place: the one of a corner, or the ones of the two ends of the edge it is on. */
    private record Lit(int place, int low, int high)
    {}

    /** A place that follows two others. */
    record Loose(int place, int from, int to, float part)
    {}

    private final MeshTopology topology;
    private final int[] parts;
    private final boolean split;

    private final List<Mix> places = new ArrayList<>();
    private final List<Mix> normals = new ArrayList<>();
    private final List<Loose> loose = new ArrayList<>();
    /** When the cells share nothing, the cell of each place. */
    private final List<Integer> placeCells = new ArrayList<>();

    private final List<Mix> points = new ArrayList<>();
    private final List<int[]> pointPlaces = new ArrayList<>();

    private final List<FaceGrid> grids = new ArrayList<>();
    /** The face, the row and the column of each cell. */
    private final List<int[]> cells = new ArrayList<>();
    /** The four points of each cell; the first two are one in the cells at the tip of a triangle. */
    private final List<int[]> cellPoints = new ArrayList<>();

    private final Map<Integer, Integer> cornerPlaces = new HashMap<>();
    private final Map<OnEdge, Integer> edgePlaces = new HashMap<>();
    private final Map<Lit, Integer> knownNormals = new HashMap<>();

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

        for (int row = 0; !this.split && row <= grid.rows(); row++)
        {
            for (int column = 0; column <= grid.columns(); column++)
            {
                points[row][column] = row == 0 && column > 0 && grid.isTriangle() ? points[0][0] : this.addPoint(face, row, column);
            }
        }

        this.addLoose(parts, points, grid);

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
        int[] own = {points[row][column], points[row][column + 1], points[row + 1][column + 1], points[row + 1][column]};

        if (this.split)
        {
            own[0] = this.addPoint(face, row, column);
            own[1] = row == 0 && grid.isTriangle() ? own[0] : this.addPoint(face, row, column + 1);
            own[2] = this.addPoint(face, row + 1, column + 1);
            own[3] = this.addPoint(face, row + 1, column);
        }

        this.cells.add(new int[] {face, row, column});
        this.cellPoints.add(own);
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
            int step = Math.round(mix.weights()[forward ? next : side] * GeometryMesh.MAX_PARTS);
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

    /** The points along the edges of a face that has more of them there than the edge asks for. */
    private void addLoose(int[] parts, int[][] points, FaceGrid grid)
    {
        for (int side = 0; !this.split && side < 4; side++)
        {
            int from = grid.corners()[side];

            /* The first row of a triangle is one point */
            if (from == grid.corners()[(side + 1) % 4])
            {
                continue;
            }

            int size = side % 2 == 0 ? grid.columns() : grid.rows();
            int every = size / parts[from];

            for (int i = 0; i < size; i++)
            {
                int start = i / every * every;

                if (i != start)
                {
                    this.loose.add(new Loose(
                        this.placeAt(points, side, i, grid), this.placeAt(points, side, start, grid), this.placeAt(points, side, start + every, grid),
                        (float) (i - start) / every
                    ));
                }
            }
        }
    }

    /** The place of a point along a side of the grid, from its first corner. */
    private int placeAt(int[][] points, int side, int i, FaceGrid grid)
    {
        int point = switch (side)
        {
            case 0 -> points[0][i];
            case 1 -> points[i][grid.columns()];
            case 2 -> points[grid.rows()][grid.columns() - i];
            default -> points[grid.rows() - i][0];
        };

        return this.placeOf(point);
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

    List<Loose> loose()
    {
        return this.loose;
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

    int cellCount()
    {
        return this.cells.size();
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
