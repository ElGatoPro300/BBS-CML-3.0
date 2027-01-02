package mchorse.bbs_mod.film;

import mchorse.bbs_mod.cubic.ik.IKReach;
import mchorse.bbs_mod.cubic.ik.IKReaches;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTargets;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraints;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import io.netty.util.collection.IntObjectMap;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * Tells each actor where what it needs of other actors is, before the frame is drawn: the bones its IK reaches for, and the targets of the
 * constraints of its body parts and bones. The one that is needed goes first; when two need each other, the first one sees the other as it is
 * without them.
 */
public final class FilmReaches
{
    private final IntObjectMap<IEntity> entities;
    private final ToDoubleFunction<IEntity> transitions;
    /** The actors that are done, or that wait for the ones they reach for. */
    private final Set<Integer> visited = new HashSet<>();

    /** @param transitions how far each entity is into its next tick */
    public static void apply(IntObjectMap<IEntity> entities, ToDoubleFunction<IEntity> transitions)
    {
        boolean needed = false;

        for (IEntity entity : entities.values())
        {
            if (entity.getForm() == null)
            {
                continue;
            }

            entity.getForm().modifierPlayback.getConstraintTargets().setActors(ConstraintTargets.Actors.NONE);
            needed |= LimbConstraints.hasAny(entity.getForm());

            if (entity.getForm() instanceof ModelForm form)
            {
                form.ikTargetOverrides.clear();
                form.ikTargetWeights.clear();
                needed |= !form.ikReach.get().isEmpty();
            }
        }

        if (needed)
        {
            FilmReaches reaches = new FilmReaches(entities, transitions);

            /* Many can follow the same one, which is posed only once for all of them */
            if (entities instanceof FilmEntities film)
            {
                film.share(reaches::visit);
            }
            else
            {
                reaches.visit();
            }
        }
    }

    private FilmReaches(IntObjectMap<IEntity> entities, ToDoubleFunction<IEntity> transitions)
    {
        this.entities = entities;
        this.transitions = transitions;
    }

    private void visit()
    {
        for (int index : this.entities.keySet())
        {
            this.visit(index);
        }
    }

    private void visit(int index)
    {
        IEntity entity = this.entities.get(index);
        Form form = entity == null ? null : entity.getForm();

        if (form == null || !this.visited.add(index))
        {
            return;
        }

        FilmConstraintTargets.forEachNeeded(form, this::visit);

        boolean constrained = LimbConstraints.hasAny(form);
        IKReaches reaches = form instanceof ModelForm model ? model.ikReach.get() : null;
        boolean reaching = reaches != null && !reaches.isEmpty();

        if (reaching)
        {
            reaches.controls.values().forEach((reach) -> this.visit(reach.link));
        }

        if (!constrained && !reaching)
        {
            return;
        }

        Scene scene = new Scene(this.entities, entity, (float) this.transitions.applyAsDouble(entity));

        if (constrained)
        {
            FilmConstraintTargets.set(form, scene.source, scene.getActor(index));
            this.forget(index);
        }

        if (reaching)
        {
            this.reach(index, (ModelForm) form, reaches, scene);
            this.forget(index);
        }
    }

    /** What was found changes its pose, which one that it needs itself can have seen before. */
    private void forget(int index)
    {
        if (this.entities instanceof FilmEntities film)
        {
            film.forget(index);
        }
    }

    private void visit(ActorLink link)
    {
        this.visit(link.actor);

        if (link.previous != null)
        {
            this.visit(link.previous.actor);
        }
    }

    private void reach(int index, ModelForm form, IKReaches reaches, Scene scene)
    {
        Matrix4f model = scene.getModel(index);

        if (model == null || Math.abs(model.determinant()) < 1E-12F)
        {
            return;
        }

        if (FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer && renderer.getModel() != null && renderer.getModel().model.isFacingFlipped())
        {
            /* Its bones are solved facing the other way, and turned only when they are captured */
            model.rotateY(MathUtils.PI);
        }

        model.invert();

        for (Map.Entry<String, IKReach> entry : reaches.controls.entrySet())
        {
            FormBone bone = form.bones.getBone(entry.getKey());
            IKReach.Goal goal = bone == null || !bone.hasChain() ? null : entry.getValue().getGoal((link) -> link.actor == index ? null : scene.getPlace(link));

            if (goal != null)
            {
                form.ikTargetOverrides.put(bone.ikTarget.get(), model.transformPosition(new Vector3f(goal.place())));
                form.ikTargetWeights.put(bone.ikTarget.get(), goal.amount());
            }
        }
    }

    /** The actors as one of them sees them: everything is measured from where it stands, so it stays exact far from the origin. */
    private static final class Scene
    {
        private final IntObjectMap<IEntity> entities;
        private final FilmAnchorResolver source;
        private final float transition;
        private final Map<Integer, MatrixCache> bones = new HashMap<>();

        private Scene(IntObjectMap<IEntity> entities, IEntity viewer, float transition)
        {
            this.entities = entities;
            this.source = new FilmAnchorResolver(entities, viewer.getX(), viewer.getY(), viewer.getZ(), transition);
            this.transition = transition;
        }

        private Matrix4f getActor(int index)
        {
            AnchorResolver.Node node = this.source.node(index);

            if (node == null)
            {
                return null;
            }

            Matrix4f actor = new Matrix4f(AnchorResolver.resolve(this.source, node.hold(), node.matrix(), index).matrix());
            Matrix4f group = this.source.groupTransform(index);

            return group == null ? actor : actor.mul(group);
        }

        /** Where the model of an actor starts, in the axes its bones are in. */
        private Matrix4f getModel(int index)
        {
            Matrix4f actor = this.getActor(index);
            Matrix4f form = actor == null ? null : this.source.attachment(index, "");

            return form == null ? null : actor.mul(form).rotateY(MathUtils.PI);
        }

        private Vector3f getPlace(ActorLink link)
        {
            Matrix4f place = this.getSolved(link.actor, link.attachment);

            if (place == null)
            {
                Matrix4f actor = this.getActor(link.actor);
                Matrix4f attachment = actor == null ? null : this.source.attachment(link.actor, link.attachment);

                place = attachment == null ? null : actor.mul(attachment);
            }

            Vector3f point = place == null ? null : place.transformPosition(new Vector3f(link.offset));

            return point == null || !point.isFinite() ? null : point;
        }

        /** Where a bone is with its own IK, worked out once for each actor. */
        private Matrix4f getSolved(int index, String bone)
        {
            IEntity entity = this.entities.get(index);
            Form form = entity == null || bone.isEmpty() ? null : entity.getForm();

            if (!(form instanceof ModelForm) || !(FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer))
            {
                return null;
            }

            MatrixCache cache = this.bones.computeIfAbsent(index, (key) -> renderer.getSolvedBones(entity, this.transition));
            Matrix4f matrix = cache == null ? null : cache.get(bone).attachment();
            Matrix4f model = matrix == null ? null : this.getModel(index);

            return model == null ? null : model.mul(matrix);
        }
    }
}
