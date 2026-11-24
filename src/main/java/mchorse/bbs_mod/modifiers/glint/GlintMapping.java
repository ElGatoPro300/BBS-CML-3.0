package mchorse.bbs_mod.modifiers.glint;

/**
 * The space the glint texture is read in. {@link #FORM} reads it in the space of the whole form (the posed model), so
 * the pattern is one continuous mask over every limb, in the Form and in the Limb scope alike; {@link #UV} reads it in the
 * UV of the model, as vanilla does, so each face of the skin has its own piece of the pattern (the own program gives it the size per unit of the form that {@link #FORM} has, whatever the UV of the surface is). Only the own program of the
 * glint honours {@link #FORM}: a shader pack draws the program of its own, which reads the UV. Zero-UI.
 */
public enum GlintMapping
{
    FORM("form"),
    UV("uv");

    public final String id;

    public static GlintMapping fromId(String id)
    {
        for (GlintMapping mapping : values())
        {
            if (mapping.id.equals(id))
            {
                return mapping;
            }
        }

        return FORM;
    }

    GlintMapping(String id)
    {
        this.id = id;
    }
}
