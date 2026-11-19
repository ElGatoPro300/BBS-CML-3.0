package mchorse.bbs_mod.utils.keyframes.texture;

public final class TextureTweenPbrFormat
{
    public static final int LAB_PBR = 0;
    public static final int SEUS_PBR = 1;
    public static final int BOTH = 2;

    private TextureTweenPbrFormat()
    {}

    public static int clamp(int format)
    {
        return Math.max(LAB_PBR, Math.min(BOTH, format));
    }

    public static boolean writesLabPbr(int format)
    {
        return format == LAB_PBR || format == BOTH;
    }

    public static boolean writesSeusPbr(int format)
    {
        return format == SEUS_PBR || format == BOTH;
    }
}
