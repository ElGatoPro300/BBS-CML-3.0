package mchorse.bbs_mod.cubic.data.model;

import java.util.List;

/** Optional draw order, independent of the rig hierarchy used to evaluate transforms. */
public interface ModelRenderOrder
{
    /** Up to this opacity a group is not seen: it only writes depth, to open a hole (an eye, a mouth) in what is drawn after it. */
    float DEPTH_MASK_MAX_ALPHA = 0.05F;

    List<ModelGroup> getRenderOrder();

    /** The visible groups drawn after the last depth mask. No mask needs them in their place, so they can be drawn later. */
    default List<ModelGroup> getGroupsAfterMasks()
    {
        List<ModelGroup> order = this.getRenderOrder();
        int first = 0;

        for (int i = 0; i < order.size(); i++)
        {
            ModelGroup group = order.get(i);

            if (group.visible && group.color.a <= DEPTH_MASK_MAX_ALPHA && !(group.cubes.isEmpty() && group.meshes.isEmpty()))
            {
                first = i + 1;
            }
        }

        return order.subList(first, order.size()).stream().filter((group) -> group.visible).toList();
    }
}
