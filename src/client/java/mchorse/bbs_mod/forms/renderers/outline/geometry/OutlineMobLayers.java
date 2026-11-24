package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The layers of the outline of a mob, for the Form scope and the Limb scope together. A modifier with Limb scope reaches the bones it names, and the layers of a bone are
 * all the contributions that reach it, nested in the order of the stack, so the inflate of a layer depends on the bone. The distinct layers of all the bones are kept in one
 * list, outermost first, and each bone knows which of them it has: the shells of a layer are made only over the cuboids of the bones that have it. A snapshot of the table
 * (the table of the form is reused every frame, and a queued draw runs later). Zero-GL.
 */
final class OutlineMobLayers
{
    /** The distinct layers, outermost first, with the glow of the color modifiers of the whole form added (what is drawn). */
    final List<OutlineGeometryLayer> layers;
    /** The same layers as the table gave them, which the bones are matched against. */
    private final List<OutlineGeometryLayer> base;
    private final List<OutlineGeometryLayer> form;
    private final Map<String, List<OutlineGeometryLayer>> limbs;
    private final Map<String, boolean[]> reached = new HashMap<>();

    private OutlineMobLayers(List<OutlineGeometryLayer> base, List<OutlineGeometryLayer> layers, List<OutlineGeometryLayer> form, Map<String, List<OutlineGeometryLayer>> limbs)
    {
        this.base = base;
        this.layers = layers;
        this.form = form;
        this.limbs = limbs;
    }

    /** @param formPlan the color plan of the form, whose glow that reaches the whole form is added to the glow of every layer */
    static OutlineMobLayers of(Form form, boolean picking, ColorPassPlan formPlan)
    {
        OutlineGeometryTable table = OutlineImmediateLayers.tableOf(form, picking);

        if (table == null || table.isEmpty())
        {
            return new OutlineMobLayers(List.of(), List.of(), List.of(), Map.of());
        }

        List<OutlineGeometryLayer> formLayers = table.formLayers();
        Map<String, List<OutlineGeometryLayer>> limbs = new HashMap<>();
        Set<OutlineGeometryLayer> distinct = new LinkedHashSet<>(formLayers);

        for (String limb : table.limbs())
        {
            List<OutlineGeometryLayer> layers = table.layersOf(limb);

            limbs.put(limb, layers);
            distinct.addAll(layers);
        }

        List<OutlineGeometryLayer> base = new ArrayList<>(distinct);

        /* The order they are drawn in: the outermost first */
        base.sort((a, b) -> Float.compare(b.inflate(), a.inflate()));

        return new OutlineMobLayers(base, OutlineFlatPass.withFormGlow(base, formPlan), formLayers, limbs);
    }

    boolean isEmpty()
    {
        return this.layers.isEmpty();
    }

    /**
     * @param bone the name of the bone of the mob a cuboid belongs to, or {@code null} for a part that is no bone
     * @return for each of the layers, whether the bone has it
     */
    boolean[] reach(String bone)
    {
        String limb = bone == null ? "" : LimbTarget.boneId(bone);

        return this.reached.computeIfAbsent(limb, (key) ->
        {
            List<OutlineGeometryLayer> mine = this.limbs.getOrDefault(key, this.form);
            boolean[] reach = new boolean[this.base.size()];

            for (int i = 0; i < reach.length; i++)
            {
                reach[i] = mine.contains(this.base.get(i));
            }

            return reach;
        });
    }
}
