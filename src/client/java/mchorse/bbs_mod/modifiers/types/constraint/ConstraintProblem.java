package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.film.FilmAnchorResolver;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Status;
import mchorse.bbs_mod.film.replays.runtime.ConstraintResolver;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTarget;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.ui.film.UIFilmPanel;

import io.netty.util.collection.IntObjectMap;

/** Tells why a constraint does nothing, from the forms as they are in the view. */
final class ConstraintProblem
{
    private ConstraintProblem()
    {}

    /**
     * What a form that is not in a film finds: only its body parts and its bones can be constrained there.
     *
     * @param root the one that is seen
     * @param own  whether its target is in the same form
     * @return the message to show, or {@code null} when the constraint works or is turned off
     */
    static IKey find(Form root, ConstraintModifier constraint, boolean own)
    {
        ConstraintTarget.Status status = root == null ? null : root.modifierPlayback.getConstraintTargets().getProblem(constraint.instanceId.get());

        if (status == null)
        {
            return own && isOnWholeForm(root, constraint) ? ConstraintLabels.target(constraint, "part_cycle") : null;
        }

        return switch (status)
        {
            case FOUND -> null;
            case MISSING -> ConstraintLabels.target(constraint, "missing");
            case NO_PATH -> ConstraintLabels.common("problem.path");
            case NO_MEMBER -> ConstraintLabels.common("target.member");
            case CYCLE -> ConstraintLabels.target(constraint, "part_cycle");
            case IMAGE -> ConstraintLabels.target(constraint, "image");
            case BONE -> ConstraintLabels.target(constraint, "bone");
            case WHOLE -> ConstraintLabels.common("problem.whole");
            case TAKEN -> ConstraintLabels.common("problem.taken");
        };
    }

    /** One of the root that is on all of it has nothing in the same form that it does not carry. */
    private static boolean isOnWholeForm(Form root, ConstraintModifier constraint)
    {
        return root != null && constraint.targetFilter.getScope() == ModifierScope.FORM && !ConstraintMember.isBodyPart(TargetChoice.findOwner(root, constraint.instanceId.get()));
    }

    /**
     * @param target the target at the moment that is seen
     * @return the message to show, or {@code null} when the constraint works or is turned off
     */
    static IKey find(UIFilmPanel panel, ConstraintModifier constraint, TargetChoice target)
    {
        Replay replay = panel.replayEditor.getReplay();
        IntObjectMap<IEntity> entities = panel.getController().getEntities();
        IEntity entity = replay == null ? null : entities.get(panel.getData().replays.getList().indexOf(replay));

        if (entity == null || entity.getForm() == null)
        {
            return null;
        }

        if (target.own())
        {
            return find(entity.getForm(), constraint, true);
        }

        FilmAnchorResolver source = new FilmAnchorResolver(entities, entity.getX(), entity.getY(), entity.getZ(), 0F);
        ActorHold hold = entity.getForm().getHold();
        Status status = ConstraintResolver.check(source, hold, constraint);

        /* It is on some of its body parts or its bones */
        if (status == null)
        {
            return find(entity.getForm(), constraint, false);
        }

        return switch (status)
        {
            case RESOLVED, UNATTACHED -> !constraint.needsPath() || hasPath(source, hold, constraint) ? null : ConstraintLabels.common("problem.path");
            case MISSING_ACTOR -> ConstraintLabels.target(constraint, "missing");
            case MISSING_ATTACHMENT -> ConstraintLabels.common(constraint.needsPath() ? "problem.path" : "target.member");
            case CYCLE, SINGULAR -> ConstraintLabels.target(constraint, "cycle");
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
