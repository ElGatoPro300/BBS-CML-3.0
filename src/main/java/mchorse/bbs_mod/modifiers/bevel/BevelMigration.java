package mchorse.bbs_mod.modifiers.bevel;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;

/** Turns the rounded edges the model forms and the shapes had as options of their own into a {@link BevelModifier}, when they are loaded. They had no tracks. */
public final class BevelMigration
{
    /** The instance id of the modifier a form gets, so the same data never gives two. */
    public static final String LEGACY_ID = "legacy_bevel";

    public static final String SIZE = "round_size";
    public static final String SEGMENTS = "round_segments";

    private BevelMigration()
    {}

    public static void migrateForm(Form form, MapType data)
    {
        if (form instanceof ModelForm && data != null && data.getFloat(SIZE, 0F) > 0F && form.modifiers.findByInstanceId(LEGACY_ID) == null)
        {
            BevelModifier modifier = new BevelModifier();

            modifier.instanceId.set(LEGACY_ID);
            modifier.size.set(data.getFloat(SIZE, 0F));
            modifier.segments.set(data.getInt(SEGMENTS, modifier.segments.get()));
            /* The options were of the form alone */
            modifier.targetFilter.includeBodyParts.set(false);
            form.modifiers.addModifier(modifier);
        }
    }
}
