package mchorse.bbs_mod.cubic.data.model;

import java.util.List;

/** Optional draw order, independent of the rig hierarchy used to evaluate transforms. */
public interface ModelRenderOrder
{
    List<ModelGroup> getRenderOrder();
}
