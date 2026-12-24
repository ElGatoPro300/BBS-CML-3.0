package mchorse.bbs_mod.cubic.data.model;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The cubes of a model that are the outer layer of another one, as the sleeves and the hat of a skin: the same box, a little larger, in
 * the same limb, its parent or a sibling. They can be translucent over the cube they wrap, so they have to be drawn after it. Pure Java.
 */
public final class ModelOuterLayers
{
    /** How far apart, in pixels, the centers can be; how much larger a layer is on each side; and how much that changes between axes. */
    private static final float CENTER = 0.1F;
    private static final float LEAST = 0.05F;
    private static final float MOST = 1.5F;
    private static final float UNEVEN = 0.3F;

    private final Map<ModelGroup, boolean[]> layers = new HashMap<>();

    public ModelOuterLayers(Model model)
    {
        for (ModelGroup group : model.getOrderedGroups())
        {
            List<ModelCube> inner = new ArrayList<>(group.cubes);

            /* The boxes of another limb are written in the same space only when this one is not turned at rest */
            if (group.parent != null && isStill(group))
            {
                inner.addAll(group.parent.cubes);

                for (ModelGroup sibling : group.parent.children)
                {
                    if (sibling != group && isStill(sibling))
                    {
                        inner.addAll(sibling.cubes);
                    }
                }
            }

            this.add(group, inner);
        }
    }

    private void add(ModelGroup group, List<ModelCube> inner)
    {
        /* The pieces of a limb as its buffer has them: a cube each, but the ones with no face, then the meshes together */
        List<ModelCube> cubes = group.cubes.stream().filter((cube) -> !cube.quads.isEmpty()).toList();
        boolean[] outer = new boolean[cubes.size() + (group.meshes.isEmpty() ? 0 : 1)];
        boolean any = false;

        for (int i = 0; i < cubes.size(); i++)
        {
            for (ModelCube cube : inner)
            {
                outer[i] |= wraps(cubes.get(i), cube);
            }

            any |= outer[i];
        }

        if (any)
        {
            this.layers.put(group, outer);
        }
    }

    private static boolean isStill(ModelGroup group)
    {
        return group.initial.rotate.lengthSquared() < 1.0E-6F && group.initial.rotate2.lengthSquared() < 1.0E-6F;
    }

    private static boolean wraps(ModelCube outer, ModelCube inner)
    {
        if (outer == inner || !outer.rotate.equals(inner.rotate, 0.001F) || outer.rotate.lengthSquared() > 0F && !outer.pivot.equals(inner.pivot, 0.001F))
        {
            return false;
        }

        Vector3f center = new Vector3f(outer.size).sub(inner.size).mul(0.5F).add(outer.origin).sub(inner.origin);
        Vector3f growth = new Vector3f(outer.size).absolute().sub(new Vector3f(inner.size).absolute()).mul(0.5F).add(outer.inflate - inner.inflate, outer.inflate - inner.inflate, outer.inflate - inner.inflate);
        float least = Math.min(growth.x, Math.min(growth.y, growth.z));
        float most = Math.max(growth.x, Math.max(growth.y, growth.z));

        return center.absolute().get(center.maxComponent()) <= CENTER && least >= LEAST && most <= MOST && most - least <= UNEVEN;
    }

    public boolean isEmpty()
    {
        return this.layers.isEmpty();
    }

    /** @return whether each piece of a limb is an outer layer, in the order of its buffer, or {@code null} when none is */
    public boolean[] of(ModelGroup group)
    {
        return this.layers.get(group);
    }
}
