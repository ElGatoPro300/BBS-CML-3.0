package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.BodyPartManager;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.LimbTarget;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Ancestors of the form being drawn (the playback "host"), root first, with the
 * {@link LimbTarget} chain prefix that leads from each ancestor down to the host.
 *
 * <p>A modifier owned by ancestor {@code k} reaches the host through targets
 * that start with {@link #prefixFrom(int) prefixFrom(k)}, e.g. {@code bp/3/limb/head}.
 * Hosts that are not nested share one empty instance (no allocation per frame).
 */
public final class ModifierHostChain
{
    private static final ModifierHostChain EMPTY = new ModifierHostChain(Collections.emptyList(), new String[] {""});

    private final List<Form> ancestors;
    /* prefixes[k] leads from ancestors[k] to the host; the last entry is "". */
    private final String[] prefixes;

    private ModifierHostChain(List<Form> ancestors, String[] prefixes)
    {
        this.ancestors = ancestors;
        this.prefixes = prefixes;
    }

    public static ModifierHostChain of(Form host)
    {
        if (host == null || !(host.getParent() instanceof BodyPart))
        {
            return EMPTY;
        }

        List<Form> reversedOwners = new ArrayList<>();
        List<String> reversedIds = new ArrayList<>();
        Form current = host;

        while (current.getParent() instanceof BodyPart part)
        {
            BodyPartManager manager = part.getManager();
            Form owner = manager == null ? null : manager.getOwner();

            if (owner == null)
            {
                break;
            }

            reversedOwners.add(owner);
            reversedIds.add(part.getId());
            current = owner;
        }

        if (reversedOwners.isEmpty())
        {
            return EMPTY;
        }

        Collections.reverse(reversedOwners);
        Collections.reverse(reversedIds);

        return new ModifierHostChain(reversedOwners, buildPrefixes(reversedIds));
    }

    /**
     * @param ids body part ids from the root ancestor down to the host
     * @return {@code ids.size() + 1} prefixes; entry {@code k} is the chain from
     *         ancestor {@code k} to the host ({@code bp/<id>/…/}), the last one is empty
     */
    static String[] buildPrefixes(List<String> ids)
    {
        String[] prefixes = new String[ids.size() + 1];

        prefixes[ids.size()] = "";

        for (int i = ids.size() - 1; i >= 0; i--)
        {
            prefixes[i] = LimbTarget.BODY_PART_SEGMENT + "/" + ids.get(i) + "/" + prefixes[i + 1];
        }

        return prefixes;
    }

    /**
     * Whether any ancestor of {@code host} owns modifiers (allocation-free).
     */
    public static boolean anyAncestorHasModifiers(Form host)
    {
        Form current = host;

        while (current != null && current.getParent() instanceof BodyPart part)
        {
            BodyPartManager manager = part.getManager();
            Form owner = manager == null ? null : manager.getOwner();

            if (owner == null)
            {
                return false;
            }

            if (owner.modifiers.size() > 0)
            {
                return true;
            }

            current = owner;
        }

        return false;
    }

    public int depth()
    {
        return this.ancestors.size();
    }

    public Form ancestor(int index)
    {
        return this.ancestors.get(index);
    }

    /**
     * @param index {@code 0…depth()}; {@code depth()} is the host itself (empty prefix)
     */
    public String prefixFrom(int index)
    {
        return this.prefixes[index];
    }
}
