package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.client.rendering.holes.HoleTextures;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.utils.CurvedPlaneGeometry;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.ShapedStack;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.DeformedMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySheet;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePictures;
import mchorse.bbs_mod.modifiers.geometry.mesh.SheetHoles;
import mchorse.bbs_mod.modifiers.geometry.mesh.SheetPicture;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.function.Supplier;

/**
 * What a flat form is drawn on: a rectangle, with the curve of a billboard and what the geometry modifiers do to it. The image, its glint and both outlines are
 * all written through it, so they are always in the same place. It is made once in each draw, and a draw that waits in a queue keeps it. Render thread only.
 */
public final class FlatMesh
{
    /** The corners of a quad each triangle takes, for the side in front and for the one behind. */
    public static final int[] FRONT = {0, 2, 3, 0, 1, 2};
    public static final int[] BACK = {3, 0, 2, 0, 1, 2};

    /** On something that was squashed an outline does not get more than this part of its width back. */
    private static final float LEAST_STRETCH = 0.25F;
    /** The steps the stretch is told apart by, for each time it doubles: the silhouette of an image is found again for each width. */
    private static final float STEPS = 8F;

    /** A surface a little away from the one of a flat form, and the matrix it is drawn with. */
    public record Placed(Matrix4f matrix, GeometrySheet sheet)
    {}

    private final float[] quadXY;
    private final float[] uvXY;
    private final GeometrySheet sheet;
    private final float stretchX;
    private final float stretchY;
    private final float stretchZ;
    /** What is left out of it when it is drawn, or {@code null}, and the same with that cut. */
    private Holes holes;
    private Supplier<FlatMesh> cutter;
    private FlatMesh cut;

    /**
     * @param stack  where it is drawn, with what a geometry modifier does to all of it alike
     * @param quadXY the corners of the rectangle: top left, top right, bottom left, bottom right, each x then y
     * @param uvXY   the UV of the same corners
     * @param curve  how it is curved, or {@code null}
     */
    public static FlatMesh of(MatrixStack stack, float[] quadXY, float[] uvXY, CurvedPlaneGeometry.CurveConfig curve)
    {
        return of(stack, quadXY, uvXY, curve, true);
    }

    /** The same for the image a form is, and not for its outline: what is stuck to the form is stuck to it. */
    public static FlatMesh ofForm(MatrixStack stack, float[] quadXY, float[] uvXY, CurvedPlaneGeometry.CurveConfig curve)
    {
        Matrix4f matrix = stack.peek().getPositionMatrix();
        GeometryStream stream = FormUtilsClient.getProvider().getStream();
        BoneDeform deform = within(matrix);

        if (deform == null)
        {
            return of(stack, quadXY, uvXY, curve);
        }

        FlatMesh mesh = of(stack, quadXY, uvXY, curve);

        stream.note(FlatMesh.class, (surface) ->
        {
            DeformedMesh faces = mesh.cut().sheet.faces();

            if (faces != null)
            {
                surface.add(faces, deform.toRoot());
            }
        });

        return mesh;
    }

    private static FlatMesh of(MatrixStack stack, float[] quadXY, float[] uvXY, CurvedPlaneGeometry.CurveConfig curve, boolean whole)
    {
        Matrix4f matrix = new Matrix4f(stack.peek().getPositionMatrix());
        GeometryStream stream = FormUtilsClient.getProvider().getStream();

        return moved(
            matrix, ShapedStack.stretchOf(stack), within(matrix), quadXY, uvXY, curve, whole, false, stream == null ? null : stream.holes(), stream == null ? null : stream.pictures()
        );
    }

