package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.modifiers.EntityClip;
import mchorse.bbs_mod.camera.clips.modifiers.TrackerClip;
import mchorse.bbs_mod.cubic.ik.IKReach;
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

import java.util.ArrayList;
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
        List<Runnable> edits = new ArrayList<>();

        collect(root, replay, parts, edits, Collections.newSetFromMap(new IdentityHashMap<>()));
        edits.forEach(Runnable::run);
    }

    /** Finds what has to change. A form does not know which film it is in, so it changes as a whole for who has it. */
    private static void collect(BaseValue root, int replay, UnaryOperator<String> parts, List<Runnable> edits, Set<BaseValue> values)
    {
        if (root == null || !values.add(root))
        {
            return;
        }

        followValue(root, replay, parts, edits);

        if (root instanceof ValueForm property)
        {
            List<Runnable> inForm = new ArrayList<>();

            collect(property.getOriginalValue(), replay, parts, inForm, values);

            if (!inForm.isEmpty())
            {
                edits.add(() -> BaseValue.edit(property, (form) -> inForm.forEach(Runnable::run)));
            }
        }

        if (root instanceof BaseValueGroup group)
        {
            group.getAll().forEach((child) -> collect(child, replay, parts, edits, values));
        }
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

    private static void followValue(BaseValue value, int replay, UnaryOperator<String> parts, List<Runnable> edits)
    {
        if (value instanceof ValueAnchor property)
        {
            Anchor moved = follow(property.getOriginalValue(), replay, parts);

            if (moved != null)
            {
                edits.add(() -> property.set(moved));
            }
        }
        else if (value instanceof ValueIKReaches property)
        {
            IKReaches moved = follow(property.getOriginalValue(), replay, parts);

            if (moved != null)
            {
                edits.add(() -> property.set(moved));
            }
        }
        else if (value instanceof Keyframe<?> frame)
        {
            Object moved = frame.getValue() instanceof Anchor anchor ? follow(anchor, replay, parts)
                : frame.getValue() instanceof IKReaches reaches ? follow(reaches, replay, parts) : null;

            if (moved != null)
            {
                edits.add(() -> setValue(frame, moved));
            }
        }
        else if (value instanceof TrackerClip clip)
        {
            if (clip.selector.get() == replay)
            {
                follow(clip.group, parts, edits);
            }

            for (Keyframe<String> frame : clip.keyframeAttachment.getKeyframes())
            {
                String moved = frame.getValue() == null || clip.evaluateTarget(frame.getTick()) != replay ? null : parts.apply(frame.getValue());

                if (moved != null && !moved.equals(frame.getValue()))
                {
                    edits.add(() -> setValue(frame, moved));
                }
            }
        }
        else if (value instanceof EffectsClip clip && clip.focusActor.get() == replay)
        {
            follow(clip.focusBone, parts, edits);
        }
    }

    @SuppressWarnings("unchecked")
    private static void setValue(Keyframe<?> frame, Object value)
    {
        ((Keyframe<Object>) frame).setValue(value, true);
    }

    private static void follow(ValueString path, UnaryOperator<String> parts, List<Runnable> edits)
    {
        String moved = parts.apply(path.get());

        if (!moved.equals(path.get()))
        {
            edits.add(() -> path.set(moved));
        }
    }

    /** @return another one, as two keyframes can have the same, or {@code null} when it does not change */
    private static Anchor follow(Anchor anchor, int replay, UnaryOperator<String> parts)
    {
        String moved = anchor.replay == replay ? parts.apply(anchor.attachment) : anchor.attachment;

        if (moved.equals(anchor.attachment))
        {
            return null;
        }

        Anchor copy = anchor.copy();

        copy.attachment = moved;

        return copy;
    }

    private static IKReaches follow(IKReaches reaches, int replay, UnaryOperator<String> parts)
    {
        IKReaches copy = reaches.copy();
        boolean changed = false;

        for (IKReach reach : copy.controls.values())
        {
            String moved = reach.link.actor == replay ? parts.apply(reach.link.attachment) : reach.link.attachment;

            changed |= !moved.equals(reach.link.attachment);
            reach.link.attachment = moved;
        }

        return changed ? copy : null;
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
