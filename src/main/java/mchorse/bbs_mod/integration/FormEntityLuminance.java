package mchorse.bbs_mod.integration;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.entity.IEntityFormProvider;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.utils.FormLightLevel;
import mchorse.bbs_mod.morphing.Morph;

import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;

import org.jetbrains.annotations.NotNull;

import dev.lambdaurora.lambdynlights.api.entity.luminance.EntityLuminance;
import dev.lambdaurora.lambdynlights.api.item.ItemLightSourceManager;

/** The luminance of an entity that carries a form, read from the form each time LambDynLights asks for it. */
public final class FormEntityLuminance implements EntityLuminance
{
    public static final FormEntityLuminance INSTANCE = new FormEntityLuminance();
    public static final Type TYPE = Type.registerSimple(Identifier.of(BBSMod.MOD_ID, "form_light"), INSTANCE);

    private FormEntityLuminance()
    {}

    @Override
    public @NotNull Type type()
    {
        return TYPE;
    }

    @Override
    public int getLuminance(@NotNull ItemLightSourceManager itemLightSourceManager, @NotNull Entity entity)
    {
        Form form = null;

        if (entity instanceof IEntityFormProvider provider)
        {
            form = provider.getForm();
        }
        else
        {
            Morph morph = Morph.getMorph(entity);

            form = morph == null ? null : morph.getForm();
        }

        return FormLightLevel.of(form);
    }
}
