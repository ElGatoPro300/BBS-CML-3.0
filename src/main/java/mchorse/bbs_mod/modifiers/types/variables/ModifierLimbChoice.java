package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The limbs a modifier acts on, for the guided menus. Zero-UI.
 *
 * @param maps the keys of the host, or {@code null} without them
 */
public record ModifierLimbChoice(Modifier modifier, ModifierKeyframeMaps maps)
{
    /** @return the stored ones and the ones that are keyed */
    public Set<String> limbs()
    {
        Set<String> limbs = new LinkedHashSet<>(this.modifier.targetFilter.targets.get());

        if (this.maps != null)
        {
            this.maps.forEachPath((path) ->
            {
                if (ModifierKeyframePaths.isTargetPath(path) && ModifierKeyframePaths.extractInstanceId(path).equals(this.modifier.instanceId.get()) && this.maps.decides(path))
                {
                    limbs.add(ModifierKeyframePaths.extractTargetLimbPath(path));
                }
            });
        }

        return limbs;
    }

    /** Takes it to the Limb scope with some limbs, and takes out the keys of the ones that leave. */
    public void choose(Collection<String> limbs)
    {
        List<String> keyed = new ArrayList<>();

        for (String limb : this.limbs())
        {
            String path = ModifierKeyframePaths.targetPath(this.modifier.instanceId.get(), limb);

            if (!limbs.contains(limb) && this.maps != null && this.maps.get(path) != null)
            {
                keyed.add(path);
            }
        }

        if (!keyed.isEmpty())
        {
            this.maps.removeChannels(keyed);
        }

        this.modifier.targetFilter.scope.set(ModifierScope.LIMB.id);
        this.modifier.targetFilter.targets.set(new HashSet<>(limbs));
    }
}
