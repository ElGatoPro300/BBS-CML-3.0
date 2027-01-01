package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.modifiers.array.ArrayModifier;
import mchorse.bbs_mod.modifiers.array.ArrayObjectMode;
import mchorse.bbs_mod.modifiers.array.ArrayObjectOffset;
import mchorse.bbs_mod.modifiers.array.ArrayTransform;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.trail.CopyEnvironment;

import org.joml.Matrix4d;
import org.joml.Matrix4f;

import io.netty.util.collection.IntObjectMap;

import java.util.function.DoubleFunction;

/**
 * The offset object of the Arrays of a replay: the replay of the film they point to (by uid), relative to the
 * replay that carries the Array. The whole replay is read from its movement keys at any time; a limb of its form
 * (Members mode) is read as the film draws it now. A replay or a limb that is not there gives no object, so the
 * Array has no step from it.
 */
public final class FilmObjectOffsets
{
    private FilmObjectOffsets()
    {
    }

    /**
     * @param carrierEntity the entity of the carrier
     * @param entities      the entities of the film by replay index, for the limbs of the other forms
     * @param transition    the partial tick the entities are drawn at
     * @return the offset objects for the Arrays of the carrier, or {@code null} when the replay is not in a film
     */
    public static CopyEnvironment.ObjectOffsets of(Replay carrier, IEntity carrierEntity, IntObjectMap<IEntity> entities, float transition)
    {
        if (carrier == null || !(carrier.getParent() instanceof Replays replays))
        {
            return null;
        }

        return (generator, context, maps, tick) ->
        {
            if (!(generator instanceof ArrayModifier array))
            {
                return null;
            }

            String id = array.instanceId.get();
            ModifierKeyframeResolver.StringBlend replay = ModifierParamResolver.resolveStringBlend(context, maps, id, "object_replay", tick, array.objectReplay.get());
            String member = ModifierParamResolver.resolveString(context, maps, id, "object_member", tick, array.objectMember.get());
            ArrayObjectMode mode = ArrayObjectMode.fromIndex(ModifierParamResolver.resolveEnum(
                context, maps, maps == null ? null : maps.getEvaluationOverrides(), id, "object_mode", tick, Math.round(array.objectMode.get()), ArrayObjectMode.OPTIONS.size()
            ));

            DoubleFunction<ArrayTransform> from = object(carrier, carrierEntity, entities, tick, transition, replays, replay.from(), member, mode);

            if (replay.mix() <= 0F || replay.from().equals(replay.to()))
            {
                return from;
            }

            DoubleFunction<ArrayTransform> to = object(carrier, carrierEntity, entities, tick, transition, replays, replay.to(), member, mode);

            if (from == null && to == null)
            {
                return null;
            }

            /* The replay changes between two keys: the step moves from the object of one to the object of the other (no object counts as no step) */
            double mix = replay.mix();

            return (time) -> ArrayObjectOffset.blend(
                from == null ? ArrayTransform.IDENTITY : from.apply(time), to == null ? ArrayTransform.IDENTITY : to.apply(time), mix
            );
        };
    }

    private static DoubleFunction<ArrayTransform> object(
        Replay carrier, IEntity carrierEntity, IntObjectMap<IEntity> entities, float tick, float transition, Replays replays, String uid, String member, ArrayObjectMode mode
    )
    {
        if (uid.isEmpty())
        {
            return null;
        }

        for (int i = 0; i < replays.getList().size(); i++)
        {
            Replay replay = replays.getList().get(i);

            if (replay == carrier || !uid.equals(replay.uid.get()))
            {
                continue;
            }

            if (mode == ArrayObjectMode.MEMBERS && !member.isEmpty())
            {
                /* A limb is read as the film draws it now: the same transform for every time, found once */
                ArrayTransform[] limb = new ArrayTransform[1];
                IEntity target = entities.get(i);

                return (time) ->
                {
                    if (limb[0] == null)
                    {
                        limb[0] = limb(carrier, carrierEntity, replay, target, member, tick, transition);
                    }

                    return limb[0];
                };
            }

            /* The replays are drawn at the interpolation between the previous tick and the current one of their entities, one tick behind the film
             * time (see CopyFilmRenderer): the step has to be measured between them where they are drawn, or a copy would be set apart from the
             * form by where the object and the form will be one tick later, which shows when the form stops with a cut */
            return (time) -> ArrayObjectOffset.relative(frame(carrier, (float) time), frame(replay, (float) time));
        }

        return null;
    }

    /** @return the transform of a limb of the form of the target in the frame of the carrier, or {@code null} when it is not there */
    private static ArrayTransform limb(Replay carrierReplay, IEntity carrier, Replay replay, IEntity target, String path, float tick, float transition)
    {
        Form form = target == null ? null : target.getForm();

        if (carrier == null || form == null)
        {
            return null;
        }

        MatrixCache matrices = FormUtilsClient.collectMatrices(form, target, transition);
        MatrixCacheEntry entry = matrices.get(path);

        if (!matrices.has(path) || entry.matrix() == null)
        {
            return null;
        }

        Matrix4d from = inGroups(new Matrix4d(BaseFilmController.getMatrixForRenderWithRotation(carrier, 0D, 0D, 0D, transition)), carrierReplay, tick);
        Matrix4d to = inGroups(new Matrix4d(BaseFilmController.getMatrixForRenderWithRotation(target, 0D, 0D, 0D, transition)), replay, tick);

        return ArrayObjectOffset.relative(from, to.mul(new Matrix4d(entry.matrix())));
    }

    /** Where a replay is drawn at a time of the film, with its groups, which are not a tick behind. */
    private static Matrix4d frame(Replay replay, float time)
    {
        return inGroups(ArrayObjectOffset.frame(place(replay, time - 1F)), replay, time);
    }

    private static Matrix4d inGroups(Matrix4d matrix, Replay replay, float time)
    {
        Matrix4f group = GroupApplication.transform(replay, time);

        return group == null ? matrix : matrix.mul(new Matrix4d(group));
    }

    private static ArrayObjectOffset.Place place(Replay replay, float tick)
    {
        return new ArrayObjectOffset.Place(
            replay.keyframes.x.interpolate(tick, 0D),
            replay.keyframes.y.interpolate(tick, 0D),
            replay.keyframes.z.interpolate(tick, 0D),
            replay.keyframes.bodyYaw.interpolate(tick, 0D)
        );
    }
}
