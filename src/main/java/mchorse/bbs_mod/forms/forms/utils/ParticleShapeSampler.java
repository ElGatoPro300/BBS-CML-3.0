package mchorse.bbs_mod.forms.forms.utils;

import mchorse.bbs_mod.forms.forms.VanillaParticleForm;

import java.util.Random;

/**
 * Pure domain geometric sampler for {@link VanillaParticleForm} emitter shapes
 * (Point, Box, Sphere, Ring, Cone) with optional surface/shell-only distribution.
 */
public final class ParticleShapeSampler
{
    public static void sampleOffset(
        int shape,
        float radius,
        boolean shell,
        float offsetX,
        float offsetY,
        float offsetZ,
        Random random,
        float[] outXYZ
    )
    {
        float r = Math.max(0F, radius);

        switch (shape)
        {
            case VanillaParticleForm.SHAPE_BOX -> sampleBox(r, shell, offsetX, offsetY, offsetZ, random, outXYZ);
            case VanillaParticleForm.SHAPE_SPHERE -> sampleSphere(r, shell, random, outXYZ);
            case VanillaParticleForm.SHAPE_RING -> sampleRing(r, shell, offsetY, random, outXYZ);
            case VanillaParticleForm.SHAPE_CONE -> sampleCone(r, shell, random, outXYZ);
            default ->
            {
                outXYZ[0] = (random.nextFloat() * 2F - 1F) * offsetX;
                outXYZ[1] = (random.nextFloat() * 2F - 1F) * offsetY;
                outXYZ[2] = (random.nextFloat() * 2F - 1F) * offsetZ;
            }
        }
    }

    private static void sampleBox(float radius, boolean shell, float ox, float oy, float oz, Random random, float[] out)
    {
        float hx = ox > 0F ? ox : radius;
        float hy = oy > 0F ? oy : radius;
        float hz = oz > 0F ? oz : radius;
        float x = (random.nextFloat() * 2F - 1F) * hx;
        float y = (random.nextFloat() * 2F - 1F) * hy;
        float z = (random.nextFloat() * 2F - 1F) * hz;

        if (shell)
        {
            int face = random.nextInt(6);

            switch (face)
            {
                case 0 -> x = -hx;
                case 1 -> x = hx;
                case 2 -> y = -hy;
                case 3 -> y = hy;
                case 4 -> z = -hz;
                default -> z = hz;
            }
        }

        out[0] = x;
        out[1] = y;
        out[2] = z;
    }

    private static void sampleSphere(float radius, boolean shell, Random random, float[] out)
    {
        double u = random.nextDouble() * 2D - 1D;
        double phi = random.nextDouble() * Math.PI * 2D;
        double sqrt = Math.sqrt(Math.max(0D, 1D - u * u));
        double dist = shell ? radius : radius * Math.cbrt(random.nextDouble());

        out[0] = (float) (sqrt * Math.cos(phi) * dist);
        out[1] = (float) (u * dist);
        out[2] = (float) (sqrt * Math.sin(phi) * dist);
    }

    private static void sampleRing(float radius, boolean shell, float verticalSpread, Random random, float[] out)
    {
        double angle = random.nextDouble() * Math.PI * 2D;
        double dist = shell ? radius : radius * Math.sqrt(random.nextDouble());

        out[0] = (float) (Math.cos(angle) * dist);
        out[1] = (random.nextFloat() * 2F - 1F) * verticalSpread;
        out[2] = (float) (Math.sin(angle) * dist);
    }

    private static void sampleCone(float radius, boolean shell, Random random, float[] out)
    {
        double t = random.nextDouble();
        double y = t * radius;
        double ringRadius = t * radius * (shell ? 1D : Math.sqrt(random.nextDouble()));
        double angle = random.nextDouble() * Math.PI * 2D;

        out[0] = (float) (Math.cos(angle) * ringRadius);
        out[1] = (float) y;
        out[2] = (float) (Math.sin(angle) * ringRadius);
    }

    private ParticleShapeSampler()
    {}
}
