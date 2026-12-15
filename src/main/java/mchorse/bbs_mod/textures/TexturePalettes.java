package mchorse.bbs_mod.textures;

import java.util.ArrayList;
import java.util.List;

/** The colour sets a palette starts from, and the text a palette goes through the clipboard as. */
public final class TexturePalettes
{
    public enum Preset
    {
        VANILLA(0x1f1f1f, 0xffffff, 0x8f3f20, 0xd87f33, 0xb02e26, 0xf9801d, 0x5e7c16, 0x835432, 0x3c44aa, 0x8932b8, 0x169c9c, 0x474f52,
            0x9c9d97, 0x33ebcb, 0xea323c, 0x00bfff, 0xffd700, 0x7cfc00),
        NATURE(0x1e3f20, 0x2d5a27, 0x3e7a33, 0x529a42, 0x6bbb55, 0x8ee06f, 0x3d2817, 0x5c3c21, 0x7f532f, 0xa06b3e, 0xc48954, 0xe4ab76,
            0x2b3a42, 0x3f5866, 0x56778a, 0x709bb0, 0x93c0d6, 0xc4e5f2),
        NETHER(0x1a0808, 0x380e0e, 0x5e1818, 0x8a2020, 0xbe2b2b, 0xf04824, 0xff7b00, 0xffb700, 0x301934, 0x4d134d, 0x800080, 0x9932cc,
            0x0d3b66, 0x006494, 0x00a6fb, 0x0582ca, 0x006466, 0x065a60),
        END(0x0b0813, 0x18122b, 0x271e3d, 0x392467, 0x5d3587, 0xa367b1, 0xdf826c, 0xebd9b4, 0xdbcfb0, 0xb8aa85, 0x8f825e, 0x61563b,
            0x103738, 0x1b5c5e, 0x298487, 0x45b3b6, 0x72e1e4, 0xaef7f9),
        PICO8(0x000000, 0x1d2b53, 0x7e2553, 0x008751, 0xab5236, 0x5f574f, 0xc2c3c7, 0xfff1e8, 0xff004d, 0xffa300, 0xffec27, 0x00e436,
            0x29adff, 0x83769c, 0xff77a8, 0xffccaa);

        private final int[] colors;

        Preset(int... rgb)
        {
            this.colors = new int[rgb.length];

            for (int i = 0; i < rgb.length; i++)
            {
                this.colors[i] = 0xff000000 | rgb[i];
            }
        }

        /** The colours as opaque ARGB. */
        public int[] colors()
        {
            return this.colors.clone();
        }
    }

    private TexturePalettes()
    {}

    /** One {@code #RRGGBB} per line, which is what other tools paste in as well. */
    public static String format(int[] colors)
    {
        StringBuilder text = new StringBuilder();

        for (int color : colors)
        {
            text.append(String.format("#%06X", color & 0xffffff)).append('\n');
        }

        return text.toString().trim();
    }

    /** The colours a text names, as opaque ARGB: six hexadecimal digits each, with or without {@code #}, split by lines, commas or semicolons. */
    public static int[] parse(String text)
    {
        List<Integer> colors = new ArrayList<>();

        if (text != null)
        {
            for (String part : text.split("[\r\n,;]+"))
            {
                String hex = part.trim().startsWith("#") ? part.trim().substring(1) : part.trim();

                if (hex.length() == 6)
                {
                    try
                    {
                        colors.add(0xff000000 | Integer.parseInt(hex, 16));
                    }
                    catch (NumberFormatException ignored)
                    {}
                }
            }
        }

        return colors.stream().mapToInt(Integer::intValue).toArray();
    }
}
