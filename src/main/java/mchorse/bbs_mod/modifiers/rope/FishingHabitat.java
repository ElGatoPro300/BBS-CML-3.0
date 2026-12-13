package mchorse.bbs_mod.modifiers.rope;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the bubbles of a fishing line live, and where its wake and splashes appear: a list of blocks
 * and fluids, either the only places or the places they die in. An empty list lets them be anywhere.
 *
 * @param only whether the list is the only places, else it is the ones they die in
 * @param ids  the ids of blocks or fluids
 */
public record FishingHabitat(boolean only, List<String> ids)
{
    private static final String NAMESPACE = "minecraft:";

    /**
     * @param mode 0 for the only places, 1 for the ones they die in
     * @param list the ids with commas or spaces between them; one without a namespace is of the game
     */
    public static FishingHabitat of(float mode, String list)
    {
        return new FishingHabitat(Math.round(mode) <= 0, parse(list));
    }

    /** The ids of a stored list, each once and with its namespace. */
    public static List<String> parse(String list)
    {
        List<String> ids = new ArrayList<>();

        for (String part : list.split("[,\\s]+"))
        {
            String id = part.isEmpty() || part.contains(":") ? part : NAMESPACE + part;

            if (!id.isEmpty() && !ids.contains(id))
            {
                ids.add(id);
            }
        }

        return ids;
    }

    /**
     * @param block the id of the block of a place
     * @param fluid the id of the fluid there, empty for none: a waterlogged block counts as water
     */
    public boolean lets(String block, String fluid)
    {
        if (this.ids.isEmpty())
        {
            return true;
        }

        return this.only == (this.ids.contains(block) || this.ids.contains(fluid));
    }
}
