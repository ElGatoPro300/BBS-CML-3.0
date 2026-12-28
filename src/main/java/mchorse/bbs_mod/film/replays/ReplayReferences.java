package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.modifiers.EntityClip;
import mchorse.bbs_mod.cubic.ik.IKReaches;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.values.ValueActorLink;
import mchorse.bbs_mod.forms.values.ValueAnchor;
import mchorse.bbs_mod.forms.values.ValueIKReaches;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.IntUnaryOperator;

/** Rewrites actor references in defaults, nested forms, keyframes and camera clips in one transaction. */
public final class ReplayReferences
{
    private ReplayReferences()
    {}

    public static void remap(BaseValue root, IntUnaryOperator indices)
    {
        visit(root, indices, Collections.newSetFromMap(new IdentityHashMap<>()),
            Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    private static void visit(BaseValue value, IntUnaryOperator indices, Set<BaseValue> values, Set<Anchor> anchors)
    {
        if (value == null || !values.add(value))
        {
            return;
        }
        if (value instanceof ValueAnchor property)
        {
            remap(property.getOriginalValue(), indices, anchors);
            remap(property.getRuntimeValue(), indices, anchors);
        }
        if (value instanceof Keyframe<?> frame && frame.getValue() instanceof Anchor anchor)
        {
            remap(anchor, indices, anchors);
        }
        if (value instanceof ValueActorLink property)
        {
            remap(property.getOriginalValue(), indices);
        }
        if (value instanceof Keyframe<?> frame && frame.getValue() instanceof ActorLink link)
        {
            remap(link, indices);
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
        if (value instanceof ValueForm property)
        {
            visit(property.getOriginalValue(), indices, values, anchors);
            visit(property.getRuntimeValue(), indices, values, anchors);
        }
        if (value instanceof EntityClip clip)
        {
            clip.selector.set(indices.applyAsInt(clip.selector.get()));
        }
        if (value instanceof EffectsClip clip)
        {
            clip.focusActor.set(indices.applyAsInt(clip.focusActor.get()));
        }
        if (value instanceof BaseValueGroup group)
        {
            for (BaseValue child : group.getAll())
            {
                visit(child, indices, values, anchors);
            }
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
