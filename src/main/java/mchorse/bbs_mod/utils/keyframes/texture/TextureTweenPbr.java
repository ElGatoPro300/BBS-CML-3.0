package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.FilteredLink;
import mchorse.bbs_mod.utils.resources.MultiLink;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.util.Objects;

public final class TextureTweenPbr
{
    private static final int DEFAULT_NORMAL_RGBA = (128 << 24) | (128 << 16) | (255 << 8) | 255;
    private static final int DEFAULT_LAB_SPECULAR_RGBA = 0x00000000;
    private static final int DEFAULT_SEUS_SPECULAR_RGBA = 0x000000FF;

    private TextureTweenPbr()
    {}

    public static Link companionLink(Link baseLink, String suffix)
    {
        if (baseLink == null)
        {
            return null;
        }

        if (baseLink instanceof MultiLink multiLink)
        {
            if (multiLink.children.isEmpty())
            {
                return null;
            }

            MultiLink copy = (MultiLink) multiLink.copy();

            for (FilteredLink child : copy.children)
            {
                if (child.path != null)
                {
                    child.path = companionLink(child.path, suffix);
                }
            }

            copy.recalculateId();

            return copy;
        }

        if (baseLink.path == null)
        {
            return null;
        }

        int dot = baseLink.path.lastIndexOf('.');

        if (dot <= 0)
        {
            return null;
        }

        String path = baseLink.path.substring(0, dot) + suffix + baseLink.path.substring(dot);

        return new Link(baseLink.source, path);
    }

    public static boolean matchesLinkOrCompanion(Link candidate, Link target)
    {
        if (candidate == null || target == null)
        {
            return false;
        }

        if (Objects.equals(candidate, target)
            || Objects.equals(companionLink(candidate, "_n"), target)
            || Objects.equals(companionLink(candidate, "_s"), target))
        {
            return true;
        }

        if (candidate instanceof MultiLink multi)
        {
            for (FilteredLink child : multi.children)
            {
                if (child != null && matchesLinkOrCompanion(child.path, target))
                {
                    return true;
                }
            }
        }

        return false;
    }

    public static void blendNormal(
        Pixels normalA,
        Pixels normalB,
        Pixels albedoResult,
        Pixels destination,
        float progress,
        TextureTweenSettings settings,
        int seed,
        TextureCoordinates coordinates
    )
    {
        float clampedProgress = TextureTweenMask.clamp01(progress);

        for (int y = 0; y < destination.height; y++)
        {
            for (int x = 0; x < destination.width; x++)
            {
                int albedoAlpha = albedoResult.getRgba(x, y) & 0xFF;

                if (albedoAlpha <= 0)
                {
                    destination.setRgba(x, y, 0x00000000);
                    continue;
                }

                int rgbaA = normalA != null
                    ? TextureTweenBlender.sampleNearest(normalA, x, y, destination.width, destination.height)
                    : DEFAULT_NORMAL_RGBA;
                int rgbaB = normalB != null
                    ? TextureTweenBlender.sampleNearest(normalB, x, y, destination.width, destination.height)
                    : DEFAULT_NORMAL_RGBA;
                float weightB = TextureTweenMask.computePbrChannelWeight(
                    x,
                    y,
                    destination.width,
                    destination.height,
                    clampedProgress,
                    settings,
                    seed,
                    coordinates
                );

                destination.setRgba(x, y, interpolateNormalPixel(rgbaA, rgbaB, weightB, albedoAlpha));
            }
        }
    }

    public static void blendSpecular(
        Pixels specularA,
        Pixels specularB,
        Pixels albedoA,
        Pixels albedoB,
        Pixels albedoResult,
        Pixels destination,
        float progress,
        TextureTweenSettings settings,
        int seed,
        TextureCoordinates coordinates
    )
    {
        float clampedProgress = TextureTweenMask.clamp01(progress);
        int mode = settings.getMode();
        boolean activePbrGlow = settings.isFlash() && settings.isPbrGlow() && settings.getPbrGlowStrength() > 0F;
        float glowStrength = settings.getPbrGlowStrength();
        int pbrFormat = settings.getPbrFormat();
        boolean writeLabPbr = TextureTweenPbrFormat.writesLabPbr(pbrFormat);
        boolean writeSeusPbr = TextureTweenPbrFormat.writesSeusPbr(pbrFormat);
        boolean nonReplaceDissipation = mode == TextureTweenMode.DISSIPATION && !settings.isReplace();
        int defaultSpecular = !writeLabPbr && writeSeusPbr ? DEFAULT_SEUS_SPECULAR_RGBA : DEFAULT_LAB_SPECULAR_RGBA;

        for (int y = 0; y < destination.height; y++)
        {
            for (int x = 0; x < destination.width; x++)
            {
                int outAlbedo = albedoResult.getRgba(x, y);
                int albedoAlpha = outAlbedo & 0xFF;

                if (albedoAlpha <= 0)
                {
                    destination.setRgba(x, y, 0x00000000);
                    continue;
                }

                int specRgbaA = specularA != null
                    ? TextureTweenBlender.sampleNearest(specularA, x, y, destination.width, destination.height)
                    : defaultSpecular;
                int specRgbaB = specularB != null
                    ? TextureTweenBlender.sampleNearest(specularB, x, y, destination.width, destination.height)
                    : defaultSpecular;
                float weightB = TextureTweenMask.computePbrChannelWeight(
                    x,
                    y,
                    destination.width,
                    destination.height,
                    clampedProgress,
                    settings,
                    seed,
                    coordinates
                );
                int mixed = lerpRawRgba(specRgbaA, specRgbaB, weightB);

                if (writeLabPbr)
                {
                    mixed = (mixed & 0xFFFFFF00) | sanitizeLabPbrEmissive(mixed & 0xFF);
                }

                if (activePbrGlow)
                {
                    boolean pixelChanges = nonReplaceDissipation;

                    if (!pixelChanges)
                    {
                        int colA = TextureTweenBlender.sampleNearest(albedoA, x, y, destination.width, destination.height);
                        int colB = TextureTweenBlender.sampleNearest(albedoB, x, y, destination.width, destination.height);

                        pixelChanges = colA != colB;
                    }

                    if (pixelChanges)
                    {
                        float flashWeight = TextureTweenMask.computeFlashWeight(
                            x,
                            y,
                            destination.width,
                            destination.height,
                            clampedProgress,
                            settings,
                            seed,
                            coordinates
                        );

                        if (flashWeight > 0F)
                        {
                            mixed = applyFlashEmission(mixed, flashWeight, glowStrength, writeLabPbr, writeSeusPbr);
                        }
                    }
                }

                destination.setRgba(x, y, mixed);
            }
        }
    }

