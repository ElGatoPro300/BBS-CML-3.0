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
 * A host keeps its chain between calls; {@link #matches(Form)} tells whether the
 * tree still has the same shape and body part ids.
 */
public final class ModifierHostChain
{
    private static final ModifierHostChain EMPTY = new ModifierHostChain(
        Collections.emptyList(), Collections.emptyList(), new String[] {""}
    );

    private final List<Form> ancestors;
    /* parts.get(k) is the body part of ancestors.get(k) that leads towards the host. */
    private final List<BodyPart> parts;
    /* prefixes[k] leads from ancestors[k] to the host; the last entry is "". */
    private final String[] prefixes;
    private final String[] ids;
    /* List positions of the same parts, root first; property paths use these. */
    private final String[] positions;
    /* positionPaths[k] = positions from ancestors[k] to the host ("1/0/"); last is "". */
    private final String[] positionPaths;

    private ModifierHostChain(List<Form> ancestors, List<BodyPart> parts, String[] prefixes)
    {
        this.ancestors = ancestors;
        this.parts = parts;
        this.prefixes = prefixes;
        this.ids = new String[parts.size()];
        this.positions = new String[parts.size()];
        this.positionPaths = new String[parts.size() + 1];
        this.positionPaths[parts.size()] = "";

        for (int i = 0; i < this.ids.length; i++)
        {
            this.ids[i] = parts.get(i).getUid();
            this.positions[i] = parts.get(i).getId();
        }

        for (int i = this.ids.length - 1; i >= 0; i--)
        {
            this.positionPaths[i] = this.positions[i] + "/" + this.positionPaths[i + 1];
        }
    }

    public static ModifierHostChain of(Form host)
    {
        if (host == null || !(host.getParent() instanceof BodyPart))
        {
            return EMPTY;
        }

        List<Form> reversedOwners = new ArrayList<>();
        List<BodyPart> reversedParts = new ArrayList<>();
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
            reversedParts.add(part);
            current = owner;
        }

        if (reversedOwners.isEmpty())
        {
            return EMPTY;
        }

        Collections.reverse(reversedOwners);
        Collections.reverse(reversedParts);

        List<String> ids = new ArrayList<>(reversedParts.size());

        for (BodyPart part : reversedParts)
        {
            ids.add(part.getUid());
        }

        return new ModifierHostChain(reversedOwners, reversedParts, buildPrefixes(ids));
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

    /**
     * Whether this chain still describes {@code host}: same ancestors, same body
     * parts with the same ids, and the root is still a root (allocation-free).
     */
    public boolean matches(Form host)
    {
        Form current = host;

        for (int k = this.parts.size() - 1; k >= 0; k--)
        {
            BodyPart part = this.parts.get(k);

            if (current == null || current.getParent() != part || !part.getUid().equals(this.ids[k])
                || !part.getId().equals(this.positions[k]))
            {
                return false;
            }

            BodyPartManager manager = part.getManager();

            if (manager == null || manager.getOwner() != this.ancestors.get(k))
            {
                return false;
            }

            current = this.ancestors.get(k);
        }

        return current != null && !(current.getParent() instanceof BodyPart);
    }

    /**
     * Position path from ancestor {@code index} to the host (e.g. {@code 1/0/}),
     * the format of form property paths; {@code depth()} is the host (empty).
     */
    public String positionPathFrom(int index)
    {
        return this.positionPaths[index];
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
