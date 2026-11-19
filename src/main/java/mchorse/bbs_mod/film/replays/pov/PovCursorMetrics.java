package mchorse.bbs_mod.film.replays.pov;

import org.joml.Vector4f;

/** Pixel crop margins become immutable UVs and a bounded, aspect-preserving pointer size. */
public record PovCursorMetrics(float u, float v, float uw, float vh, float width, float height, float scale)
{
    private static float finite(float value)
    {
        return Float.isFinite(value) ? Math.max(0F, value) : 0F;
    }

    public static PovCursorMetrics sample(int textureWidth, int textureHeight, Vector4f crop, float scale)
    {
        float width = Math.max(1, textureWidth);
        float height = Math.max(1, textureHeight);
        float left = Math.min(width - 1F, finite(crop.x));
        float top = Math.min(height - 1F, finite(crop.y));
        float croppedWidth = width - left - Math.min(width - left - 1F, finite(crop.z));
        float croppedHeight = height - top - Math.min(height - top - 1F, finite(crop.w));
        scale = Float.isFinite(scale) ? Math.max(0.01F, Math.min(10F, scale)) : 1F;
        scale = Math.min(scale, 1024F / Math.max(croppedWidth, croppedHeight));
        return new PovCursorMetrics(left / width, top / height, croppedWidth / width, croppedHeight / height,
            croppedWidth * scale, croppedHeight * scale, scale);
    }
}
