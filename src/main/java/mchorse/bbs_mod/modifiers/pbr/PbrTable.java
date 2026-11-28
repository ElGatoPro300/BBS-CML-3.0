package mchorse.bbs_mod.modifiers.pbr;

import mchorse.bbs_mod.modifiers.model.LimbTarget;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Accumulated synthetic PBR contributions for one evaluated form in stack order.
 */
public final class PbrTable
{
    private final List<Entry> entries = new ArrayList<>();

    public void contribute(PbrValues values, Collection<String> limbs, boolean whole, String materialFilter)
    {
        if (values == null || values.isNeutral())
        {
            return;
        }

        if (!whole && (limbs == null || limbs.isEmpty()))
        {
            return;
        }

        String filter = materialFilter == null ? "" : materialFilter.trim();
        Set<String> copy = limbs == null || limbs.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(new LinkedHashSet<>(limbs));

        this.entries.add(new Entry(values, copy, whole, filter));
    }

    public boolean isEmpty()
    {
        return this.entries.isEmpty();
    }

    /**
     * Resolves the composed PBR values for a specific material name and bone name.
     * Pass {@code null} or empty strings for whole-form fallback draws.
     */
    public PbrValues resolve(String materialName, String boneName)
    {
        if (this.entries.isEmpty())
        {
            return PbrValues.EMPTY;
        }

        String material = materialName == null ? "" : materialName;
        String boneId = boneName == null || boneName.isEmpty() ? null : LimbTarget.boneId(boneName);
        PbrValues result = PbrValues.EMPTY;

        for (Entry entry : this.entries)
        {
            if (!entry.materialFilter.isEmpty() && !entry.materialFilter.equals(material))
            {
                continue;
            }

            if (entry.whole || (boneId != null && entry.limbs.contains(boneId)))
            {
                result = entry.values.composeOver(result);
            }
        }

        return result;
    }

    public boolean hasPerLimbOrMaterialEntries()
    {
        for (Entry entry : this.entries)
        {
            if (!entry.whole || !entry.materialFilter.isEmpty())
            {
                return true;
            }
        }

        return false;
    }

    private record Entry(PbrValues values, Set<String> limbs, boolean whole, String materialFilter)
    {}
}