    /**
     * The same as {@link #FlatMesh}, with what it loses told apart when it can be.
     *
     * @param known    as in {@link GeometrySheet#moved}
     * @param pictures the ones of the holes that are kept from one draw to the next. It is only needed when something is done to its points
     */
    public static FlatMesh moved(
        Matrix4f matrix, Matrix4f stretch, BoneDeform deform, float[] quadXY, float[] uvXY, CurvedPlaneGeometry.CurveConfig curve, boolean whole, boolean behind,
        SheetHoles.Known known, HolePictures pictures
    )
    {
        Supplier<FlatMesh> cutter = () -> new FlatMesh(matrix, stretch, deform, quadXY, uvXY, curve, whole, behind, known);
        GeometrySheet rest = deform == null ? null : rest(quadXY, uvXY, curve);
        SheetPicture picture = rest == null ? null : rest.picture(deform, whole, behind, pictures);

        if (picture == null)
        {
            return cutter.get();
        }

        FlatMesh mesh = new FlatMesh(matrix, stretch, quadXY, uvXY, rest.shaped(deform).holed(picture));

        mesh.holes = new Holes(HoleTextures.of(picture.picture()), picture.amounts());
        mesh.cutter = cutter;

        return mesh;
    }

    private static GeometrySheet rest(float[] quadXY, float[] uvXY, CurvedPlaneGeometry.CurveConfig curve)
    {
        return curve != null && curve.isCurved() ? curved(quadXY, uvXY, curve) : straight(quadXY);
    }

    /** The same for what a text is on, in pixels of the font: it is not one image, so its blocks are as small as the ones of each letter. */
    public static FlatMesh ofText(MatrixStack stack, float x, float y, float width, float height)
    {
        float[] quadXY = {x, y, x + width, y, x, y + height, x + width, y + height};

        return of(stack, quadXY, new float[quadXY.length], null, false);
    }

    private static BoneDeform within(Matrix4f matrix)
    {
        GeometryStream stream = FormUtilsClient.getProvider().getStream();

        return stream == null ? null : stream.within(matrix);
    }

    /**
     * @param matrix  the one it is drawn with
     * @param stretch what a geometry modifier did, which the matrix has already, or {@code null}
     * @param deform  what one does to its points besides, or {@code null}
     * @param whole   as in {@link GeometrySheet#moved}, and so is {@code behind}
     */
    public FlatMesh(Matrix4f matrix, Matrix4f stretch, BoneDeform deform, float[] quadXY, float[] uvXY, CurvedPlaneGeometry.CurveConfig curve, boolean whole, boolean behind)
    {
        this(matrix, stretch, deform, quadXY, uvXY, curve, whole, behind, null);
    }

    /** @param known as in {@link GeometrySheet#moved} */
    public FlatMesh(
        Matrix4f matrix, Matrix4f stretch, BoneDeform deform, float[] quadXY, float[] uvXY, CurvedPlaneGeometry.CurveConfig curve, boolean whole, boolean behind, SheetHoles.Known known
    )
    {
        this(matrix, stretch, quadXY, uvXY, sheetOf(deform, quadXY, uvXY, curve, whole, behind, known));
    }

    private FlatMesh(Matrix4f matrix, Matrix4f stretch, float[] quadXY, float[] uvXY, GeometrySheet sheet)
    {
        this.quadXY = quadXY;
        this.uvXY = uvXY;
        this.sheet = sheet;

        Vector3f stretched = stretch == null ? new Vector3f(1F) : stretched(new Matrix4f(stretch).invert().mul(matrix), matrix);

        this.stretchX = step(stretched.x * this.sheet.stretchX());
        this.stretchY = step(stretched.y * this.sheet.stretchY());
        this.stretchZ = Math.max(LEAST_STRETCH, stretched.z);
    }

    private static GeometrySheet sheetOf(BoneDeform deform, float[] quadXY, float[] uvXY, CurvedPlaneGeometry.CurveConfig curve, boolean whole, boolean behind, SheetHoles.Known known)
    {
        GeometrySheet rest = deform == null && (curve == null || !curve.isCurved()) ? GeometrySheet.FLAT : rest(quadXY, uvXY, curve);

        return deform == null || rest.isFlat() ? rest : rest.moved(deform, whole, behind, known);
    }

