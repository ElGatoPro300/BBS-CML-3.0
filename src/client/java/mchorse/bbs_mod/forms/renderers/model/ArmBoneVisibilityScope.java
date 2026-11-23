package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;

import java.util.IdentityHashMap;
import java.util.Map;

/** Cubic visibility and skinned BOBJ alpha have different draw contracts; both are restored. */
public final class ArmBoneVisibilityScope implements AutoCloseable
{
    private final IModel model;
    private final String root;
    private final Map<ModelGroup, Boolean> visible = new IdentityHashMap<>();
    private final Map<BOBJBone, Float> alpha = new IdentityHashMap<>();

    public static boolean belongs(RigBone bone, String root)
    {
        while (bone != null)
        {
            if (bone.getBoneName().equals(root))
            {
                return true;
            }
            bone = bone.getParentBone();
        }
        return false;
    }

    public ArmBoneVisibilityScope(IModel model, String root)
    {
        this.model = model;
        this.root = root;
        for (ModelGroup group : model.getAllGroups())
        {
            this.visible.put(group, group.visible);
        }
        for (BOBJBone bone : model.getAllBOBJBones())
        {
            this.alpha.put(bone, bone.alpha);
        }
    }

    public void mask()
    {
        for (ModelGroup group : this.visible.keySet())
        {
            group.visible = group.visible && belongs(this.model.getBone(group.id), this.root);
        }
        for (BOBJBone bone : this.alpha.keySet())
        {
            if (!belongs(bone, this.root))
            {
                bone.alpha = 0F;
            }
        }
    }

    @Override
    public void close()
    {
        this.visible.forEach((group, state) -> group.visible = state);
        this.alpha.forEach((bone, state) -> bone.alpha = state);
    }
}
