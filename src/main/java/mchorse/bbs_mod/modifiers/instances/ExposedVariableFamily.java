package mchorse.bbs_mod.modifiers.instances;

import java.util.ArrayList;
import java.util.List;

/**
 * A family of per-limb variables of a modifier type: one variable for every limb the
 * form has and for each of the family's parameters, named {@code limb.<bone>.<param>}
 * (see {@link LimbVariableId}). The catalog shows one row for the family with
 * {@link #example()}; rules enumerate the limbs of the form themselves.
 *
 * @param id             stable identifier of the family
 * @param params         one descriptor per parameter; its {@code id} is the part after the bone
 * @param titleKey       localization key of the title of the catalog section
 * @param nameKey        localization key of the display name (the generic id, e.g. {@code var.limb.<bone>.phase})
 * @param descriptionKey localization key of the one-line description
 */
public record ExposedVariableFamily(String id, List<ExposedVariable> params, String titleKey, String nameKey, String descriptionKey)
{
    public ExposedVariableFamily
    {
        params = List.copyOf(params);
    }

    public List<String> paramIds()
    {
        List<String> ids = new ArrayList<>();

        for (ExposedVariable param : this.params)
        {
            ids.add(param.id());
        }

        return ids;
    }

    /** @return the parts of the id, or {@code null} when it does not belong to this family */
    public LimbVariableId parse(String variableId)
    {
        return LimbVariableId.parse(variableId, this.paramIds());
    }

    /** @return the descriptor of the parameter the id is about, or {@code null} when it does not belong to this family */
    public ExposedVariable find(String variableId)
    {
        LimbVariableId parsed = this.parse(variableId);

        if (parsed == null)
        {
            return null;
        }

        for (ExposedVariable param : this.params)
        {
            if (param.id().equals(parsed.param()))
            {
                return param;
            }
        }

        return null;
    }

    /** A generic id of the family for the catalog, e.g. {@code limb.<bone>.phase}. */
    public String example()
    {
        return LimbVariableId.LIMB + "<bone>." + (this.params.isEmpty() ? "" : this.params.get(0).id());
    }
}
