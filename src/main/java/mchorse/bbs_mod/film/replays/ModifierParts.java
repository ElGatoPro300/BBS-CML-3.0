package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.forms.PartMoves;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Keeps what the modifiers of a film point to in an actor whose form was edited: the constraints, the object of an Array and the end of a rope. */
public final class ModifierParts
{
    /** What a modifier points to: the parameters of the replay and of the part of it. */
    private record Params(String replay, String part)
    {}

    private static final List<Params> PARAMS = List.of(
        new Params("target_replay", "target_member"), new Params("object_replay", "object_member"), new Params("destination_replay", "destination_member")
    );

    private final String uid;
    private final PartMoves moves;
    /** Where the form of each modifier was and where it is, by the id of the modifier: what is in the same form is measured from there. */
    private final Map<String, String> before = new HashMap<>();
    private final Map<String, String> after = new HashMap<>();

    /** @param uid the one of the actor, or empty when nothing points to it */
    public ModifierParts(String uid, PartMoves moves, Form before, Form after)
    {
        this.uid = uid;
        this.moves = moves;

        collectOwners(before, "", this.before);
        collectOwners(after, "", this.after);
    }

    private static void collectOwners(Form form, String path, Map<String, String> owners)
    {
        if (form == null)
        {
            return;
        }

        form.modifiers.getAllTyped().forEach((modifier) -> owners.putIfAbsent(modifier.instanceId.get(), path));

        for (int i = 0; i < form.parts.getAllTyped().size(); i++)
        {
            collectOwners(form.parts.getAllTyped().get(i).getForm(), StringUtils.combinePaths(path, String.valueOf(i)), owners);
        }
    }

    /**
     * @param own   whether what it has in its own form is of the form that was edited
     * @param edits gets what has to be done
     */
    public void followStored(Modifier modifier, boolean own, List<Runnable> edits)
    {
        for (Params params : PARAMS)
        {
            if (modifier.get(params.replay()) instanceof ValueString replay && modifier.get(params.part()) instanceof ValueString part)
            {
                String moved = this.follow(modifier, replay.get(), part.get(), own);

                if (!moved.equals(part.get()))
                {
                    edits.add(() -> part.set(moved));
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    public void followTracks(Modifier modifier, ModifierKeyframeMaps maps, ModifierKeyframeContext context, boolean own, List<Runnable> edits)
    {
        String id = modifier.instanceId.get();

        for (Params params : PARAMS)
        {
            KeyframeChannel<?> channel = maps.get(ModifierKeyframePaths.path(id, params.part()));

            if (channel == null || !(modifier.get(params.replay()) instanceof ValueString replay))
            {
                continue;
            }

            for (Keyframe<?> keyframe : channel.getKeyframes())
            {
                ModifierKeyframeResolver.StringBlend blend = ModifierParamResolver.resolveStringBlend(context, maps, id, params.replay(), keyframe.getTick(), replay.get());

                if (keyframe.getValue() instanceof String part)
                {
                    String moved = this.follow(modifier, blend.mix() >= 1F ? blend.to() : blend.from(), part, own);

                    if (!moved.equals(part))
                    {
                        edits.add(() -> ((Keyframe<String>) keyframe).setValue(moved, true));
                    }
                }
            }
        }
    }

    /** @param uid of the replay that a modifier points to, or empty for its own form */
    private String follow(Modifier modifier, String uid, String part, boolean own)
    {
        if (part.isEmpty())
        {
            return part;
        }

        if (!uid.isEmpty())
        {
            return uid.equals(this.uid) ? this.moves.follow(part) : part;
        }

        /* A modifier of the film is on the whole form */
        String before = this.before.getOrDefault(modifier.instanceId.get(), "");
        String after = this.after.getOrDefault(modifier.instanceId.get(), "");
        String path = own ? ConstraintMember.toRoot(before, part) : null;

        return path == null ? part : ConstraintMember.fromRoot(after, this.moves.follow(path));
    }
}
