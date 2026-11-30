package mchorse.bbs_mod.modifiers.pbr;

/**
 * Target shader-pack PBR channel packing format for {@link MaterialModifier}.
 */
public enum PbrFormat
{
    LAB_PBR("labpbr"),
    SEUS_PBR("seus");

    public final String id;

    PbrFormat(String id)
    {
        this.id = id;
    }

    public static PbrFormat fromId(String id)
    {
        return SEUS_PBR.id.equals(id) ? SEUS_PBR : LAB_PBR;
    }
}
