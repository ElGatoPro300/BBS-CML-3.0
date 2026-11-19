package mchorse.bbs_mod.film.replays.pov.actions;

/** Opaque imported rich component with a readable fallback; no client types in the native model. */
public record PovText(String rich, String plain)
{
    public static PovText empty()
    {
        return new PovText("", "");
    }
}
