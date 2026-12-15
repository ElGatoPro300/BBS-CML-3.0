import mchorse.bbs_mod.film.capture.CaptureConditions;

/** Checks the area maths of the mob capture (flat and with height, size limits, distances in blocks). */
public final class CaptureConditionsCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        CaptureConditions flat = new CaptureConditions(32D, 100D, 64D, -50D, false);

        expect("origin is inside", flat.contains(100D, 64D, -50D));
        expect("edge is inside", flat.contains(132D, 64D, -50D));
        expect("past the edge is outside", !flat.contains(132.5D, 64D, -50D));
        expect("height is ignored when flat", flat.contains(100D, 300D, -50D));
        expect("flat distance", flat.distanceBlocks(103D, 0D, -46D) == 5);

        CaptureConditions sphere = new CaptureConditions(32D, 0D, 0D, 0D, true);

        expect("height counts in a sphere", !sphere.contains(0D, 40D, 0D));
        expect("inside the sphere", sphere.contains(10D, 20D, 10D));
        expect("sphere distance", sphere.distanceBlocks(0D, 3D, 4D) == 5);

        expect("size has a minimum", new CaptureConditions(1D, 0D, 0D, 0D, false).size == CaptureConditions.MIN_SIZE);
        expect("size has a maximum", new CaptureConditions(9999D, 0D, 0D, 0D, false).size == CaptureConditions.MAX_SIZE);

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("CaptureConditionsCheck passed");
    }

    private static void expect(String name, boolean condition)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAILED: " + name);
        }
    }
}
