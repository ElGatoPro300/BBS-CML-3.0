package mchorse.bbs_mod.film.converter.domain.cml2;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.Map;

/** How long the use of an item takes to show all of it: CML 2 counted its ticks, and 3.0 has how far it is, from 0 to 1. */
public final class Cml2ItemUse
{
    private static final float DEFAULT = 32F;
    private static final Map<String, Float> TICKS = Map.of("minecraft:bow", 20F, "minecraft:crossbow", 25F, "minecraft:trident", 10F);

    /** @param form the form of the item */
    public static float ticks(MapType form, MigrationContext context)
    {
        Float ticks = TICKS.get(form.getMap("stack").getString("id"));

        if (ticks == null)
        {
            context.issue("approximation", "item_use_time");
        }

        return ticks == null ? DEFAULT : ticks;
    }

    private Cml2ItemUse()
    {}
}