    private static GeometrySheet straight(float[] quadXY)
    {
        float[] xs = {Math.min(quadXY[0], quadXY[2]), Math.max(quadXY[0], quadXY[2])};
        float[] ys = {Math.min(quadXY[1], quadXY[5]), Math.max(quadXY[1], quadXY[5])};

        if (!(xs[1] > xs[0] && ys[1] > ys[0]))
        {
            return GeometrySheet.FLAT;
        }

        float[] points = {xs[0], ys[0], 0F, xs[1], ys[0], 0F, xs[0], ys[1], 0F, xs[1], ys[1], 0F};
        float[] normals = {0F, 0F, 1F, 0F, 0F, 1F, 0F, 0F, 1F, 0F, 0F, 1F};

        return new GeometrySheet(xs, ys, points, normals);
    }

    private static GeometrySheet curved(float[] quadXY, float[] uvXY, CurvedPlaneGeometry.CurveConfig curve)
    {
        GeometrySheet straight = straight(quadXY);

        if (straight.isFlat())
        {
            return straight;
        }

        CurvedPlaneGeometry.Vertex[] strip = CurvedPlaneGeometry.buildStrip(quadXY, uvXY, curve, 1F);
        boolean vertical = curve.isVertical();
        /* A horizontal curve goes from the left to the right and a vertical one from the bottom to the top; the pairs go from the top and from the left */
        boolean leftToRight = quadXY[2] > quadXY[0];
        boolean bottomToTop = quadXY[1] > quadXY[5];
        int count = strip.length / 2;
        float[] lines = new float[count];
        float[] ends = vertical ? new float[] {quadXY[5], quadXY[1]} : new float[] {quadXY[0], quadXY[2]};
        float[] sides = vertical ? new float[] {quadXY[0], quadXY[2]} : new float[] {quadXY[5], quadXY[1]};
        boolean ascending = vertical ? bottomToTop : leftToRight;
        boolean firstIsLow = vertical ? leftToRight : !bottomToTop;
        float[] points = new float[strip.length * 3];
        float[] normals = new float[points.length];

        for (int i = 0; i < count; i++)
        {
            int from = ascending ? i : count - 1 - i;
            float part = (float) from / (count - 1);

            lines[i] = ends[0] * (1F - part) + ends[1] * part;

            for (int side = 0; side < 2; side++)
            {
                CurvedPlaneGeometry.Vertex vertex = strip[from * 2 + (firstIsLow ? side : 1 - side)];
                int at = (vertical ? i * 2 + side : side * count + i) * 3;

                points[at] = vertex.x();
                points[at + 1] = vertex.y();
                points[at + 2] = vertex.z();
                normals[at] = vertex.nx();
                normals[at + 1] = vertex.ny();
                normals[at + 2] = vertex.nz();
            }
        }

        float[] across = {Math.min(sides[0], sides[1]), Math.max(sides[0], sides[1])};

        return new GeometrySheet(vertical ? across : lines, vertical ? lines : across, points, normals);
    }

    /** @return the box around the rectangle, with its curve */
    public static ColorBounds bounds(float[] quadXY, float[] uvXY, CurvedPlaneGeometry.CurveConfig curve)
    {
        ColorBounds flat = VanillaFormColorPass.quadBounds(quadXY);

        if (!curve.isCurved())
        {
            return flat;
        }

        Vector3f min = new Vector3f((float) flat.maxX(), (float) flat.maxY(), (float) flat.minZ());
        Vector3f max = new Vector3f((float) flat.minX(), (float) flat.minY(), (float) flat.maxZ());

        for (CurvedPlaneGeometry.Vertex vertex : CurvedPlaneGeometry.buildStrip(quadXY, uvXY, curve, 1F))
        {
            min.min(new Vector3f(vertex.x(), vertex.y(), vertex.z()));
            max.max(new Vector3f(vertex.x(), vertex.y(), vertex.z()));
        }

        return new ColorBounds(min.x, min.y, min.z, max.x, max.y, max.z);
    }

    /** @return how many times further apart two lines along each side of the plane are, and two planes */
    private static Vector3f stretched(Matrix4f before, Matrix4f after)
    {
        Vector3f from = apart(before);
        Vector3f stretched = apart(after).div(from);

        return stretched.isFinite() ? stretched : new Vector3f(1F);
    }

