import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGradientAnchor;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGradientPaint;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.List;

/**
 * Checks, without a graphics context, the row that gives the coordinate along the gradient of a position of the geometry: 0 at the bottom of
 * the form and 1 at its top, moved by the translation (in heights of the form), turned around the pivot (in blocks), and measured from the
 * space of the geometry through the matrix of the group.
 */
public class OutlineGradientAxisCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static OutlineGradient gradient(float tx, float ty, float tz, float rx, float ry, float rz, float px, float py, float pz)
    {
        return OutlineGradient.of(List.of(new OutlineGradient.Stop(0xFFFFFFFF, 0F), new OutlineGradient.Stop(0xFF000000, 0.5F)), tx, ty, tz, rx, ry, rz, px, py, pz);
    }

    private static float at(Vector4f row, float x, float y, float z)
    {
        return row.x * x + row.y * y + row.z * z + row.w;
    }

    private static boolean near(float a, float b)
    {
        return Math.abs(a - b) < 1.0E-4F;
    }

    public static void main(String[] args)
    {
        ColorBounds person = new ColorBounds(-0.5D, 0D, -0.5D, 0.5D, 2D, 0.5D);
        ColorBounds below = new ColorBounds(-0.5D, -1D, -0.5D, 0.5D, 1D, 0.5D);
        Matrix4f identity = new Matrix4f();
        Vector4f plain = OutlineGradientPaint.row(gradient(0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F), person, identity);

        check(near(at(plain, 0F, 0F, 0F), 0F) && near(at(plain, 0F, 2F, 0F), 1F) && near(at(plain, 5F, 1F, -3F), 0.5F), "with no transform the coordinate is 0 at the bottom of the form and 1 at its top, and only the height counts");
        check(near(at(OutlineGradientPaint.row(gradient(0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F), below, identity), 0F, -1F, 0F), 0F) && near(at(OutlineGradientPaint.row(gradient(0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F), below, identity), 0F, 1F, 0F), 1F), "the bottom is the lowest point of the box, not the origin");

        /* A gradient of the owner on a body part: the part sits 2 blocks above the owner and is half its height, and the colors go on from the top of the owner */
        ColorBounds head = new ColorBounds(-0.25D, 0D, -0.25D, 0.25D, 1D, 0.25D);
        OutlineGradientAnchor anchor = new OutlineGradientAnchor(person, head, new Matrix4f().translate(0F, 2F, 0F));
        OutlineGradient inherited = gradient(0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F).asInherited();
        Vector4f own = OutlineGradientPaint.row(inherited, head, identity);
        Vector4f[] anchored = new Vector4f[1];

        OutlineGradientAnchor.with(anchor, () -> anchored[0] = OutlineGradientPaint.row(inherited, head, identity));
        check(near(at(own, 0F, 0F, 0F), 0F) && near(at(own, 0F, 1F, 0F), 1F), "without an anchor a gradient that comes from an owner is laid along the form it is drawn on");
        check(near(at(anchored[0], 0F, 0F, 0F), 1F) && near(at(anchored[0], 0F, 1F, 0F), 1.5F), "with an anchor the part goes on from the top of the owner: its bottom is where the owner ends");

        /* A layer grown by 0.05 blocks: the box of the owner grows by as much */
        ColorBounds grownHead = new ColorBounds(-0.3D, -0.05D, -0.3D, 0.3D, 1.05D, 0.3D);
        Vector4f[] grown = new Vector4f[1];

        OutlineGradientAnchor.with(anchor, () -> grown[0] = OutlineGradientPaint.row(inherited, grownHead, identity));
        check(near(at(grown[0], 0F, -2.05F, 0F), 0F) && near(at(grown[0], 0F, 0.05F, 0F), 1F), "a grown layer stretches the owner by the same growth: 0 at its grown bottom and 1 at its grown top");

        Vector4f moved = OutlineGradientPaint.row(gradient(0F, 0.25F, 0F, 0F, 0F, 0F, 0F, 0F, 0F), person, identity);

        check(near(at(moved, 0F, 1F, 0F), 0.5F - 0.25F) && near(at(OutlineGradientPaint.row(gradient(0F, 1F, 0F, 0F, 0F, 0F, 0F, 0F, 0F), person, identity), 0F, 1F, 0F), -0.5F), "the translation moves the colors up by that many heights of the form");

        Vector4f turned = OutlineGradientPaint.row(gradient(0F, 0F, 0F, 0F, 0F, 90F, 0F, 0F, 0F), person, identity);

        check(near(at(turned, -2F, 0F, 0F), 1F) && near(at(turned, 0F, 2F, 0F), 0F) && near(at(turned, 2F, 0F, 0F), -1F), "a quarter turn around Z lays the colors along the X axis, pointing the other way");

        Vector4f pivoted = OutlineGradientPaint.row(gradient(0F, 0F, 0F, 0F, 0F, 90F, 1F, 0F, 0F), person, identity);

        check(near(at(pivoted, 1F, 0F, 0F), 0F) && near(at(pivoted, -1F, 0F, 0F), 1F), "the pivot is the point that the rotation leaves where it is");

        Vector4f grouped = OutlineGradientPaint.row(gradient(0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F), person, new Matrix4f().translate(0F, 1F, 0F));

        check(near(at(grouped, 0F, 0F, 0F), 0.5F) && near(at(grouped, 0F, 1F, 0F), 1F), "a position of the geometry goes through the matrix of its group first");

        Vector4f flat = OutlineGradientPaint.row(gradient(0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F), new ColorBounds(0D, 0D, 0D, 1D, 0D, 1D), identity);

        check(Float.isFinite(flat.x) && Float.isFinite(flat.y) && Float.isFinite(flat.z) && Float.isFinite(flat.w), "a box with no height still gives a finite row");

        /* The colors of the vertices: by the coordinate of each position, with the opacity and the tint multiplied in */
        OutlineGradient ends = OutlineGradient.of(List.of(new OutlineGradient.Stop(0xFFFF0000, 0F), new OutlineGradient.Stop(0xFF0000FF, 0.5F)), 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F);
        Vector4f up = OutlineGradientPaint.row(ends, new ColorBounds(-0.5D, 0D, -0.5D, 0.5D, 1D, 0.5D), identity);
        byte[] colors = OutlineGradientPaint.vertexColors(new OutlineGradientPaint.Vertices(ends, up, 0.5F, 1F, 0.5F, 1F, false, false), new float[] {0F, 0F, 0F, 0F, 0.5F, 0F});

        check(colors.length == 8 && (colors[0] & 255) == 255 && (colors[1] & 255) == 0 && (colors[2] & 255) == 0 && (colors[3] & 255) >= 127 && (colors[3] & 255) <= 128, "a vertex at the bottom takes the first color, with the opacity in its alpha");
        check((colors[4] & 255) == 0 && (colors[6] & 255) == 255 && (colors[3] & 255) == (colors[7] & 255), "a vertex at half the height takes the second one, and the tint multiplies the color");
        check((OutlineGradientPaint.vertexColors(new OutlineGradientPaint.Vertices(ends, up, 1F, 1F, 1F, 1F, true, false), new float[] {0F, 0F, 0F})[0] & 255) == 255 && (OutlineGradientPaint.vertexColors(new OutlineGradientPaint.Vertices(ends, up, 1F, 1F, 1F, 1F, true, false), new float[] {0F, 0F, 0F})[2] & 255) == 255, "with the image alone shown the vertices are white");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("OutlineGradientAxisCheck OK");
    }
}
