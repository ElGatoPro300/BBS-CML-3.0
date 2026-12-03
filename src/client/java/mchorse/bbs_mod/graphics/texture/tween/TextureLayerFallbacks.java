package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormMaterial;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;

/**
 * The image a form shows for a texture it does not set itself (the one of its model, of a material, of its mob), which is what a
 * mix has underneath then. Forms with no such image have nothing underneath.
 */
final class TextureLayerFallbacks
{
    private TextureLayerFallbacks()
    {
    }

    static Link of(ValueLink target)
    {
        Form form = FormUtils.getForm(target);

        if (form instanceof ModelForm model)
        {
            return ofModel(model, target);
        }

        if (form instanceof MobForm mob && target == mob.texture && FormUtilsClient.getRenderer(mob) instanceof MobFormRenderer renderer)
        {
            return renderer.getPrimaryTexture();
        }

        return null;
    }

    private static Link ofModel(ModelForm form, ValueLink target)
    {
        /* Not through the renderer: that makes the material values of the form, which may be being read right now */
        ModelInstance model = BBSModClient.getModels().getModel(form.model.get());

        if (model == null)
        {
            return null;
        }

        if (!(target.getParent() instanceof FormMaterial material))
        {
            return model.texture;
        }

        /* The same choice the draw makes: the texture of the model for the material while the form shows its default one */
        Link main = form.texture.getFoundation();
        Link own = main == null || main.equals(model.texture) ? model.getMaterialTexture(ValueMaterials.name(material.getId())) : null;

        if (own != null)
        {
            return own;
        }

        Link shown = form.texture.get();

        return shown != null ? shown : model.texture;
    }
}
