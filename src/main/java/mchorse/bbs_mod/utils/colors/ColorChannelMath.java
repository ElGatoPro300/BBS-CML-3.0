package mchorse.bbs_mod.utils.colors;

import mchorse.bbs_mod.utils.MathUtils;

/**
 * Pure domain math for color picker channel conversions, clamping, and hex validation.
 */
public final class ColorChannelMath
{
    public static int getChannelMax(ColorPickerMode mode, int channel)
    {
        if (mode == ColorPickerMode.HSV)
        {
            return channel == 0 ? 360 : 100;
        }

        return 255;
    }

    public static int[] readChannels(Color rgb, Color hsv, ColorPickerMode mode)
    {
        if (mode == ColorPickerMode.HSV)
        {
            return new int[] {
                Math.round(MathUtils.clamp(hsv.r, 0F, 1F) * 360F),
                Math.round(MathUtils.clamp(hsv.g, 0F, 1F) * 100F),
                Math.round(MathUtils.clamp(hsv.b, 0F, 1F) * 100F),
                Math.round(MathUtils.clamp(rgb.a, 0F, 1F) * 100F)
            };
        }

        return new int[] {
            Math.round(MathUtils.clamp(rgb.r, 0F, 1F) * 255F),
            Math.round(MathUtils.clamp(rgb.g, 0F, 1F) * 255F),
            Math.round(MathUtils.clamp(rgb.b, 0F, 1F) * 255F),
            Math.round(MathUtils.clamp(rgb.a, 0F, 1F) * 255F)
        };
    }

    public static void applyChannel(Color rgb, Color hsv, ColorPickerMode mode, int channel, float value)
    {
        int max = getChannelMax(mode, channel);
        float normalized = MathUtils.clamp(value / (float) max, 0F, 1F);

        if (mode == ColorPickerMode.HSV)
        {
            if (channel == 0)
            {
                hsv.r = normalized;
            }
            else if (channel == 1)
            {
                hsv.g = normalized;
            }
            else if (channel == 2)
            {
                hsv.b = normalized;
            }

            Colors.HSVtoRGB(rgb, hsv.r, hsv.g, hsv.b);
            rgb.a = hsv.a;
        }
        else
        {
            if (channel == 0)
            {
                rgb.r = normalized;
            }
            else if (channel == 1)
            {
                rgb.g = normalized;
            }
            else if (channel == 2)
            {
                rgb.b = normalized;
            }

            Colors.RGBtoHSV(hsv, rgb.r, rgb.g, rgb.b);
            hsv.a = rgb.a;
        }
    }

    public static void applyAlpha(Color rgb, Color hsv, ColorPickerMode mode, float value)
    {
        int max = getChannelMax(mode, 3);
        float normalized = MathUtils.clamp(value / (float) max, 0F, 1F);

        rgb.a = normalized;
        hsv.a = normalized;
    }

    public static boolean isCompleteHex(String raw)
    {
        String stripped = stripHexPrefix(raw);

        if (stripped == null)
        {
            return false;
        }

        int len = stripped.length();

        if (len != 6 && len != 8)
        {
            return false;
        }

        for (int i = 0; i < len; i++)
        {
            char c = stripped.charAt(i);
            boolean hex = (c >= '0' && c <= '9')
                || (c >= 'a' && c <= 'f')
                || (c >= 'A' && c <= 'F');

            if (!hex)
            {
                return false;
            }
        }

        return true;
    }

    /**
     * Parse a hex string from clipboard or text input; returns null if the string is not
     * a valid 6- or 8-digit hex color.
     */
    public static Integer tryParseHex(String raw)
    {
        if (!isCompleteHex(raw))
        {
            return null;
        }

        return Colors.parse(raw.trim());
    }

    private static String stripHexPrefix(String raw)
    {
        if (raw == null)
        {
            return null;
        }

        String trimmed = raw.trim();

        if (trimmed.startsWith("#"))
        {
            trimmed = trimmed.substring(1);
        }

        return trimmed;
    }

    private ColorChannelMath()
    {}
}
