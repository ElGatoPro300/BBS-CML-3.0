package mchorse.bbs_mod.film;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.rope.RopeTable;

/** The fishing lines a replay shows: the ones of its form and of the body parts of it. */
final class FishingLines
{
    @FunctionalInterface
    interface Visitor
    {
        /** @param form the form that holds the line, and {@code entity} what it is drawn on */
        void line(Form form, IEntity entity, RopeTable.Entry entry);
    }

    private FishingLines()
    {}

    static void forEach(Form form, IEntity entity, Visitor visitor)
    {
        if (form == null || !form.visible.get())
        {
            return;
        }

        RopeTable table = ModifierFrameTables.of(form).rope();

        if (table != null)
        {
            for (RopeTable.Entry entry : table.entries())
            {
                if (entry.settings().particles() != null)
                {
                    visitor.line(form, entity, entry);
                }
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            forEach(part.getForm(), part.useTarget.get() ? entity : part.getEntity(), visitor);
        }
    }
}
