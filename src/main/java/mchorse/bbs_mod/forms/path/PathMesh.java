package mchorse.bbs_mod.forms.path;

import org.joml.Vector3f;

/** The triangles of a tube or a band along a curve: three corners each, that go around as seen from outside. */
public final class PathMesh
{
    /** A band is a very thin box, so that each of its sides has its own light and its outline has something to go around. */
    private static final float BAND_THICKNESS = 1F / 64F;

    private final float[] positions;
    private final float[] normals;
    private final float[] texCoords;
    private final Vector3f min = new Vector3f(Float.MAX_VALUE);
    private final Vector3f max = new Vector3f(-Float.MAX_VALUE);
    private int corners;

    /**
     * @param band whether it is a band and not a tube
     * @param width from side to side, in blocks
     * @param sides how many a tube has
     * @param smooth whether the light goes around a tube, or each of its sides is flat
     * @param repeatX how many times the image goes around
     * @param repeatY how many times the image is in a block of the curve
     * @param offsetX how much of the image it is turned
     * @param offsetY how much of the image it has moved along the curve
     */
    public record Style(boolean band, float width, int sides, boolean smooth, float repeatX, float repeatY, float offsetX, float offsetY)
    {}

    /** One side of what goes along the curve: its two edges, to the side and up, with their normals and where they are in the image. */
    private record Side(float x1, float y1, float x2, float y2, float nx1, float ny1, float nx2, float ny2, float u1, float u2)
    {}

    public static PathMesh create(PathCurve curve, Style style)
    {
        Side[] sides = style.band() ? createBand(style.width() / 2F) : createTube(style.width() / 2F, Math.max(3, style.sides()), style.smooth());
        int pieces = curve.getSize() - 1;
        PathMesh mesh = new PathMesh((pieces * sides.length * 2 + (curve.isClosed() ? 0 : sides.length * 2)) * 3);

        for (int i = 0; i < pieces; i++)
        {
            for (Side side : sides)
            {
                mesh.addPiece(curve, i, side, style);
            }
        }

        if (!curve.isClosed())
        {
            for (Side side : sides)
            {
                mesh.addEnd(curve, 0, side, style);
                mesh.addEnd(curve, pieces, side, style);
            }
        }

        return mesh;
    }

    private static Side[] createTube(float radius, int count, boolean smooth)
    {
        Side[] sides = new Side[count];

        for (int i = 0; i < count; i++)
        {
            float from = i / (float) count;
            float to = (i + 1F) / count;
            float x1 = (float) Math.sin(from * Math.PI * 2D);
            float y1 = (float) Math.cos(from * Math.PI * 2D);
            float x2 = (float) Math.sin(to * Math.PI * 2D);
            float y2 = (float) Math.cos(to * Math.PI * 2D);
            float x = (float) Math.sin((from + to) * Math.PI);
            float y = (float) Math.cos((from + to) * Math.PI);

            sides[i] = new Side(x1 * radius, y1 * radius, x2 * radius, y2 * radius, smooth ? x1 : x, smooth ? y1 : y, smooth ? x2 : x, smooth ? y2 : y, from, to);
        }

        return sides;
    }

    /** Both faces show the image from edge to edge, and the thin sides the color of the edge next to them. */
    private static Side[] createBand(float x)
    {
        float y = BAND_THICKNESS / 2F;

        return new Side[] {
            new Side(-x, y, x, y, 0F, 1F, 0F, 1F, 0F, 1F),
            new Side(x, y, x, -y, 1F, 0F, 1F, 0F, 1F, 1F),
            new Side(x, -y, -x, -y, 0F, -1F, 0F, -1F, 1F, 0F),
            new Side(-x, -y, -x, y, -1F, 0F, -1F, 0F, 0F, 0F)
        };
    }

    private PathMesh(int corners)
    {
        this.positions = new float[corners * 3];
        this.normals = new float[corners * 3];
        this.texCoords = new float[corners * 2];
    }

    private void addPiece(PathCurve curve, int index, Side side, Style style)
    {
        this.addCorner(curve, index, side, false, style);
        this.addCorner(curve, index + 1, side, true, style);
        this.addCorner(curve, index, side, true, style);
        this.addCorner(curve, index, side, false, style);
        this.addCorner(curve, index + 1, side, false, style);
        this.addCorner(curve, index + 1, side, true, style);
    }

    private void addCorner(PathCurve curve, int index, Side side, boolean second, Style style)
    {
        Vector3f normal = curve.getAcross(index, second ? side.nx2 : side.nx1, second ? side.ny2 : side.ny1);
        Vector3f place = this.getPlace(curve, index, second ? side.x2 : side.x1, second ? side.y2 : side.y1);

        this.add(place, normal, (second ? side.u2 : side.u1) * style.repeatX() + style.offsetX(), curve.getDistance(index) * style.repeatY() - style.offsetY());
    }

    private Vector3f getPlace(PathCurve curve, int index, float x, float y)
    {
        return curve.getAcross(index, x, y).mul(curve.getScale(index)).add(curve.getPoint(index));
    }

    /** What a side has of the lid of an end: the triangle that it makes with the middle. The lid shows the image once. */
    private void addEnd(PathCurve curve, int index, Side side, Style style)
    {
        boolean first = index == 0;
        Vector3f normal = curve.getTangent(index).mul(first ? -1F : 1F);
        float[][] corners = {{0F, 0F}, first ? new float[] {side.x1, side.y1} : new float[] {side.x2, side.y2}, first ? new float[] {side.x2, side.y2} : new float[] {side.x1, side.y1}};

        for (float[] corner : corners)
        {
            this.add(this.getPlace(curve, index, corner[0], corner[1]), normal, 0.5F + corner[0] / Math.max(0.0001F, style.width()), 0.5F - corner[1] / Math.max(0.0001F, style.width()));
        }
    }

    private void add(Vector3f place, Vector3f normal, float u, float v)
    {
        int at = this.corners * 3;

        for (int i = 0; i < 3; i++)
        {
            this.positions[at + i] = place.get(i);
            this.normals[at + i] = normal.get(i);
        }

        this.texCoords[this.corners * 2] = u;
        this.texCoords[this.corners * 2 + 1] = v;
        this.min.min(place);
        this.max.max(place);
        this.corners += 1;
    }

    public int getTriangles()
    {
        return this.corners / 3;
    }

    public float[] getPositions()
    {
        return this.positions;
    }

    public float[] getNormals()
    {
        return this.normals;
    }

    public float[] getTexCoords()
    {
        return this.texCoords;
    }

    public Vector3f getMin()
    {
        return this.min;
    }

    public Vector3f getMax()
    {
        return this.max;
    }
}
