package mchorse.bbs_mod.modifiers.material;

import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.pbr.PbrValues;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Accumulated synthetic PBR contributions for one evaluated form in stack order.
 */
public final class MaterialTable
{
    private final List<Entry> entries = new ArrayList<>();

    public void contribute(PbrValues values, Collection<String> limbs, boolean whole, String materialFilter)
    {
        this.contribute(values, MaterialCulling.MODEL, limbs, whole, materialFilter);
    }

    public void contribute(PbrValues values, MaterialCulling culling, Collection<String> limbs, boolean whole, String materialFilter)
    {
        MaterialCulling mode = culling == null ? MaterialCulling.MODEL : culling;
        boolean neutralValues = values == null || values.isNeutral();

        if (neutralValues && mode == MaterialCulling.MODEL)
        {
            return;
        }

        if (!whole && (limbs == null || limbs.isEmpty()))
        {
            return;
        }

        String filter = materialFilter == null ? "" : materialFilter.trim();
        Set<String> copy = limbs == null || limbs.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(new LinkedHashSet<>(limbs));

        this.entries.add(new Entry(neutralValues ? PbrValues.EMPTY : values, mode, copy, whole, filter));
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
            if (entry.reaches(material, boneId))
            {
                result = entry.values.composeOver(result);
            }
        }

        return result;
    }

    /**
     * Resolves the face culling for a material name and a bone name: the last entry of the stack that sets one and reaches them wins.
     */
    public MaterialCulling resolveCulling(String materialName, String boneName)
    {
        String material = materialName == null ? "" : materialName;
        String boneId = boneName == null || boneName.isEmpty() ? null : LimbTarget.boneId(boneName);
        MaterialCulling result = MaterialCulling.MODEL;

        for (Entry entry : this.entries)
        {
            if (entry.culling == MaterialCulling.MODEL || !entry.reaches(material, boneId))
            {
                continue;
            }

            result = entry.culling;
        }

        return result;
    }

    /** @return whether any entry changes the face culling */
    public boolean hasCulling()
    {
        for (Entry entry : this.entries)
        {
            if (entry.culling != MaterialCulling.MODEL)
            {
                return true;
            }
        }

        return false;
    }

    /** @return whether a model has to be drawn group by group (or bone by bone) to apply this table: a per limb or material entry, or a culling */
    public boolean needsPerGroup()
    {
        return this.hasPerLimbOrMaterialEntries() || this.hasCulling();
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

    private record Entry(PbrValues values, MaterialCulling culling, Set<String> limbs, boolean whole, String materialFilter)
    {
        boolean reaches(String material, String boneId)
        {
            if (!this.materialFilter.isEmpty() && !this.materialFilter.equals(material))
            {
                return false;
            }

            return this.whole || (boneId != null && this.limbs.contains(boneId));
        }
    }
}
