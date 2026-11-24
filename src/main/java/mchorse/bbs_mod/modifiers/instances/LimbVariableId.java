package mchorse.bbs_mod.modifiers.instances;

import mchorse.bbs_mod.modifiers.model.LimbTarget;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Id of a per-limb variable: {@code [bp.<uid>.]* limb.<bone>.<param>}. The optional
 * {@code bp.<uid>.} pairs are the body-part chain from the owner form down to the
 * form that has the bone (the same chain as {@link LimbTarget}), so two forms with a
 * bone of the same name do not collide. {@code limb.self.<param>} is the base of the
 * form at the end of the chain.
 *
 * <p>The id is read from the end, with the parameter ids a family knows, so bone
 * names with dots work and a parameter id may contain dots itself
 * ({@code transform.translate_x}). Body-part uids have no dots. Domain-pure.</p>
 *
 * @param chain body-part uids, empty for the owner form itself
 * @param bone  bone name, {@link #SELF} for the base of the form
 * @param param parameter id of the family
 */
public record LimbVariableId(List<String> chain, String bone, String param)
{
    public static final String LIMB = "limb.";
    public static final String BODY_PART = "bp.";
    public static final String SELF = "self";

    public LimbVariableId
    {
        chain = List.copyOf(chain);
    }

    public static String id(List<String> chain, String bone, String param)
    {
        StringBuilder id = new StringBuilder();

        for (String uid : chain)
        {
            id.append(BODY_PART).append(uid).append('.');
        }

        return id.append(LIMB).append(bone).append('.').append(param).toString();
    }

    /**
     * @param params parameter ids of the family; the longest one that ends the id wins
     * @return {@code null} when the id is not a limb variable of those parameters
     */
    public static LimbVariableId parse(String id, Collection<String> params)
    {
        if (id == null)
        {
            return null;
        }

        List<String> chain = new ArrayList<>();
        String rest = id;

        while (rest.startsWith(BODY_PART))
        {
            int end = rest.indexOf('.', BODY_PART.length());

            if (end <= BODY_PART.length())
            {
                return null;
            }

            chain.add(rest.substring(BODY_PART.length(), end));
            rest = rest.substring(end + 1);
        }

        if (!rest.startsWith(LIMB))
        {
            return null;
        }

        rest = rest.substring(LIMB.length());

        String match = null;

        for (String param : params)
        {
            boolean ends = rest.length() > param.length() + 1 && rest.endsWith("." + param);

            if (ends && (match == null || param.length() > match.length()))
            {
                match = param;
            }
        }

        if (match == null)
        {
            return null;
        }

        return new LimbVariableId(chain, rest.substring(0, rest.length() - match.length() - 1), match);
    }

    public boolean isSelf()
    {
        return SELF.equals(this.bone);
    }

    public String id()
    {
        return id(this.chain, this.bone, this.param);
    }

    /** The limb this variable is about, or {@code null} when the chain or the bone is not a valid target. */
    public LimbTarget toTarget()
    {
        if (this.bone.indexOf('/') >= 0)
        {
            return null;
        }

        return this.isSelf() ? LimbTarget.ofSelf(this.chain) : LimbTarget.ofBone(this.chain, this.bone);
    }
}