    private static Vector3f apart(Matrix4f matrix)
    {
        Vector3f x = matrix.getColumn(0, new Vector3f());
        Vector3f y = matrix.getColumn(1, new Vector3f());
        float area = x.cross(y, new Vector3f()).length();

        return new Vector3f(area / y.length(), area / x.length(), Math.abs(matrix.determinant3x3()) / area);
    }

    private static float step(float stretch)
    {
        double octaves = Math.log(Math.max(LEAST_STRETCH, stretch)) / Math.log(2D);

        return (float) Math.pow(2D, Math.round(octaves * STEPS) / (double) STEPS);
    }

    public float[] quadXY()
    {
        return this.quadXY;
    }

    public float[] uvXY()
    {
        return this.uvXY;
    }

    /** What is left out of it by who draws it with a program that knows of them, or {@code null}. Who does not has to draw the one that is {@link #cut}. */
    public Holes holes()
    {
        return this.holes;
    }

    /** @return where a place of the rectangle is on the picture of the holes */
    public int spot(float x, float y)
    {
        return this.sheet.spot(x, y, 0);
    }

    /** @return the same with nothing to leave out: what is lost is not in it */
    public FlatMesh cut()
    {
        if (this.cutter == null)
        {
            return this;
        }

        this.cut = this.cut == null ? this.cutter.get() : this.cut;

        return this.cut;
    }

    /** @return the one its outlines and what goes over them are drawn on: this one, or the one that is {@link #cut} when their programs do not leave the holes out */
    public FlatMesh outlined()
    {
        return this.holes == null || Holes.areSupportedByBlocks() ? this : this.cut();
    }

    public GeometrySheet sheet()
    {
        return this.sheet;
    }

    /**
     * @param matrix   the one the form is drawn with
     * @param distance how far from it, on the side its z goes to
     */
    public Placed at(Matrix4f matrix, float distance)
    {
        return this.sheet.isFlat() ? new Placed(new Matrix4f(matrix).translate(0F, 0F, distance), this.sheet) : new Placed(matrix, this.sheet.away(distance));
    }

    /** @return how wide an outline has to be on the rectangle, across its columns, to be this wide where it is drawn */
    public float growX(float grow)
    {
        return grow / this.stretchX;
    }

    /** The same across its rows. */
    public float growY(float grow)
    {
        return grow / this.stretchY;
    }

    /** The same away from it. */
    public float growZ(float grow)
    {
        return grow / this.stretchZ;
    }

    /** Gives the rectangle as it is now, to be drawn with {@link #FRONT} or {@link #BACK}. */
    public void face(boolean front, float normalZ, GeometrySheet.Sink sink)
    {
        float[] quad = this.quadXY;

        this.sheet.write(front
            ? new float[] {quad[4], quad[5], 0F, quad[6], quad[7], 0F, quad[2], quad[3], 0F, quad[0], quad[1], 0F}
            : new float[] {quad[2], quad[3], 0F, quad[6], quad[7], 0F, quad[4], quad[5], 0F, quad[0], quad[1], 0F}, 0F, 0F, normalZ, sink);
    }

    /** @return the u of the image at a place of the rectangle */
    public float u(float x, float y)
    {
        return this.uv(x, y, 0);
    }

    /** @return the v of the image at a place of the rectangle */
    public float v(float x, float y)
    {
        return this.uv(x, y, 1);
    }

    private float uv(float x, float y, int channel)
    {
        float right = (x - this.quadXY[0]) / (this.quadXY[2] - this.quadXY[0]);
        float down = (y - this.quadXY[1]) / (this.quadXY[5] - this.quadXY[1]);
        float top = this.uvXY[channel] * (1F - right) + this.uvXY[2 + channel] * right;
        float bottom = this.uvXY[4 + channel] * (1F - right) + this.uvXY[6 + channel] * right;

        return top * (1F - down) + bottom * down;
    }
}
