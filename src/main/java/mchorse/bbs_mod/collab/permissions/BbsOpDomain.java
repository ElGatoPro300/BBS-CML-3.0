package mchorse.bbs_mod.collab.permissions;

/**
 * Editable feature domains controlled by per-player {@code /bbsop} grants.
 *
 * <p>A level-1 player with no explicit whitelist can edit every domain; once
 * an explicit grant is added for a player, only domains present in their
 * whitelist remain editable.</p>
 */
public enum BbsOpDomain
{
    MORPH("morph"),
    FILM("film"),
    RECORD("record"),
    MODEL_BLOCKS("model_blocks"),
    PARTICLES("particles"),
    MODEL_EDITOR("model_editor"),
    TEXTURES("textures"),
    AUDIO("audio"),
    UPLOAD("upload");

    public final String id;

    public static BbsOpDomain byId(String id)
    {
        if (id == null)
        {
            return null;
        }

        for (BbsOpDomain domain : values())
        {
            if (domain.id.equalsIgnoreCase(id))
            {
                return domain;
            }
        }

        return null;
    }

    BbsOpDomain(String id)
    {
        this.id = id;
    }

    public String translationKey()
    {
        return "bbs.collab.bbsop.domain." + this.id;
    }
}
