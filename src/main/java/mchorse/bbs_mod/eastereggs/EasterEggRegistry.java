package mchorse.bbs_mod.eastereggs;

import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Central domain registry of BBS CML achievements and easter eggs.
 *
 * <p>Add new jokes or secret milestones here alongside their client event overlay.</p>
 */
public final class EasterEggRegistry
{
    public static final String ID_CML_TOKEN = "cml_token";

    public static final EasterEggDefinition CML_TOKEN = new EasterEggDefinition(
        ID_CML_TOKEN,
        true,
        "bbs.ui.dashboard.cml_token.title",
        "bbs.ui.achievements.cml_token.description",
        "bbs.ui.achievements.cml_token.hint",
        Link.assets("textures/cml_token.png"),
        1D / 1000D
    );

    private static final Map<String, EasterEggDefinition> ENTRIES = new LinkedHashMap<>();

    static
    {
        register(CML_TOKEN);
    }

    private EasterEggRegistry()
    {}

    public static void register(EasterEggDefinition definition)
    {
        if (definition == null || definition.id() == null || definition.id().isEmpty())
        {
            return;
        }

        ENTRIES.put(definition.id(), definition);
    }

    public static List<EasterEggDefinition> all()
    {
        return Collections.unmodifiableList(new ArrayList<>(ENTRIES.values()));
    }

    public static EasterEggDefinition byId(String id)
    {
        return id == null ? null : ENTRIES.get(id);
    }
}
