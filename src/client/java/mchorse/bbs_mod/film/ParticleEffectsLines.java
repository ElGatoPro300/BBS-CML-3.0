package mchorse.bbs_mod.film;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsTable;

/** The particle emitters a replay shows: the ones of its form and of the body parts of it. */
final class ParticleEffectsLines
{
    @FunctionalInterface
    interface Visitor
    {
        /** @param form the form that holds the emitter, and {@code entity} what it is drawn on */
        void emitter(Form form, IEntity entity, ParticleEffectsTable.Entry entry);
    }

    private ParticleEffectsLines()
    {}

    static void forEach(Form form, IEntity entity, Visitor visitor)
    {
        if (form == null || !form.visible.get())
        {
            return;
        }

        ParticleEffectsTable table = ModifierFrameTables.of(form).particleEffects();

        if (table != null)
        {
            for (ParticleEffectsTable.Entry entry : table.entries())
            {
                visitor.emitter(form, entity, entry);
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            forEach(part.getForm(), part.useTarget.get() ? entity : part.getEntity(), visitor);
        }
    }
}
