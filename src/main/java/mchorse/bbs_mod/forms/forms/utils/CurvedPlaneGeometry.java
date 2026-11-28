package mchorse.bbs_mod.forms.forms.utils;

import mchorse.bbs_mod.forms.forms.BillboardForm;

/**
 * Pure domain math for bending a flat billboard/video quad into an arc-length-preserving
 * horizontal or vertical cylindrical surface. Positive angles curve toward {@code +Z} (viewer);
 * negative angles curve away toward {@code -Z}.
 */
public final class CurvedPlaneGeometry
{
    public record CurveConfig(float degrees, int axis, int segments)
    {
        public boolean isCurved()
        {
            return Math.abs(this.degrees) > 0.01F;
        }

        public int clampedSegments()
        {
            return Math.max(4, Math.min(64, this.segments));
        }

        public boolean isVertical()
        {
            return this.axis == BillboardForm.CURVE_VERTICAL;
        }
    }

    public record Vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz)
    {}

    /**
     * Generates {@code (segments + 1) * 2} strip vertices paired as {@code [edgeA_i, edgeB_i]}
     * for {@code i = 0..segments}, preserving bilinear UV mapping and unit cylindrical normals.
     *
     * @param quadXY {@code [TLx, TLy, BRx, TLy, TLx, BRy, BRx, BRy]}
     * @param uvXY   {@code [uTL, vTL, uTR, vTR, uBL, vBL, uBR, vBR]}
     */
    public static Vertex[] buildStrip(float[] quadXY, float[] uvXY, CurveConfig config, float frontNz)
    {
        int segments = config.clampedSegments();
        float x0 = quadXY[0];
        float yTop = quadXY[1];
        float x1 = quadXY[2];
        float yBot = quadXY[5];
        float theta = (float) Math.toRadians(Math.max(-360F, Math.min(360F, config.degrees())));
        float sign = frontNz < 0F ? -1F : 1F;
        Vertex[] strip = new Vertex[(segments + 1) * 2];

        if (!config.isVertical())
        {
            float width = x1 - x0;
            float cx = (x0 + x1) * 0.5F;
            float radius = width / theta;

            for (int i = 0; i <= segments; i++)
            {
                float s = (float) i / (float) segments;
                float alpha = (s - 0.5F) * theta;
                float sin = (float) Math.sin(alpha);
                float cos = (float) Math.cos(alpha);
                float px = cx + radius * sin;
                float pz = radius * (1F - cos) * sign;
                float nx = -sin * sign;
                float nz = cos * sign;

                float uTop = lerp(uvXY[0], uvXY[2], s);
                float vTop = lerp(uvXY[1], uvXY[3], s);
                float uBot = lerp(uvXY[4], uvXY[6], s);
                float vBot = lerp(uvXY[5], uvXY[7], s);

                strip[i * 2] = new Vertex(px, yTop, pz, uTop, vTop, nx, 0F, nz);
                strip[i * 2 + 1] = new Vertex(px, yBot, pz, uBot, vBot, nx, 0F, nz);
            }
        }
        else
        {
            float height = yTop - yBot;
            float cy = (yTop + yBot) * 0.5F;
            float radius = height / theta;

            for (int i = 0; i <= segments; i++)
            {
                float s = (float) i / (float) segments;
                float alpha = (s - 0.5F) * theta;
                float sin = (float) Math.sin(alpha);
                float cos = (float) Math.cos(alpha);
                float py = cy + radius * sin;
                float pz = radius * (1F - cos) * sign;
                float ny = -sin * sign;
                float nz = cos * sign;

                /* s=0 is bottom (BL->BR), s=1 is top (TL->TR). */
                float uLeft = lerp(uvXY[4], uvXY[0], s);
                float vLeft = lerp(uvXY[5], uvXY[1], s);
                float uRight = lerp(uvXY[6], uvXY[2], s);
                float vRight = lerp(uvXY[7], uvXY[3], s);

                strip[i * 2] = new Vertex(x0, py, pz, uLeft, vLeft, 0F, ny, nz);
                strip[i * 2 + 1] = new Vertex(x1, py, pz, uRight, vRight, 0F, ny, nz);
            }
        }

        return strip;
    }

    private static float lerp(float a, float b, float t)
    {
        return a + (b - a) * t;
    }

    private CurvedPlaneGeometry()
    {}
}
