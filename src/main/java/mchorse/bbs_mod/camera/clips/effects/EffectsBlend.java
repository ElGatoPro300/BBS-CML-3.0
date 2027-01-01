package mchorse.bbs_mod.camera.clips.effects;

/**
 * How much of the parameters of an effect are the ones of the clip that is being added. While a clip fades only the strength of the effect goes to
 * 0: the parameters keep what they are, since a grid or a pattern that also changed its size showed a jump in each frame. Between two clips at once
 * they go from one to the other by the part of the strength that each one gives.
 */
public final class EffectsBlend
{
    private EffectsBlend()
    {}

    /** @return the parameter that says how much there is of the effect of another one, or {@code null} when the parameter is an effect by itself */
    public static String strengthOf(String id)
    {
        int dot = id.indexOf('.');

        if (dot < 0 || EffectsClip.BLUR_RADIAL.equals(id) || EffectsClip.VINTAGE_DUST.equals(id))
        {
            return null;
        }

        String strength = switch (id.substring(0, dot))
        {
            case "grade", "lens", "color", "effects" -> null;
            case "letterbox" -> EffectsClip.LETTERBOX_SIZE;
            case "eye" -> EffectsClip.EYE_SIZE;
            default -> id.substring(0, dot) + ".strength";
        };

        return id.equals(strength) ? null : strength;
    }

    /**
     * @param before the strength that the effect has without the clip
     * @param target the one of the clip
     * @param factor how much of the clip there is
     */
    public static double share(double before, double target, double factor)
    {
        double added = Math.abs(target) * factor;
        double total = Math.abs(before) * (1D - factor) + added;

        return total <= 0D ? factor : added / total;
    }
}
