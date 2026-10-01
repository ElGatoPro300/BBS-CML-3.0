import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.effects.color.mask.ColorMaskCodec;
import mchorse.bbs_mod.effects.color.mask.ColorMaskEvaluator;
import mchorse.bbs_mod.effects.color.mask.ColorMaskInterpolation;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask.Shape;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask.Vector;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.InterpContext;

/** Pure Java contract checks; no model renderer or Minecraft dependency. */
public final class ColorMaskCheck
{
    private static void check(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static void weight(SpatialColorMask mask, double x, double y, double z, float expected)
    {
        float actual = ColorMaskEvaluator.weight(mask, x, y, z);

        check(Math.abs(actual - expected) < 0.00001F, "Mask weight: expected " + expected + ", got " + actual);
    }

    public static void main(String[] args)
    {
        SpatialColorMask box = new SpatialColorMask(true, Shape.BOX, Vector.ZERO, Vector.ZERO, new Vector(2F, 4F, 6F), 0F);
        SpatialColorMask ellipse = new SpatialColorMask(true, Shape.ELLIPSOID, Vector.ZERO, Vector.ZERO, box.size(), 0F);

        weight(SpatialColorMask.DISABLED, 100D, -100D, 100D, 1F);
        weight(box, 0D, 0D, 0D, 1F);
        weight(box, 1D, 2D, 3D, 1F);
        weight(box, 1.001D, 0D, 0D, 0F);
        weight(box, Double.NaN, 0D, 0D, 0F);
        weight(ellipse, 0D, 2D, 0D, 1F);
        weight(ellipse, 0.9D, 1.8D, 0D, 0F);
        weight(box, 0.9D, 1.8D, 0D, 1F);

        SpatialColorMask soft = new SpatialColorMask(true, Shape.ELLIPSOID, Vector.ZERO, Vector.ZERO, box.size(), 0.5F);

        weight(soft, 0.5D, 0D, 0D, 1F);
        weight(soft, 0.75D, 0D, 0D, 0.5F);
        weight(soft, 1D, 0D, 0D, 0F);
        weight(soft, 0D, 1.5D, 0D, 0.5F);
        weight(new SpatialColorMask(true, Shape.BOX, Vector.ZERO, Vector.ZERO, box.size(), 0.5F), 0.75D, 1.5D, 0D, 0.5F);
        weight(new SpatialColorMask(true, Shape.BOX, Vector.ZERO, Vector.ZERO, Vector.ZERO, 0F), 0D, 0D, 0D, 0F);

        SpatialColorMask moved = new SpatialColorMask(true, Shape.BOX, new Vector(5F, -2F, 10F),
            new Vector(0F, 0F, 90F), box.size(), 0F);

        weight(moved, 6.5D, -2D, 10D, 1F);
        weight(moved, 5D, -0.5D, 10D, 0F);
        checkRotations();
        check(ColorMaskCodec.decode(ColorMaskCodec.encode(moved)).equals(moved), "Codec round trip");
        check(ColorMaskCodec.decode(ColorMaskCodec.encode(soft)).equals(soft), "Ellipsoid and softness round trip");
        check(ColorMaskCodec.decode(null).equals(SpatialColorMask.DISABLED), "Missing mask is disabled");
        check(ColorMaskCodec.decode(new StringType("invalid")).equals(SpatialColorMask.DISABLED), "Malformed payload");
        MapType unknown = ColorMaskCodec.encode(moved);
        unknown.putString("shape", "future-shape");
        check(!ColorMaskCodec.decode(unknown).enabled(), "Unknown shape must not select a different volume");
        SpatialColorMask invalid = new SpatialColorMask(true, null, new Vector(Float.NaN, 0F, 0F), null,
            new Vector(-2F, Float.POSITIVE_INFINITY, 6F), Float.NaN);
        check(invalid.position().equals(Vector.ZERO) && invalid.size().x() == 2F && invalid.softness() == 0F, "Sanitize invalid data");
        weight(invalid, 0D, 0D, 0D, 0F);
        checkInterpolation(box, moved);
        System.out.println("Color masks: shapes, transforms, soft edges, degenerate data, codec and interpolation passed.");
    }

    private static void checkRotations()
    {
        /* Forward rotations generate points independently of the evaluator's inverse. */
        double x = 0.3D;
        double y = 0.8D;
        double z = 1.2D;
        double rx = Math.toRadians(30D);
        double ry = Math.toRadians(40D);
        double rz = Math.toRadians(50D);
        double y1 = Math.cos(rx) * y - Math.sin(rx) * z;
        double z1 = Math.sin(rx) * y + Math.cos(rx) * z;
        double x2 = Math.cos(ry) * x + Math.sin(ry) * z1;
        double z2 = -Math.sin(ry) * x + Math.cos(ry) * z1;
        double x3 = Math.cos(rz) * x2 - Math.sin(rz) * y1;
        double y3 = Math.sin(rz) * x2 + Math.cos(rz) * y1;
        SpatialColorMask transformed = new SpatialColorMask(true, Shape.ELLIPSOID, new Vector(5F, -2F, 10F),
            new Vector(30F, 40F, 50F), new Vector(2F, 4F, 6F), 0.5F);
        SpatialColorMask original = new SpatialColorMask(true, Shape.ELLIPSOID, Vector.ZERO, Vector.ZERO, transformed.size(), 0.5F);

        weight(transformed, x3 + 5D, y3 - 2D, z2 + 10D, ColorMaskEvaluator.weight(original, x, y, z));
    }

    private static void checkInterpolation(SpatialColorMask a, SpatialColorMask b)
    {
        IInterp linear = new IInterp()
        {
            @Override
            public double interpolate(InterpContext context)
            {
                return context.a + (context.b - context.a) * context.x;
            }

            @Override
            public String getKey()
            {
                return "linear";
            }

            @Override
            public int getKeyCode()
            {
                return 0;
            }
        };
        SpatialColorMask midpoint = ColorMaskInterpolation.interpolate(a, a, b, b, linear, 0.5F);

        check(midpoint.position().equals(new Vector(2.5F, -1F, 5F)), "Position interpolation");
        check(midpoint.rotation().z() == 45F, "Rotation interpolation");
        SpatialColorMask turns = new SpatialColorMask(false, Shape.ELLIPSOID, Vector.ZERO, new Vector(0F, 0F, 720F), a.size(), 1F);
        SpatialColorMask middle = ColorMaskInterpolation.interpolate(a, a, turns, turns, linear, 0.5F);

        check(middle.enabled() && middle.shape() == Shape.BOX && middle.rotation().z() == 360F && middle.softness() == 0.5F, "Discrete channels and full turns");
        check(ColorMaskInterpolation.interpolate(a, a, turns, turns, linear, 1F).equals(turns), "Next key switches discrete channels");
        check(midpoint.rotation().z() == 45F && a.position().equals(Vector.ZERO), "Snapshots remain independent");
    }
}
