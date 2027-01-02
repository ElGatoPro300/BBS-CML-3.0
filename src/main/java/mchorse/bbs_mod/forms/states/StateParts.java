package mchorse.bbs_mod.forms.states;

import mchorse.bbs_mod.forms.PartMoves;
import mchorse.bbs_mod.forms.PartPlaces;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;

import java.util.IdentityHashMap;
import java.util.Map;

/** Keeps the tracks of the animation states of a form with the body parts they are of, while those change places. */
public final class StateParts
{
    private final Map<Form, PartPlaces> animated = new IdentityHashMap<>();

    /** @param root with its body parts where they are before the change */
    public StateParts(Form root)
    {
        this.collect(root);
    }

    private void collect(Form form)
    {
        if (form == null)
        {
            return;
        }

        if (!form.states.getAllTyped().isEmpty())
        {
            this.animated.put(form, PartPlaces.of(form));
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            this.collect(part.getForm());
        }
    }

    /** Once they are where they go. */
    public void follow()
    {
        this.animated.forEach((form, before) ->
        {
            PartMoves moves = new PartMoves(before, PartPlaces.of(form));

            if (!moves.isNothing())
            {
                form.states.getAllTyped().forEach((state) -> state.properties.rename(moves.follow(state.properties.properties.keySet())));
            }
        });
    }
}
