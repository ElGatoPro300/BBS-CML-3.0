package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.film.FilmAnchorResolver;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Status;
import mchorse.bbs_mod.film.replays.runtime.ConstraintResolver;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;
import mchorse.bbs_mod.ui.film.UIFilmPanel;

import io.netty.util.collection.IntObjectMap;

/** Tells why a constraint does nothing, from the actors as they are in the view. */
final class ConstraintProblem
{
    private ConstraintProblem()
    {}

    /**
     * @param target the uid of the target at the moment that is seen
     * @return the message to show, or {@code null} when the constraint works or is turned off
     */
    static IKey find(UIFilmPanel panel, ConstraintModifier constraint, String target)
    {
        if (target.isEmpty())
        {
            return ConstraintLabels.common("problem.empty");
        }

        Replay replay = panel.replayEditor.getReplay();
        IntObjectMap<IEntity> entities = panel.getController().getEntities();
        IEntity entity = replay == null ? null : entities.get(panel.getData().replays.getList().indexOf(replay));

        if (entity == null || entity.getForm() == null)
        {
            return null;
        }

        FilmAnchorResolver source = new FilmAnchorResolver(entities, entity.getX(), entity.getY(), entity.getZ(), 0F);
        ActorHold hold = entity.getForm().getHold();
        Status status = ConstraintResolver.check(source, hold, constraint);

        if (status == null)
        {
            return null;
        }

        return switch (status)
        {
            case RESOLVED, UNATTACHED -> hasPath(source, hold, constraint) ? null : ConstraintLabels.common("problem.path");
            case MISSING_ACTOR -> ConstraintLabels.common("problem.missing");
            case MISSING_ATTACHMENT -> ConstraintLabels.common("problem.path");
            case CYCLE, SINGULAR -> ConstraintLabels.common("problem.cycle");
        };
    }

    private static boolean hasPath(FilmAnchorResolver source, ActorHold hold, ConstraintModifier constraint)
    {
        for (ConstraintRequest request : hold.constraints())
        {
            if (request.source().instanceId.get().equals(constraint.instanceId.get()))
            {
                return source.path(request.actor(), request.member()) != null;
            }
        }

        return true;
    }
}
