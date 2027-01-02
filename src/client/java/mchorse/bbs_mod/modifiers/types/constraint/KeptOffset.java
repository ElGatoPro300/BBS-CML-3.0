package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.film.FilmAnchorResolver;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.film.replays.runtime.ConstraintResolver;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import org.joml.Vector3f;

/** Finds the offset that leaves what a constraint is on where it was without it, from what is seen now. */
final class KeptOffset
{
    private KeptOffset()
    {}

    /** @return {@code null} when the constraint does nothing now */
    static Vector3f find(UIElement panel, ConstraintModifier constraint, Form owner)
    {
        SeenForm seen = SeenForm.find(panel, owner);
        String instance = constraint.instanceId.get();

        if (seen == null || seen.root() == null)
        {
            return null;
        }

        if (seen.film() != null)
        {
            IEntity entity = seen.entity();
            FilmAnchorResolver source = new FilmAnchorResolver(seen.film().getController().getEntities(), entity.getX(), entity.getY(), entity.getZ(), 0F);
            AnchorResolver.Node node = source.node(seen.index());
            Vector3f kept = node == null ? null : ConstraintResolver.findKept(source, node.hold(), node.matrix(), seen.index(), instance);

            if (kept != null)
            {
                return kept;
            }
        }

        /* It is on some of its body parts or its bones */
        return seen.root().modifierPlayback.getConstraintTargets().findKept(instance, () -> FormUtilsClient.collectMatrices(seen.root(), seen.entity(), 0F));
    }
}
