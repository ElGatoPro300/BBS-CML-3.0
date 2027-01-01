package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.client.model.geom.ModelPart;

import java.util.Map;

/** Baked model hierarchy metadata, independent of runtime field names. */
public interface MobModelPart
{
    public ModelPart bbs$getParent();

    public Map<String, ModelPart> bbs$getChildren();

    public void bbs$setParent(ModelPart parent);
}
