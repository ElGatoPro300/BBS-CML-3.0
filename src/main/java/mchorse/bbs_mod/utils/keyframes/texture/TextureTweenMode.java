package mchorse.bbs_mod.utils.keyframes.texture;

public final class TextureTweenMode
{
    public static final int COLOR_BLEND = 0;
    public static final int PIXEL_DISSOLVE = 1;
    public static final int DISSIPATION = 2;
    public static final int DIRECT_REPLACEMENT = 3;

    private TextureTweenMode()
    {}

    public static int clamp(int mode)
    {
        return Math.max(COLOR_BLEND, Math.min(DIRECT_REPLACEMENT, mode));
    }

    public static boolean isTextureChannel(String channelId)
    {
        if (channelId == null || channelId.isEmpty())
        {
            return false;
        }

        return channelId.equals("texture") || channelId.endsWith("/texture");
    }
}
