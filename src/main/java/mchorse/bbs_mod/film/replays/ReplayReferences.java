package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.modifiers.EntityClip;
import mchorse.bbs_mod.camera.clips.modifiers.TrackerClip;
import mchorse.bbs_mod.cubic.ik.IKReaches;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.values.ValueAnchor;
import mchorse.bbs_mod.forms.values.ValueIKReaches;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntUnaryOperator;
import java.util.function.UnaryOperator;

/** Rewrites actor references in defaults, nested forms, keyframes and camera clips in one transaction. */
public final class ReplayReferences
{
    private ReplayReferences()
    {}

    public static void remap(BaseValue root, IntUnaryOperator indices)
    {
        Set<Anchor> anchors = Collections.newSetFromMap(new IdentityHashMap<>());

        visit(root, (value) -> remap(value, indices, anchors), Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    /**
     * Follows the parts of an actor that what is tied to it goes to.
     *
     * @param replay the place of the actor in the film
     * @param parts  gives the path of a part that it has now
     */
    public static void follow(BaseValue root, int replay, UnaryOperator<String> parts)
    {
        visit(root, (value) -> followValue(value, replay, parts), Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    /** Goes through all that there is in a value, also in the forms. */
    private static void visit(BaseValue value, Consumer<BaseValue> visitor, Set<BaseValue> values)
    {
        if (value == null || !values.add(value))
        {
            return;
        }

        visitor.accept(value);

        if (value instanceof ValueForm property)
        {
            visit(property.getOriginalValue(), visitor, values);
            visit(property.getRuntimeValue(), visitor, values);
        }

        if (value instanceof BaseValueGroup group)
        {
            for (BaseValue child : group.getAll())
            {
                visit(child, visitor, values);
            }
        }
    }

    private static void followValue(BaseValue value, int replay, UnaryOperator<String> parts)
    {
        if (value instanceof ValueAnchor property)
        {
            follow(property, List.of(new Tie(property.getOriginalValue())), replay, parts);
        }
        else if (value instanceof ValueIKReaches property)
        {
            follow(property, getTies(property.getOriginalValue()), replay, parts);
        }
        else if (value instanceof Keyframe<?> frame && frame.getValue() instanceof Anchor anchor)
        {
            follow(frame, List.of(new Tie(anchor)), replay, parts);
        }
        else if (value instanceof Keyframe<?> frame && frame.getValue() instanceof IKReaches reaches)
        {
            follow(frame, getTies(reaches), replay, parts);
        }
        else if (value instanceof TrackerClip clip)
        {
            if (clip.selector.get() == replay)
            {
                follow(clip.group, parts);
            }

            for (Keyframe<String> frame : clip.keyframeAttachment.getKeyframes())
            {
                String moved = frame.getValue() == null || clip.evaluateTarget(frame.getTick()) != replay ? null : parts.apply(frame.getValue());

                if (moved != null && !moved.equals(frame.getValue()))
                {
                    frame.setValue(moved, true);
                }
            }
        }
        else if (value instanceof EffectsClip clip && clip.focusActor.get() == replay)
        {
            follow(clip.focusBone, parts);
        }
    }

    private static void follow(ValueString path, UnaryOperator<String> parts)
    {
        String moved = parts.apply(path.get());

        if (!moved.equals(path.get()))
        {
            path.set(moved);
        }
    }

    /** What ties something to a part of an actor. */
    private record Tie(int replay, String part, Consumer<String> write)
    {
        private Tie(Anchor anchor)
        {
            this(anchor.replay, anchor.attachment, (part) -> anchor.attachment = part);
        }

        private Tie(ActorLink link)
        {
            this(link.actor, link.attachment, (part) -> link.attachment = part);
        }
    }

    private static List<Tie> getTies(IKReaches reaches)
    {
        return reaches.controls.values().stream().map((reach) -> new Tie(reach.link)).toList();
    }

    /** @param holder who is told of the change */
    private static void follow(BaseValue holder, List<Tie> ties, int replay, UnaryOperator<String> parts)
    {
        List<Tie> moved = ties.stream().filter((tie) -> tie.replay() == replay && !parts.apply(tie.part()).equals(tie.part())).toList();

        if (!moved.isEmpty())
        {
            holder.preNotify();
            moved.forEach((tie) -> tie.write().accept(parts.apply(tie.part())));
            holder.postNotify();
        }
    }

    private static void remap(BaseValue value, IntUnaryOperator indices, Set<Anchor> anchors)
    {
        if (value instanceof ValueAnchor property)
        {
            remap(property.getOriginalValue(), indices, anchors);
            remap(property.getRuntimeValue(), indices, anchors);
        }
        if (value instanceof Keyframe<?> frame && frame.getValue() instanceof Anchor anchor)
        {
            remap(anchor, indices, anchors);
        }
        if (value instanceof ValueIKReaches property)
        {
            property.getOriginalValue().controls.values().forEach((reach) -> remap(reach.link, indices));
        }

        if (value instanceof Keyframe<?> frame && frame.getValue() instanceof IKReaches reaches)
        {
            reaches.controls.values().forEach((reach) -> remap(reach.link, indices));
        }

        if (value instanceof Keyframe<?> frame && frame.getValue() instanceof MountLink link && link.replay >= 0)
        {
            link.replay = indices.applyAsInt(link.replay);

            /* The replay it carried is gone: the link ends */
            if (link.replay < 0)
            {
                link.replay = MountLink.NO_REPLAY;
                link.active = false;
            }
        }
        if (value instanceof EntityClip clip)
        {
            clip.selector.set(indices.applyAsInt(clip.selector.get()));
        }
        if (value instanceof EffectsClip clip)
        {
            clip.focusActor.set(indices.applyAsInt(clip.focusActor.get()));
        }
    }

    private static void remap(ActorLink link, IntUnaryOperator indices)
    {
        if (link.actor != ActorLink.NO_ACTOR)
        {
            link.actor = indices.applyAsInt(link.actor);
            link.attachment = link.actor == ActorLink.NO_ACTOR ? "" : link.attachment;
        }
    }

    private static void remap(Anchor anchor, IntUnaryOperator indices, Set<Anchor> visited)
    {
        if (anchor == null || !visited.add(anchor))
        {
            return;
        }
        int previous = anchor.replay;
        anchor.replay = indices.applyAsInt(previous);
        if (previous != Anchor.NO_ATTACHMENT && anchor.replay == Anchor.NO_ATTACHMENT)
        {
            anchor.attachment = "";
            anchor.offset.identity();
        }
        remap(anchor.previous, indices, visited);
    }
}
