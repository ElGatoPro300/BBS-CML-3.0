package mchorse.bbs_mod.film.converter.domain.mineimator;

/** The simplex noise of the shakes. It keeps the single precision of Mine-imator, so a shake goes the same way as there. */
final class MineimatorNoise
{
    /** The usual order of the numbers from 0 to 255 for this noise. */
    private static final int[] ORDER = {
        151, 160, 137, 91, 90, 15, 131, 13, 201, 95, 96, 53, 194, 233, 7, 225,
        140, 36, 103, 30, 69, 142, 8, 99, 37, 240, 21, 10, 23, 190, 6, 148,
        247, 120, 234, 75, 0, 26, 197, 62, 94, 252, 219, 203, 117, 35, 11, 32,
        57, 177, 33, 88, 237, 149, 56, 87, 174, 20, 125, 136, 171, 168, 68, 175,
        74, 165, 71, 134, 139, 48, 27, 166, 77, 146, 158, 231, 83, 111, 229, 122,
        60, 211, 133, 230, 220, 105, 92, 41, 55, 46, 245, 40, 244, 102, 143, 54,
        65, 25, 63, 161, 1, 216, 80, 73, 209, 76, 132, 187, 208, 89, 18, 169,
        200, 196, 135, 130, 116, 188, 159, 86, 164, 100, 109, 198, 173, 186, 3, 64,
        52, 217, 226, 250, 124, 123, 5, 202, 38, 147, 118, 126, 255, 82, 85, 212,
        207, 206, 59, 227, 47, 16, 58, 17, 182, 189, 28, 42, 223, 183, 170, 213,
        119, 248, 152, 2, 44, 154, 163, 70, 221, 153, 101, 155, 167, 43, 172, 9,
        129, 22, 39, 253, 19, 98, 108, 110, 79, 113, 224, 232, 178, 185, 112, 104,
        218, 246, 97, 228, 251, 34, 242, 193, 238, 210, 144, 12, 191, 179, 162, 241,
        81, 51, 145, 235, 249, 14, 239, 107, 49, 192, 214, 31, 181, 199, 106, 157,
        184, 84, 204, 176, 115, 121, 50, 45, 127, 4, 150, 254, 138, 236, 205, 93,
        222, 114, 67, 29, 24, 72, 243, 141, 128, 195, 78, 66, 215, 61, 156, 180
    };
    private static final double SKEW_2 = 0.366025403D;
    private static final double UNSKEW_2 = 0.211324865D;
    private static final double SKEW_3 = 0.333333333D;
    private static final double UNSKEW_3 = 0.166666667D;

    private MineimatorNoise()
    {}

    static double at(double x)
    {
        float place = (float) x;
        int cell = (int) Math.floor(place);
        float inside = place - cell;

        return 0.25F * (corner(cell, inside) + corner(cell + 1, inside - 1F));
    }

    static double at(double x, double y)
    {
        float a = (float) x;
        float b = (float) y;
        float skew = (float) ((a + b) * SKEW_2);
        int i = (int) Math.floor(a + skew);
        int j = (int) Math.floor(b + skew);
        float back = (float) ((i + j) * UNSKEW_2);
        float x0 = a - (i - back);
        float y0 = b - (j - back);
        int step = x0 > y0 ? 1 : 0;

        return 40F * (corner(i, j, x0, y0)
            + corner(i + step, j + 1 - step, move(x0, step, UNSKEW_2), move(y0, 1 - step, UNSKEW_2))
            + corner(i + 1, j + 1, move(x0, 1, 2D * UNSKEW_2), move(y0, 1, 2D * UNSKEW_2)));
    }

    static double at(double x, double y, double z)
    {
        float a = (float) x;
        float b = (float) y;
        float c = (float) z;
        float skew = (float) ((a + b + c) * SKEW_3);
        int i = (int) Math.floor(a + skew);
        int j = (int) Math.floor(b + skew);
        int k = (int) Math.floor(c + skew);
        float back = (float) ((i + j + k) * UNSKEW_3);
        float x0 = a - (i - back);
        float y0 = b - (j - back);
        float z0 = c - (k - back);
        /* The corners of the cell go from the axis the place is furthest along to the one it is least */
        int rankX = (x0 >= y0 ? 1 : 0) + (x0 >= z0 ? 1 : 0);
        int rankY = (y0 > x0 ? 1 : 0) + (y0 >= z0 ? 1 : 0);
        int rankZ = 3 - rankX - rankY;
        float result = corner(i, j, k, x0, y0, z0);

        for (int corner = 1; corner <= 3; corner++)
        {
            int dx = rankX >= 3 - corner ? 1 : 0;
            int dy = rankY >= 3 - corner ? 1 : 0;
            int dz = rankZ >= 3 - corner ? 1 : 0;
            double shift = corner * UNSKEW_3;

            result += corner(i + dx, j + dy, k + dz, move(x0, dx, shift), move(y0, dy, shift), move(z0, dz, shift));
        }

        return 72F * result;
    }

    private static float move(float place, int step, double shift)
    {
        return (float) (place - step + shift);
    }

    private static int hash(int value)
    {
        return ORDER[value & 0xFF];
    }

    private static float corner(int i, float x)
    {
        int hash = hash(i) & 15;
        float slope = 1F + (hash & 7);
        float fade = 1F - x * x;

        fade *= fade;

        return fade * fade * ((hash & 8) == 0 ? slope : -slope) * x;
    }

    private static float corner(int i, int j, float x, float y)
    {
        int hash = hash(i + hash(j));
        float fade = 0.5F - x * x - y * y;
        float u = (hash & 7) < 4 ? x : y;
        float v = (hash & 7) < 4 ? y : x;

        if (fade < 0F)
        {
            return 0F;
        }

        fade *= fade;

        return fade * fade * (((hash & 1) == 0 ? u : -u) + ((hash & 2) == 0 ? 2F * v : -2F * v));
    }

    private static float corner(int i, int j, int k, float x, float y, float z)
    {
        int hash = hash(i + hash(j + hash(k))) & 15;
        float fade = 0.5F - x * x - y * y - z * z;
        float u = hash < 8 ? x : y;
        float v = hash < 4 ? y : hash == 12 || hash == 14 ? x : z;

        if (fade < 0F)
        {
            return 0F;
        }

        fade *= fade;

        return fade * fade * (((hash & 1) == 0 ? u : -u) + ((hash & 2) == 0 ? v : -v));
    }
}