    private static int applyFlashEmission(
        int rgba,
        float flashWeight,
        float glowStrength,
        boolean writeLabPbr,
        boolean writeSeusPbr
    )
    {
        int out = rgba;

        if (writeLabPbr)
        {
            /* LabPBR 1.3 stores emission in specular alpha (0-254, 255 = disabled). */
            int currentAlpha = sanitizeLabPbrEmissive(out & 0xFF);
            int boostAlpha = Math.round(flashWeight * glowStrength * 254F);
            int nextAlpha = Math.min(254, Math.max(currentAlpha, boostAlpha));

            out = (out & 0xFFFFFF00) | nextAlpha;
        }

        if (writeSeusPbr)
        {
            /* SEUS PBR (OldPBR) stores emission in specular blue (0-255). */
            int currentBlue = (out >>> 8) & 0xFF;
            int boostBlue = Math.round(flashWeight * glowStrength * 255F);
            int nextBlue = Math.min(255, Math.max(currentBlue, boostBlue));

            out = (out & 0xFFFF00FF) | (nextBlue << 8);
        }

        return out;
    }

    private static int interpolateNormalPixel(int rgbaA, int rgbaB, float t, int albedoAlpha)
    {
        float clampedT = TextureTweenMask.clamp01(t);

        float ax = (((rgbaA >>> 24) & 0xFF) / 255F) * 2F - 1F;
        float ay = (((rgbaA >>> 16) & 0xFF) / 255F) * 2F - 1F;
        float az = (((rgbaA >>> 8) & 0xFF) / 255F) * 2F - 1F;

        float bx = (((rgbaB >>> 24) & 0xFF) / 255F) * 2F - 1F;
        float by = (((rgbaB >>> 16) & 0xFF) / 255F) * 2F - 1F;
        float bz = (((rgbaB >>> 8) & 0xFF) / 255F) * 2F - 1F;

        float nx = ax + (bx - ax) * clampedT;
        float ny = ay + (by - ay) * clampedT;
        float nz = az + (bz - az) * clampedT;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

        if (length > 1.0E-5F)
        {
            nx /= length;
            ny /= length;
            nz /= length;
        }
        else
        {
            nx = 0F;
            ny = 0F;
            nz = 1F;
        }

        int outR = clampByte(Math.round((nx * 0.5F + 0.5F) * 255F));
        int outG = clampByte(Math.round((ny * 0.5F + 0.5F) * 255F));
        int outB = clampByte(Math.round((nz * 0.5F + 0.5F) * 255F));
        int aA = rgbaA & 0xFF;
        int bA = rgbaB & 0xFF;
        int heightAlpha = clampByte(Math.round(aA + (bA - aA) * clampedT));
        int outA = Math.min(albedoAlpha, heightAlpha);

        return (outR << 24) | (outG << 16) | (outB << 8) | outA;
    }

    private static int lerpRawRgba(int rgbaA, int rgbaB, float t)
    {
        float clampedT = TextureTweenMask.clamp01(t);
        int aR = (rgbaA >>> 24) & 0xFF;
        int aG = (rgbaA >>> 16) & 0xFF;
        int aB = (rgbaA >>> 8) & 0xFF;
        int aA = rgbaA & 0xFF;

        int bR = (rgbaB >>> 24) & 0xFF;
        int bG = (rgbaB >>> 16) & 0xFF;
        int bB = (rgbaB >>> 8) & 0xFF;
        int bA = rgbaB & 0xFF;

        int outR = clampByte(Math.round(aR + (bR - aR) * clampedT));
        int outG = clampByte(Math.round(aG + (bG - aG) * clampedT));
        int outB = clampByte(Math.round(aB + (bB - aB) * clampedT));
        int outA = clampByte(Math.round(aA + (bA - aA) * clampedT));

        return (outR << 24) | (outG << 16) | (outB << 8) | outA;
    }

    private static int sanitizeLabPbrEmissive(int alpha)
    {
        return alpha == 255 ? 0 : clampByte(alpha);
    }

    private static int clampByte(int value)
    {
        return Math.max(0, Math.min(255, value));
    }
}
