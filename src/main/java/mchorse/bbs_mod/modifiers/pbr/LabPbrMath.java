package mchorse.bbs_mod.modifiers.pbr;

import mchorse.bbs_mod.utils.MathUtils;

/**
 * Pure LabPBR 1.3 and SEUS/OldPBR channel packing and luminance-derived normal map math.
 *
 * <p>LabPBR 1.3 specular layout:
 * R = perceptual smoothness (0..255),
 * G = reflectance F0 (10..229 dielectric ramp; 255 = albedo-tinted metal, avoiding hardcoded 230..254 metals),
 * B = subsurface scattering (0 = none, 65..255 = SSS),
 * A = emission (0..254 = emissive, 255 = none).</p>
 *
 * <p>SEUS / OldPBR specular layout:
 * R = smoothness (0..255),
 * G = metallic (0..255),
 * B = emission (0..255),
 * A = 255.</p>
 */
public final class LabPbrMath
{
    public static final float MAX_RELIEF_STRENGTH = 4F;

    private LabPbrMath()
    {}

    public static int[] packSpecularRgba(float smoothness, float metallic, float sss, float emission)
    {
        return packSpecularRgba(PbrFormat.LAB_PBR, smoothness, metallic, sss, emission);
    }

    /**
     * Packs the specular sliders (each 0..1) into RGBA bytes (0..255) for {@code format}.
     */
    public static int[] packSpecularRgba(PbrFormat format, float smoothness, float metallic, float sss, float emission)
    {
        float clampedSmoothness = MathUtils.clamp(smoothness, 0F, 1F);
        float clampedMetallic = MathUtils.clamp(metallic, 0F, 1F);
        float clampedSss = MathUtils.clamp(sss, 0F, 1F);
        float clampedEmission = MathUtils.clamp(emission, 0F, 1F);

        int r = Math.round(clampedSmoothness * 255F);

        if (format == PbrFormat.SEUS_PBR)
        {
            int g = Math.round(clampedMetallic * 255F);
            int b = Math.round(clampedEmission * 255F);

            return new int[] {r, g, b, 255};
        }

        int g = clampedMetallic <= 0F ? 10
            : clampedMetallic >= 1F ? 255
            : Math.round(10F + clampedMetallic * 219F);
        int b = clampedSss <= 0F ? 0 : Math.round(65F + clampedSss * 190F);
        int a = clampedEmission <= 0F ? 255 : Math.round(clampedEmission * 254F);

        return new int[] {r, g, b, a};
    }

    public static int[] deriveNormalMapArgb(float[] luminance, int width, int height, float relief)
    {
        return deriveNormalMapArgb(PbrFormat.LAB_PBR, luminance, width, height, relief);
    }

    /**
     * Derives a normal + height map from an albedo luminance grid scaled by {@code relief}.
     * LabPBR writes AO = 1.0 in B; SEUS/OldPBR writes true tangent-space normal Z in B.
     *
     * @return packed ARGB integers ({@code width * height})
     */
    public static int[] deriveNormalMapArgb(PbrFormat format, float[] luminance, int width, int height, float relief)
    {
        int[] out = new int[width * height];
        float strength = MathUtils.clamp(relief, 0F, 1F) * MAX_RELIEF_STRENGTH;
        boolean seus = format == PbrFormat.SEUS_PBR;

        for (int y = 0; y < height; y++)
        {
            int yUp = Math.max(y - 1, 0) * width;
            int yRow = y * width;
            int yDown = Math.min(y + 1, height - 1) * width;

            for (int x = 0; x < width; x++)
            {
                int xLeft = Math.max(x - 1, 0);
                int xRight = Math.min(x + 1, width - 1);

                float hl = luminance[xLeft + yRow];
                float hr = luminance[xRight + yRow];
                float hu = luminance[x + yUp];
                float hd = luminance[x + yDown];

                float nx = (hl - hr) * strength;
                float ny = (hd - hu) * strength;
                float nz = 1F;
                float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

                int r = Math.round(MathUtils.clamp(nx / length * 0.5F + 0.5F, 0F, 1F) * 255F);
                int g = Math.round(MathUtils.clamp(ny / length * 0.5F + 0.5F, 0F, 1F) * 255F);
                int b = seus ? Math.round(MathUtils.clamp(nz / length * 0.5F + 0.5F, 0F, 1F) * 255F) : 255;
                int a = Math.round(MathUtils.clamp(luminance[x + yRow], 0F, 1F) * 255F);

                out[x + yRow] = (a << 24) | (r << 16) | (g << 8) | b;
            }
        }

        return out;
    }
}
