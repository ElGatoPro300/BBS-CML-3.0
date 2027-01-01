package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;

/** Which bones are there to be moved: what a chain goes after, the controllers, the hips and the points of a path. */
public final class IKHandles
{
    private IKHandles()
    {}

    public static boolean isHandle(Form form, String bone)
    {
        if (form instanceof PathForm)
        {
            return true;
        }

        ModelInstance model = form instanceof ModelForm modelForm ? ModelFormRenderer.getModel(modelForm) : null;
        ModelIKCache.Compiled compiled = model == null ? null : ModelIKCache.compile(model.model, (ModelForm) form);

        if (compiled == null)
        {
            return false;
        }

        for (ModelIKCache.CompiledChain chain : compiled.chains())
        {
            if (bone.equals(chain.target()) || bone.equals(chain.poleTarget()) || chain.points().contains(bone))
            {
                return true;
            }
        }

        for (FormBone controller : compiled.controllers())
        {
            if (controller.getId().equals(bone))
            {
                return true;
            }
        }

        return compiled.controls().contains(bone) || bone.equals(RigControls.findHips(model.model, compiled.chains()));
    }
}
