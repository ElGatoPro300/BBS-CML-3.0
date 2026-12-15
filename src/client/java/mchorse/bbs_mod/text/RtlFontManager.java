package mchorse.bbs_mod.text;

/** Keeps the font of the right-to-left renderer loaded while the language needs it. */
public final class RtlFontManager
{
    private RtlFontManager()
    {}

    public static void ensureLoaded()
    {
        if (RtlTextEngine.isActive())
        {
            RtlAwtTextRenderer.ensureFont();
        }
    }

    /** Lets go of the font and of everything drawn with it, for when the language or the size of the font changes. */
    public static void invalidate()
    {
        RtlTextEngine.clearCache();
        RtlAwtTextRenderer.invalidate();
    }
}
