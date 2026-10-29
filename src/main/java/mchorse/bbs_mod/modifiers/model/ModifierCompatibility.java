package mchorse.bbs_mod.modifiers.model;

/**
 * Result of {@link mchorse.bbs_mod.modifiers.registry.IModifierType#evaluateCompatibility(FormCapabilities)}.
 */
public final class ModifierCompatibility
{
    public static final ModifierCompatibility OK = new ModifierCompatibility(ModifierCompatibilityReason.OK, null);

    public final ModifierCompatibilityReason reason;
    public final String detailId;

    public ModifierCompatibility(ModifierCompatibilityReason reason, String detailId)
    {
        this.reason = reason == null ? ModifierCompatibilityReason.TYPE_SPECIFIC : reason;
        this.detailId = detailId;
    }

    /** @return {@link #OK}, or an incompatible form type when {@code form} is the form type {@code formTypeId} */
    public static ModifierCompatibility rejectFormType(FormCapabilities form, String formTypeId)
    {
        if (form != null && form.formTypeId.equals(formTypeId))
        {
            return new ModifierCompatibility(ModifierCompatibilityReason.INCOMPATIBLE_FORM_TYPE, formTypeId);
        }

        return OK;
    }

    public boolean isOk()
    {
        return this.reason == ModifierCompatibilityReason.OK;
    }
}
