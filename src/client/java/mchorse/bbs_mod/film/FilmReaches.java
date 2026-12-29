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
 * Tells the IK of each actor where the bones of other actors it reaches for are, before the frame is drawn. The one that is reached
 * goes first; when two reach for each other, the first one sees the other as it is without reaching.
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
        FilmReaches reaches = null;

        for (IEntity entity : entities.values())
        {
            if (entity.getForm() instanceof ModelForm form)
            {
                form.ikTargetOverrides.clear();
                form.ikTargetWeights.clear();

                if (reaches == null && !form.ikReach.get().isEmpty())
                {
                    reaches = new FilmReaches(entities, transitions);
                }
            }
        }

        if (reaches != null)
        {
            for (int index : entities.keySet())
            {
                reaches.visit(index);
            }
        }
    }

    private FilmReaches(IntObjectMap<IEntity> entities, ToDoubleFunction<IEntity> transitions)
    {
        this.entities = entities;
        this.transitions = transitions;
    }

    private void visit(int index)
    {
        IEntity entity = this.entities.get(index);

        if (entity == null || !(entity.getForm() instanceof ModelForm form) || form.ikReach.get().isEmpty() || !this.visited.add(index))
        {
            return;
        }

        IKReaches reaches = form.ikReach.get();

        for (IKReach reach : reaches.controls.values())
        {
            this.visit(reach.link.actor);

            if (reach.link.previous != null)
            {
                this.visit(reach.link.previous.actor);
            }
        }

        Scene scene = new Scene(this.entities, entity, (float) this.transitions.applyAsDouble(entity));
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

        /** Where a bone is with its own IK, which the attachments do not have. */
        private Matrix4f getSolved(int index, String bone)
        {
            IEntity entity = this.entities.get(index);
            Form form = entity == null || bone.isEmpty() ? null : entity.getForm();

            if (!(form instanceof ModelForm) || !(FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer))
            {
                return null;
            }

            MatrixCache cache = this.bones.computeIfAbsent(index, (key) -> renderer.motionBones(entity, this.transition));
            Matrix4f matrix = cache == null ? null : cache.get(bone).attachment();
            Matrix4f model = matrix == null ? null : this.getModel(index);

            return model == null ? null : model.mul(matrix);
        }
    }
}
